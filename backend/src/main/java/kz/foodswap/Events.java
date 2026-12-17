package kz.foodswap;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class Topics {
  static final String TOPIC = "foodswap.events";

  @Bean
  NewTopic events(@Value("${app.replicas}") int replicas) {
    return topic(TOPIC, replicas);
  }

  @Bean
  NewTopic failed(@Value("${app.replicas}") int replicas) {
    return topic(TOPIC + ".DLT", replicas);
  }

  private NewTopic topic(String name, int replicas) {
    return TopicBuilder.name(name)
        .partitions(6)
        .replicas(replicas)
        .config("min.insync.replicas", replicas >= 3 ? "2" : "1")
        .build();
  }

  @Bean
  CommonErrorHandler errors(KafkaTemplate<String, String> kafka) {
    var recover =
        new DeadLetterPublishingRecoverer(
            kafka, (r, e) -> new TopicPartition(TOPIC + ".DLT", r.partition()));
    recover.setFailIfSendResultIsError(true);
    return new DefaultErrorHandler(recover, new FixedBackOff(1000, 2));
  }
}

@Component
@ConditionalOnProperty(name = "app.role", havingValue = "api")
class Relay {
  private final JdbcTemplate db;
  private final KafkaTemplate<String, String> kafka;

  Relay(JdbcTemplate db, KafkaTemplate<String, String> kafka) {
    this.db = db;
    this.kafka = kafka;
  }

  // Only the earliest unpublished version of a swap is eligible across all API instances.
  @Scheduled(fixedDelay = 250)
  @Transactional
  public void publish() {
    var batch =
        db.queryForList(
            """
            SELECT seq,swap_id,payload::text FROM outbox o WHERE sent_at IS NULL
            AND NOT EXISTS(SELECT 1 FROM outbox p WHERE p.swap_id=o.swap_id
                            AND p.sent_at IS NULL AND p.version<o.version)
            ORDER BY seq LIMIT 64 FOR UPDATE OF o SKIP LOCKED
            """);
    for (var row : batch) {
      try {
        kafka
            .send(Topics.TOPIC, row.get("swap_id").toString(), (String) row.get("payload"))
            .get(16, TimeUnit.SECONDS);
      } catch (Exception ex) {
        if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
        LoggerFactory.getLogger(Relay.class).warn("Kafka publish deferred: {}", ex.getMessage());
        break;
      }
      db.update("UPDATE outbox SET sent_at=now() WHERE seq=?", row.get("seq"));
    }
  }
}

record SwapEvent(
    UUID eventId,
    long swapId,
    int version,
    String kind,
    long recipient,
    long sender,
    Integer schemaVersion,
    String occurredAt) {
  void validate() {
    if (eventId == null
        || swapId <= 0
        || version <= 0
        || recipient <= 0
        || sender <= 0
        || kind == null
        || !Set.of("Proposed", "Accepted", "Declined", "Confirmed", "Completed", "Cancelled")
            .contains(kind)) throw new IllegalArgumentException("Invalid swap event");
  }
}

@Component
@ConditionalOnProperty(name = "app.role", havingValue = "worker")
class NotificationWorker {
  private final JdbcTemplate db;
  private final ObjectMapper json;

  NotificationWorker(JdbcTemplate db, ObjectMapper json) {
    this.db = db;
    this.json = json;
  }

  @KafkaListener(topics = Topics.TOPIC, concurrency = "2")
  @Transactional
  public void handle(String raw) throws Exception {
    var event = json.readValue(raw, SwapEvent.class);
    event.validate();
    if (db.update("INSERT INTO inbox(event_id) VALUES(?) ON CONFLICT DO NOTHING", event.eventId())
        == 0) return;
    for (long member : new long[] {event.recipient(), event.sender()})
      db.update(
          "INSERT INTO notifications(member_id,swap_id,kind,version) VALUES (?,?,?,?)",
          member,
          event.swapId(),
          event.kind(),
          event.version());
    db.update(
        "INSERT INTO event_history(swap_id,version,payload) VALUES(?,?,?::jsonb)",
        event.swapId(),
        event.version(),
        raw);
  }
}
