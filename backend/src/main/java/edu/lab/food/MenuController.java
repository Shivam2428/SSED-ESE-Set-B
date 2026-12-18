package edu.lab.food;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class MenuController {

  private final JdbcTemplate jdbcTemplate;
  private volatile boolean tableInitialized = false;

  private final List<Map<String, Object>> menu = new CopyOnWriteArrayList<>(List.of(
      Map.of("id", 1, "name", "Margherita Pizza", "price", 249),
      Map.of("id", 2, "name", "Veg Burger", "price", 129),
      Map.of("id", 3, "name", "Pasta Alfredo", "price", 199)));

  public MenuController(@Autowired(required = false) JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  private void ensureOrdersTable() {
    if (jdbcTemplate != null && !tableInitialized) {
      jdbcTemplate.execute(
          "CREATE TABLE IF NOT EXISTS orders ("
              + "id BIGINT AUTO_INCREMENT PRIMARY KEY, "
              + "order_id VARCHAR(64) NOT NULL, "
              + "items_json TEXT NOT NULL, "
              + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
      tableInitialized = true;
    }
  }

  @GetMapping("/menu")
  public List<Map<String, Object>> menu() {
    return menu;
  }

  @PostMapping("/orders")
  public Map<String, Object> order(@RequestBody Map<String, Object> body) {
    String orderId = "FOOD-" + System.currentTimeMillis();
    Object items = body.getOrDefault("items", List.of());
    boolean persisted = false;
    if (jdbcTemplate != null) {
      try {
        ensureOrdersTable();
        jdbcTemplate.update(
            "INSERT INTO orders (order_id, items_json) VALUES (?, ?)",
            orderId,
            String.valueOf(items));
        persisted = true;
      } catch (Exception ignored) {
        // Keep demo order flow resilient if database is temporarily unavailable
      }
    }
    return Map.of(
        "message", "Demo order received",
        "orderId", orderId,
        "persisted", persisted,
        "items", items);
  }

  @GetMapping("/orders")
  public List<Map<String, Object>> listOrders() {
    if (jdbcTemplate == null) {
      return List.of();
    }
    try {
      ensureOrdersTable();
      return jdbcTemplate.queryForList(
          "SELECT id, order_id, items_json, created_at FROM orders ORDER BY id DESC LIMIT 50");
    } catch (Exception e) {
      return List.of();
    }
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
