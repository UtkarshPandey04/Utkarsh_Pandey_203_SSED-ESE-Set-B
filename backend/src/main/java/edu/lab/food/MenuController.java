package edu.lab.food;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class MenuController {
  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper;

  public MenuController(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
    this.jdbcTemplate = jdbcTemplate;
    this.objectMapper = objectMapper;
  }

  @PostConstruct
  public void initDatabase() {
    jdbcTemplate.execute(
        "CREATE TABLE IF NOT EXISTS menu_items ("
            + "id INT PRIMARY KEY AUTO_INCREMENT, "
            + "name VARCHAR(120) NOT NULL, "
            + "price INT NOT NULL"
            + ")");
    jdbcTemplate.execute(
        "CREATE TABLE IF NOT EXISTS orders ("
            + "id INT PRIMARY KEY AUTO_INCREMENT, "
            + "order_id VARCHAR(64) NOT NULL UNIQUE, "
            + "item_names VARCHAR(512) NOT NULL, "
            + "total_amount INT NOT NULL DEFAULT 0, "
            + "items_json TEXT NOT NULL, "
            + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP"
            + ")");

    Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items", Integer.class);
    if (count == null || count == 0) {
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (1, 'Margherita Pizza', 249)");
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (2, 'Veg Burger', 129)");
      jdbcTemplate.update("INSERT INTO menu_items (id, name, price) VALUES (3, 'Pasta Alfredo', 199)");
    }
  }

  @GetMapping("/menu")
  public List<Map<String, Object>> menu(
      @RequestParam(name = "delayMs", required = false, defaultValue = "0") long delayMs)
      throws InterruptedException {
    if (delayMs > 0) {
      Thread.sleep(Math.min(delayMs, 5000L));
    }
    return jdbcTemplate.queryForList("SELECT id, name, price FROM menu_items ORDER BY id");
  }

  @PostMapping("/orders")
  public ResponseEntity<Map<String, Object>> order(@RequestBody Map<String, Object> body) {
    Object rawItems = body.getOrDefault("items", List.of());
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> items =
        rawItems instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();

    String orderId = "FOOD-" + System.currentTimeMillis();
    String itemNames =
        items.stream()
            .map(item -> String.valueOf(item.getOrDefault("name", "Unknown Item")))
            .collect(Collectors.joining(", "));
    if (itemNames.isEmpty()) {
      itemNames = "Empty Order";
    }

    int totalAmount =
        items.stream()
            .mapToInt(
                item -> {
                  Object p = item.get("price");
                  return p instanceof Number n ? n.intValue() : 0;
                })
            .sum();

    String itemsJson;
    try {
      itemsJson = objectMapper.writeValueAsString(items);
    } catch (JsonProcessingException e) {
      itemsJson = "[]";
    }

    jdbcTemplate.update(
        "INSERT INTO orders (order_id, item_names, total_amount, items_json) VALUES (?, ?, ?, ?)",
        orderId,
        itemNames,
        totalAmount,
        itemsJson);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("message", "Demo order received");
    response.put("orderId", orderId);
    response.put("totalAmount", totalAmount);
    response.put("items", items);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @GetMapping("/orders")
  public List<Map<String, Object>> orders() {
    return jdbcTemplate.queryForList(
        "SELECT id, order_id, item_names, total_amount, created_at FROM orders ORDER BY id DESC");
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }
}

@RestController
class HealthController {
  private final JdbcTemplate jdbcTemplate;

  HealthController(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @GetMapping("/health")
  public ResponseEntity<Map<String, String>> health() {
    try {
      Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
      if (one != null && one == 1) {
        return ResponseEntity.ok(Map.of("status", "ok", "database", "up"));
      }
    } catch (Exception ignored) {
    }
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(Map.of("status", "degraded", "database", "down"));
  }
}
