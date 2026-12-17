package kz.foodswap;

import static org.springframework.http.HttpStatus.*;

import java.time.LocalDate;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@ConditionalOnProperty(name = "app.role", havingValue = "api")
public class Exchanges {
  private final JdbcTemplate db;

  Exchanges(JdbcTemplate db) {
    this.db = db;
  }

  record Item(long id, long owner, String status, LocalDate until) {
    void available() {
      if (!status.equals("OPEN") || until.isBefore(LocalDate.now(Api.ZONE)))
        throw conflict("Продукт занят, снят или срок годности истёк");
    }
  }

  record Pair(Item wanted, Item offered) {}

  static ResponseStatusException conflict(String message) {
    return new ResponseStatusException(CONFLICT, message);
  }

  // Every writer acquires listing locks first, in the same order, even for reversed pairs.
  private Pair lock(long target, long gift) {
    var items =
        db.query(
            """
SELECT id,owner_id,status,expires_on FROM listings WHERE id IN (?,?) ORDER BY id FOR UPDATE
""",
            (rs, i) ->
                new Item(
                    rs.getLong(1),
                    rs.getLong(2),
                    rs.getString(3),
                    rs.getObject(4, LocalDate.class)),
            target,
            gift);
    if (items.size() != 2) throw conflict("Нужны два разных объявления");
    return target < gift
        ? new Pair(items.getFirst(), items.getLast())
        : new Pair(items.getLast(), items.getFirst());
  }

  @Transactional
  public long propose(long user, Api.Offer input) {
    var pair = lock(input.wanted(), input.offered());
    if (pair.wanted.owner == user || pair.offered.owner != user)
      throw new ResponseStatusException(
          FORBIDDEN, "Можно предложить только свой продукт другому участнику");
    pair.wanted.available();
    pair.offered.available();
    String note =
        input.note() == null || input.note().isBlank() ? "" : Api.field(input.note(), 250);
    long id =
        db.queryForObject(
            "INSERT INTO swaps(wanted,offered,note) VALUES(?,?,?) RETURNING id",
            Long.class,
            input.wanted(),
            input.offered(),
            note);
    emit(id, "Proposed");
    return id;
  }

  @Transactional
  public void withdraw(long user, long item) {
    if (db.update(
            "UPDATE listings SET status='REMOVED' WHERE id=? AND owner_id=? AND status='OPEN'",
            item,
            user)
        != 1) throw conflict("Объявление недоступно для снятия");
    invalidate(item, item);
  }

  // Expired open listings disappear immediately from the feed. Close stale offers in batches.
  @Scheduled(fixedDelay = 60000)
  @Transactional
  public void expireOpenListings() {
    db.update("DELETE FROM sessions WHERE expires_at<=now()");
    var ids =
        db.queryForList(
            """
            SELECT id FROM listings WHERE status='OPEN' AND expires_on<?
            ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED
            """,
            Long.class,
            LocalDate.now(Api.ZONE));
    for (long id : ids) {
      db.update("UPDATE listings SET status='REMOVED' WHERE id=?", id);
      invalidate(id, id);
    }
  }

  private void invalidate(long a, long b) {
    var ids =
        db.queryForList(
            """
            SELECT id FROM swaps WHERE state='PENDING' AND (wanted IN (?,?) OR offered IN (?,?))
            ORDER BY id FOR UPDATE
            """,
            Long.class,
            a,
            b,
            a,
            b);
    for (long other : ids) transition(other, "DECLINED", "Declined");
  }

  @Transactional
  public void change(long user, long id, String action) {
    // Endpoints of a swap are immutable. Recheck state after taking the locks.
    var endpoints = db.queryForList("SELECT wanted,offered FROM swaps WHERE id=?", id);
    if (endpoints.isEmpty()) throw new ResponseStatusException(NOT_FOUND, "Обмен не найден");
    var e = endpoints.getFirst();
    long a = (long) e.get("wanted"), b = (long) e.get("offered");
    var pair = lock(a, b);
    boolean owner = pair.wanted.owner == user;
    if (!owner && pair.offered.owner != user)
      throw new ResponseStatusException(FORBIDDEN, "Вы не участвуете в этом обмене");
    var row = db.queryForMap("SELECT * FROM swaps WHERE id=? FOR UPDATE", id);
    boolean pending = "PENDING".equals(row.get("state")),
        accepted = "ACCEPTED".equals(row.get("state"));
    switch (action) {
      case "accept" -> {
        if (!pending || !owner) throw conflict("Принять предложение уже нельзя");
        pair.wanted.available();
        pair.offered.available();
        db.update("UPDATE listings SET status='RESERVED' WHERE id IN (?,?)", a, b);
        transition(id, "ACCEPTED", "Accepted");
        invalidate(a, b);
      }
      case "decline" -> {
        if (!pending || !owner) throw conflict("Нельзя отклонить");
        transition(id, "DECLINED", "Declined");
      }
      case "cancel" -> {
        if (!accepted && !(pending && !owner)) throw conflict("Обмен уже закрыт");
        if (accepted) db.update("UPDATE listings SET status='OPEN' WHERE id IN (?,?)", a, b);
        transition(id, "CANCELLED", "Cancelled");
      }
      case "confirm" -> {
        if (!accepted) throw conflict("Сначала примите предложение");
        if (pair.wanted.until.isBefore(LocalDate.now(Api.ZONE))
            || pair.offered.until.isBefore(LocalDate.now(Api.ZONE)))
          throw conflict("Срок истёк. Отмените обмен");
        String flag = owner ? "owner_done" : "sender_done";
        if (Boolean.TRUE.equals(row.get(flag))) return;
        db.update("UPDATE swaps SET " + flag + "=true WHERE id=?", id);
        if (Boolean.TRUE.equals(row.get(owner ? "sender_done" : "owner_done"))) {
          db.update("UPDATE listings SET status='SWAPPED' WHERE id IN (?,?)", a, b);
          transition(id, "COMPLETED", "Completed");
        } else transition(id, "ACCEPTED", "Confirmed");
      }
      default -> throw new ResponseStatusException(BAD_REQUEST, "Неизвестное действие");
    }
  }

  private void transition(long id, String state, String kind) {
    db.update("UPDATE swaps SET state=?,version=version+1 WHERE id=?", state, id);
    emit(id, kind);
  }

  // No external network call inside a business transaction.
  private void emit(long swap, String kind) {
    db.update(
        """
WITH event AS (SELECT gen_random_uuid() AS eid)
INSERT INTO outbox(event_id,swap_id,version,payload)
SELECT eid,s.id,s.version,jsonb_build_object('eventId',eid,'schemaVersion',2,'kind',?::text,
  'swapId',s.id,'version',s.version,'recipient',a.owner_id,'sender',b.owner_id,'occurredAt',now())
FROM swaps s JOIN listings a ON a.id=s.wanted JOIN listings b ON b.id=s.offered
CROSS JOIN event WHERE s.id=?
""",
        kind,
        swap);
  }
}
