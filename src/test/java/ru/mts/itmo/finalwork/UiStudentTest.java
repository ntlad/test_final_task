package ru.mts.itmo.finalwork;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

@Tag("assignment")
class UiStudentTest {
    @Test
    @Tag("ui")
    @Tag("smoke")
    @DisplayName("UI01: Создание, просмотр и отмена заказа в Chromium")
    void UI01_createAndCancelInBrowser() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Page page = t.page();
            String title = "Книга из браузера";
            page.getByLabel("Название заказа").fill(title);
            page.getByLabel("Количество", new Page.GetByLabelOptions().setExact(true)).fill("3");
            page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Создать заказ").setExact(true)).click();

            assertThat(page.getByRole(AriaRole.ALERT)).hasText("Заказ создан");
            Locator rows = page.locator("#orders > tr");
            assertThat(rows).hasCount(1);
            Locator row = rows.first();
            assertThat(row.locator("td").nth(0)).hasText(title);
            assertThat(row.locator("td").nth(1)).hasText("3");
            assertThat(row.locator("td").nth(2)).hasText("2700");
            assertThat(row.locator("td").nth(3)).hasText("NEW");

            String id = row.getAttribute("data-id");
            row.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Подробнее").setExact(true)).click();
            Locator details = page.getByLabel("Детали заказа");
            assertThat(details).containsText(id);
            var order = App.JSON.readTree(details.textContent());
            assertAll(
                () -> assertEquals(id, order.path("id").asText()),
                () -> assertEquals("alice", order.path("owner").asText()),
                () -> assertEquals(title, order.path("title").asText()),
                () -> assertEquals(3, order.path("quantity").asInt()),
                () -> assertEquals(2700, order.path("totalRub").asInt()),
                () -> assertEquals("NEW", order.path("status").asText())
            );

            row.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Отменить").setExact(true)).click();
            assertThat(page.getByRole(AriaRole.ALERT)).hasText("Заказ отменён");
            assertThat(rows).hasCount(1);
            assertThat(row.locator("td").nth(3)).hasText("CANCELLED");
            assertThat(row.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Отменить").setExact(true))).isDisabled();
        }
    }

    @Test
    @Tag("ui")
    @DisplayName("UI02: Ошибка сервера показана без добавления заказа")
    void UI02_showServerValidationError() throws Exception {
        try (TestSupport t = new TestSupport()) {
            Page page = t.page();
            page.getByLabel("Название заказа").fill("");
            Response response = page.waitForResponse(
                r -> r.url().equals(t.app.baseUrl() + "/api/orders") && r.request().method().equals("POST"),
                () -> page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Создать заказ").setExact(true)).click());

            assertEquals(400, response.status());
            var error = App.JSON.readTree(response.text());
            assertEquals("VALIDATION", error.path("code").asText());
            String message = "Название: от 1 до 80 символов после удаления пробелов по краям";
            assertEquals(message, error.path("message").asText());
            assertThat(page.getByRole(AriaRole.ALERT)).hasText(message);
            assertThat(page.locator("#orders > tr")).hasCount(0);

            var orders = t.request("GET", "/api/orders", "alice", null);
            assertEquals(200, orders.statusCode());
            assertEquals(App.JSON.createArrayNode(), App.JSON.readTree(orders.body()));
        }
    }
}
