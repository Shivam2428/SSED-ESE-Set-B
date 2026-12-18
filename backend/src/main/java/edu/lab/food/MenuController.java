package edu.lab.food;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class MenuController {
  private final JdbcTemplate jdbcTemplate;
  private final AtomicBoolean dbInitialized = new AtomicBoolean(false);

  @Value("${app.simulated.delay-ms:0}")
  private long simulatedDelayMs;

  private final List<Map<String, Object>> fallbackMenu = new CopyOnWriteArrayList<>(List.of(
    Map.of("id", 1, "name", "Margherita Pizza", "price", 249),
    Map.of("id", 2, "name", "Veg Burger", "price", 129),
    Map.of("id", 3, "name", "Pasta Alfredo", "price", 199)
  ));

  public MenuController(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  private synchronized void ensureSchema() {
    if (dbInitialized.get()) {
      return;
    }
    jdbcTemplate.execute(
      "CREATE TABLE IF NOT EXISTS menu_items (" +
      "id INT PRIMARY KEY, " +
      "name VARCHAR(100) NOT NULL, " +
      "price INT NOT NULL)"
    );
    jdbcTemplate.execute(
      "CREATE TABLE IF NOT EXISTS orders (" +
      "order_id VARCHAR(64) PRIMARY KEY, " +
      "items_json TEXT NOT NULL, " +
      "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)"
    );
    Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items", Integer.class);
    if (count != null && count == 0) {
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (1, 'Margherita Pizza', 249)");
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (2, 'Veg Burger', 129)");
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (3, 'Pasta Alfredo', 199)");
    }
    dbInitialized.set(true);
  }

  private void applyControlledDelay() {
    if (simulatedDelayMs > 0) {
      try {
        Thread.sleep(simulatedDelayMs);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  @GetMapping("/menu")
  public List<Map<String, Object>> menu() {
    applyControlledDelay();
    try {
      ensureSchema();
      return jdbcTemplate.queryForList("SELECT id, name, price FROM menu_items ORDER BY id");
    } catch (Exception e) {
      return fallbackMenu;
    }
  }

  @GetMapping("/orders")
  public List<Map<String, Object>> listOrders() {
    applyControlledDelay();
    try {
      ensureSchema();
      return jdbcTemplate.queryForList(
        "SELECT order_id, items_json, created_at FROM orders ORDER BY created_at DESC LIMIT 50"
      );
    } catch (Exception e) {
      return List.of();
    }
  }

  @PostMapping("/orders")
  public Map<String, Object> order(@RequestBody Map<String, Object> body) {
    applyControlledDelay();
    String orderId = "FOOD-" + System.currentTimeMillis();
    Object items = body.getOrDefault("items", List.of());
    boolean persisted = false;
    try {
      ensureSchema();
      jdbcTemplate.update(
        "INSERT INTO orders (order_id, items_json) VALUES (?, ?)",
        orderId,
        items.toString()
      );
      persisted = true;
    } catch (Exception ignored) {
      persisted = false;
    }
    return Map.of(
      "message", "Demo order received",
      "orderId", orderId,
      "items", items,
      "persisted", persisted
    );
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }
}

@RestController
class HealthController {
  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }
}
