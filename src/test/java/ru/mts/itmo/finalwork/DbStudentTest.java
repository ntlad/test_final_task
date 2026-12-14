package ru.mts.itmo.finalwork;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("assignment")
class DbStudentTest {
    @Test
    @Tag("db")
    @DisplayName("DB01: Создание и отмена сохраняются в H2")
    void DB01_savedOrderHasExpectedColumns() throws Exception {
        try (TestSupport t = new TestSupport(); var connection = t.app.database().connection()) {
            var created = t.request("POST", "/api/orders", "alice",
                "{\"title\":\"  Заказ для БД  \",\"quantity\":3}");
            assertEquals(201, created.statusCode());
            String id = App.JSON.readTree(created.body()).path("id").asText();

            try (var select = connection.prepareStatement(
                    "SELECT id, owner, title, quantity, total_rub, status FROM orders WHERE id = ?")) {
                select.setString(1, id);
                try (var row = select.executeQuery()) {
                    assertTrue(row.next());
                    assertAll(
                        () -> assertEquals(id, row.getString("id")),
                        () -> assertEquals("alice", row.getString("owner")),
                        () -> assertEquals("Заказ для БД", row.getString("title")),
                        () -> assertEquals(3, row.getInt("quantity")),
                        () -> assertEquals(2700, row.getInt("total_rub")),
                        () -> assertEquals("NEW", row.getString("status"))
                    );
                    assertFalse(row.next());
                }

                var cancelled = t.request("POST", "/api/orders/" + id + "/cancel", "alice", null);
                assertEquals(200, cancelled.statusCode());
                assertEquals("CANCELLED", App.JSON.readTree(cancelled.body()).path("status").asText());

                var repeated = t.request("POST", "/api/orders/" + id + "/cancel", "alice", null);
                assertEquals(409, repeated.statusCode());
                assertEquals("ALREADY_CANCELLED", App.JSON.readTree(repeated.body()).path("code").asText());

                try (var row = select.executeQuery()) {
                    assertTrue(row.next());
                    assertEquals("CANCELLED", row.getString("status"));
                    assertEquals(2700, row.getInt("total_rub"));
                    assertFalse(row.next());
                }
            }
        }
    }

    @Test
    @Tag("db")
    @DisplayName("DB02: CHECK в H2 отклоняет quantity=0")
    void DB02_databaseRejectsInvalidQuantity() throws Exception {
        try (TestSupport t = new TestSupport(); var connection = t.app.database().connection()) {
            String id = UUID.randomUUID().toString();
            try (var insert = connection.prepareStatement(
                    "INSERT INTO orders (id, owner, title, quantity, total_rub, status) VALUES (?, ?, ?, ?, ?, ?)")) {
                insert.setString(1, id);
                insert.setString(2, "alice");
                insert.setString(3, "Неверный заказ");
                insert.setInt(4, 0);
                insert.setInt(5, 1000);
                insert.setString(6, "NEW");

                SQLException error = assertThrows(SQLException.class, insert::executeUpdate);
                assertEquals("23513", error.getSQLState());
            }

            try (var select = connection.prepareStatement("SELECT COUNT(*) FROM orders WHERE id = ?")) {
                select.setString(1, id);
                try (var row = select.executeQuery()) {
                    assertTrue(row.next());
                    assertEquals(0, row.getInt(1));
                }
            }
        }
    }
}
