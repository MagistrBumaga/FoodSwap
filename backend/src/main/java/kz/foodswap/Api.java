package kz.foodswap;

import static org.springframework.http.HttpStatus.*;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@ConditionalOnProperty(name = "app.role", havingValue = "api")
public class Api {
  static final ZoneId ZONE = ZoneId.of("Asia/Almaty");
  static final String FEED =
      """
      SELECT l.*,m.name FROM listings l JOIN members m ON l.owner_id=m.id
      """;
  static final Set<String> ICONS =
      Set.of(
          "apple",
          "tomato",
          "carrot",
          "banana",
          "broccoli",
          "bread",
          "honey",
          "avocado",
          "rice",
          "cheese",
          "milk",
          "potato",
          "cucumber",
          "orange",
          "pear",
          "berry",
          "other");
  private final JdbcTemplate db, reports;
  private final Exchanges exchange;
  private final HttpServletRequest request;
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
  private static final SecureRandom RNG = new SecureRandom();

  Api(
      JdbcTemplate db,
      Exchanges exchange,
      HttpServletRequest request,
      @Value("${app.replica}") String replica,
      @Value("${spring.datasource.username}") String user,
      @Value("${spring.datasource.password}") String password) {
    this.db = db;
    this.exchange = exchange;
    this.request = request;
    reports =
        replica.isBlank()
            ? db
            : new JdbcTemplate(new DriverManagerDataSource(replica, user, password));
  }

  static String field(String value, int max) {
    if (value == null || value.isBlank() || value.strip().length() > max)
      throw new ResponseStatusException(BAD_REQUEST, "Проверьте заполнение полей");
    return value.strip();
  }

  static String digest(String token) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private String hash() {
    String auth = request.getHeader("Authorization");
    if (auth == null || !auth.startsWith("Bearer "))
      throw new ResponseStatusException(UNAUTHORIZED, "Войдите в аккаунт");
    return digest(auth.substring(7));
  }

  private long me() {
    return db
        .queryForList(
            "SELECT member_id FROM sessions WHERE token_hash=? AND expires_at>now()",
            Long.class,
            hash())
        .stream()
        .findFirst()
        .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Сессия истекла"));
  }

  record Credentials(String email, String password, String name, String district) {}

  @PostMapping({"/login", "/register"})
  @Transactional
  public Map<String, Object> login(@RequestBody Credentials input) {
    String email = field(input.email, 150).toLowerCase(Locale.ROOT);
    if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
        || input.password == null
        || input.password.isBlank()
        || input.password.length() < 8
        || input.password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new ResponseStatusException(
          BAD_REQUEST, "Проверьте email и пароль (от 8 символов, до 72 байт)");
    long user;
    if (request.getRequestURI().endsWith("/register")) {
      user =
          db.queryForObject(
              """
              INSERT INTO members(name,email,password_hash,district) VALUES (?,?,?,?) RETURNING id
              """,
              Long.class,
              field(input.name, 50),
              email,
              encoder.encode(input.password),
              field(input.district, 50));
    } else {
      var rows = db.queryForList("SELECT id,password_hash FROM members WHERE email=?", email);
      if (rows.isEmpty()
          || !encoder.matches(input.password, (String) rows.getFirst().get("password_hash")))
        throw new ResponseStatusException(UNAUTHORIZED, "Неверный email или пароль");
      user = (Long) rows.getFirst().get("id");
    }
    byte[] bytes = new byte[32];
    RNG.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    db.update("INSERT INTO sessions(token_hash,member_id) VALUES(?,?)", digest(token), user);
    return Map.of("token", token);
  }

  @PostMapping("/logout")
  public void logout() {
    db.update("DELETE FROM sessions WHERE token_hash=?", hash());
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("ok", db.queryForObject("SELECT true", Boolean.class));
  }

  @GetMapping("/listings")
  public List<Map<String, Object>> listings(
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String district,
      @RequestParam(defaultValue = "9223372036854775807") long before) {
    String where = " WHERE status='OPEN' AND expires_on>=? AND l.id<?";
    List<Object> args = new ArrayList<>(List.of(LocalDate.now(ZONE), before));
    if (!district.isBlank()) {
      where += " AND l.district=?";
      args.add(district);
    }
    if (!q.isBlank()) {
      where += " AND strpos(lower(l.title),lower(?))>0";
      args.add(field(q, 80));
    }
    return db.queryForList(FEED + where + " ORDER BY l.id DESC LIMIT 24", args.toArray());
  }

  @GetMapping("/me")
  public Map<String, Object> account() {
    long user = me();
    return Map.of(
        "user",
        db.queryForMap("SELECT id,name,district,email FROM members WHERE id=?", user),
        "items",
        db.queryForList(FEED + " WHERE l.owner_id=? ORDER BY l.id DESC", user),
        "swaps",
        db.queryForList(
            """
SELECT s.*,a.title AS target,b.title AS gift,a.icon AS target_icon,b.icon AS gift_icon,
    a.owner_id AS recipient,b.owner_id AS sender,m.name AS recipient_name,n.name AS sender_name
FROM swaps s JOIN listings a ON a.id=s.wanted JOIN listings b ON b.id=s.offered
JOIN members m ON a.owner_id=m.id JOIN members n ON b.owner_id=n.id
WHERE a.owner_id=? OR b.owner_id=? ORDER BY s.id DESC LIMIT 200
""",
            user,
            user),
        "notifications",
        db.queryForList(
            "SELECT * FROM notifications WHERE member_id=? ORDER BY id DESC LIMIT 30", user),
        "today",
        LocalDate.now(ZONE));
  }

  record Listing(
      String title,
      String icon,
      String amount,
      String desired,
      String district,
      LocalDate expiresOn) {}

  @PostMapping("/listings")
  public Map<String, Long> publish(@RequestBody Listing l) {
    long user = me();
    if (l.expiresOn == null
        || l.expiresOn.isBefore(LocalDate.now(ZONE))
        || l.icon == null
        || !ICONS.contains(l.icon))
      throw new ResponseStatusException(BAD_REQUEST, "Проверьте срок годности и вид продукта");
    return Map.of(
        "id",
        db.queryForObject(
            """
            INSERT INTO listings(owner_id,title,icon,amount,desired,district,expires_on)
            VALUES (?,?,?,?,?,?,?) RETURNING id
            """,
            Long.class,
            user,
            field(l.title, 80),
            l.icon,
            field(l.amount, 40),
            field(l.desired, 120),
            field(l.district, 50),
            l.expiresOn));
  }

  @DeleteMapping("/listings/{id}")
  public void withdraw(@PathVariable long id) {
    exchange.withdraw(me(), id);
  }

  record Offer(long wanted, long offered, String note) {}

  @PostMapping("/swaps")
  public Map<String, Long> propose(@RequestBody Offer offer) {
    return Map.of("id", exchange.propose(me(), offer));
  }

  @PostMapping("/swaps/{id}/{action}")
  public void change(@PathVariable long id, @PathVariable String action) {
    exchange.change(me(), id, action);
  }

  @GetMapping("/stats")
  public Map<String, Object> stats() {
    me();
    var result =
        db.queryForMap(
            """
            SELECT (SELECT count(*) FROM outbox WHERE sent_at IS NULL) AS backlog,
                   (SELECT count(*) FROM inbox) AS consumed,
                   (SELECT count(*) FROM outbox) AS events,
                   (SELECT count(*) FROM swaps WHERE state='COMPLETED') AS completed
            """);
    try {
      result.put(
          "report",
          reports.queryForMap(
              """
              SELECT pg_is_in_recovery() AS replica, count(*) AS total FROM event_history
              """));
      result.put(
          "partitions",
          reports.queryForList(
              """
              SELECT tableoid::regclass::text AS name,count(*) AS n
              FROM event_history GROUP BY tableoid ORDER BY 1
              """));
    } catch (DataAccessException ex) {
      result.put("offline", true);
    }
    return result;
  }

  @ExceptionHandler(ResponseStatusException.class)
  public org.springframework.http.ResponseEntity<?> failure(ResponseStatusException e) {
    return org.springframework.http.ResponseEntity.status(e.getStatusCode())
        .body(Map.of("error", e.getReason()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(CONFLICT)
  public Map<String, String> duplicate() {
    return Map.of("error", "Такой аккаунт или активное предложение уже существует");
  }
}
