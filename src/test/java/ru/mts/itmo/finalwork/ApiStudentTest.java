package ru.mts.itmo.finalwork;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Tag("assignment")
class ApiStudentTest {
    @Test
    @Tag("api")
    @DisplayName("API01: Создание и чтение своего заказа через HTTP")
    void API01_createOrderOverHttp() throws Exception {
        try (TestSupport t = new TestSupport()) {
            var response = t.request("POST", "/api/orders", "alice",
                "{\"title\":\"  Книга  \",\"quantity\":3}");

            assertEquals(201, response.statusCode());
            JsonNode order = App.JSON.readTree(response.body());
            String id = order.path("id").asText();
            assertAll(
                () -> assertEquals(UUID.fromString(id).toString(), id),
                () -> assertEquals("alice", order.path("owner").asText()),
                () -> assertEquals("Книга", order.path("title").asText()),
                () -> assertTrue(order.path("quantity").isIntegralNumber()),
                () -> assertEquals(3, order.path("quantity").asInt()),
                () -> assertTrue(order.path("totalRub").isIntegralNumber()),
                () -> assertEquals(2700, order.path("totalRub").asInt()),
                () -> assertEquals("NEW", order.path("status").asText())
            );

            var read = t.request("GET", "/api/orders/" + id, "alice", null);
            assertEquals(200, read.statusCode());
            assertEquals(order, App.JSON.readTree(read.body()));

            var list = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, list.statusCode());
            JsonNode orders = App.JSON.readTree(list.body());
            assertTrue(orders.isArray());
            assertEquals(1, orders.size());
            assertEquals(order, orders.get(0));
        }
    }

    @Test
    @Tag("api")
    @DisplayName("API02: Количество 6 отклоняется без изменения заказов")
    void API02_invalidQuantityIsRejected() throws Exception {
        try (TestSupport t = new TestSupport()) {
            var existing = t.request("POST", "/api/orders", "alice",
                "{\"title\":\"Первый заказ\",\"quantity\":1}");
            assertEquals(201, existing.statusCode());
            var before = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, before.statusCode());

            var response = t.request("POST", "/api/orders", "alice",
                "{\"title\":\"Лишний заказ\",\"quantity\":6}");

            assertEquals(400, response.statusCode());
            JsonNode error = App.JSON.readTree(response.body());
            assertEquals("VALIDATION", error.path("code").asText());
            assertFalse(error.path("message").asText().isBlank());

            var after = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, after.statusCode());
            assertEquals(App.JSON.readTree(before.body()), App.JSON.readTree(after.body()));
        }
    }

    @Test
    @Tag("api")
    @Tag("smoke")
    @DisplayName("API03: Чужой заказ нельзя прочитать или отменить")
    void API03_anotherUserCannotRead() throws Exception {
        try (TestSupport t = new TestSupport()) {
            String privateTitle = "Личная книга Алисы";
            var created = t.request("POST", "/api/orders", "alice",
                "{\"title\":\"" + privateTitle + "\",\"quantity\":1}");
            assertEquals(201, created.statusCode());
            JsonNode order = App.JSON.readTree(created.body());
            String path = "/api/orders/" + order.path("id").asText();

            var forbidden = t.request("GET", path, "bob", null);
            assertEquals(403, forbidden.statusCode());
            JsonNode error = App.JSON.readTree(forbidden.body());
            assertEquals("FORBIDDEN", error.path("code").asText());
            assertFalse(error.path("message").asText().isBlank());
            assertFalse(forbidden.body().contains(privateTitle));
            var cancel = t.request("POST", path + "/cancel", "bob", null);
            assertEquals(403, cancel.statusCode());
            JsonNode cancelError = App.JSON.readTree(cancel.body());
            assertEquals("FORBIDDEN", cancelError.path("code").asText());
            assertFalse(cancelError.path("message").asText().isBlank());
            assertFalse(cancel.body().contains(privateTitle));
            for (String field : List.of("id", "owner", "title", "quantity", "totalRub", "status")) {
                assertFalse(error.has(field), "Ошибка чтения содержит поле заказа: " + field);
                assertFalse(cancelError.has(field), "Ошибка отмены содержит поле заказа: " + field);
            }

            var own = t.request("POST", "/api/orders", "bob",
                "{\"title\":\"Книга Бориса\",\"quantity\":2}");
            assertEquals(201, own.statusCode());
            var list = t.request("GET", "/api/orders", "bob", null);
            assertEquals(200, list.statusCode());
            JsonNode orders = App.JSON.readTree(list.body());
            assertTrue(orders.isArray());
            assertEquals(1, orders.size());
            assertEquals(App.JSON.readTree(own.body()), orders.get(0));

            var unchanged = t.request("GET", path, "alice", null);
            assertEquals(200, unchanged.statusCode());
            assertEquals(order, App.JSON.readTree(unchanged.body()));
        }
    }
}
