import com.microsoft.playwright.*;
import com.microsoft.playwright.options.AriaRole;
import ru.mts.itmo.finalwork.App;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.*;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

public class UiResearch {
    static Locator button(Page p, String name) {
        return p.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }
    static void create(Page p, String title, String quantity) {
        p.getByLabel("Название заказа").fill(title);
        p.getByLabel("Количество", new Page.GetByLabelOptions().setExact(true)).fill(quantity);
        button(p,"Создать заказ").click();
        assertThat(p.getByRole(AriaRole.ALERT)).hasText("Заказ создан");
    }
    static void record(Path root, List<Map<String,Object>> checks, Map<String,Object> value) throws Exception {
        value.put("time_utc", Instant.now().toString());
        checks.add(value);
        App.JSON.writerWithDefaultPrettyPrinter().writeValue(root.resolve("ui-results.json").toFile(),checks);
    }
    public static void main(String[] args) throws Exception {
        String base=args[0]; Path root=Path.of(args[1]);
        List<Map<String,Object>> checks=new ArrayList<>();
        try(Playwright pw=Playwright.create(); Browser browser=pw.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true))) {
            Page page=browser.newPage(); page.setDefaultTimeout(5000);
            AtomicInteger dialogs=new AtomicInteger();
            page.onDialog(d -> { dialogs.incrementAndGet(); d.dismiss(); });
            page.navigate(base);
            String title="Проверка деталей "+UUID.randomUUID().toString().substring(0,8);
            create(page,title,"3");
            Locator row=page.locator("#orders > tr").filter(new Locator.FilterOptions().setHasText(title));
            assertThat(row).hasCount(1);
            String id=row.getAttribute("data-id");
            row.getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Подробнее").setExact(true)).click();
            Locator details=page.getByLabel("Детали заказа");
            assertThat(details).containsText(id);
            row.getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Отменить").setExact(true)).click();
            assertThat(page.getByRole(AriaRole.ALERT)).hasText("Заказ отменён");
            assertThat(row.locator("td").nth(3)).hasText("CANCELLED");
            var displayed=App.JSON.readTree(details.textContent());
            Map<String,Object> stale=new LinkedHashMap<>();
            stale.put("check","Детали после отмены"); stale.put("id",id);
            stale.put("row_status",row.locator("td").nth(3).textContent());
            stale.put("details_status",displayed.path("status").asText());
            stale.put("stale",!"CANCELLED".equals(displayed.path("status").asText()));
            record(root,checks,stale);
            page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setPath(root.resolve("ui-after-cancel.png")));
            row.getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Подробнее").setExact(true)).click();
            assertThat(details).containsText("CANCELLED");

            page.locator("#user").selectOption("bob");
            assertThat(page.locator("#orders > tr")).hasCount(0);
            page.locator("#user").selectOption("alice");
            assertThat(row).hasCount(1);
            AtomicBoolean hold=new AtomicBoolean(true);
            AtomicReference<Route> delayed=new AtomicReference<>();
            page.route("**/api/orders/*",route -> {
                if(hold.get() && route.request().method().equals("GET") && route.request().url().equals(base+"/api/orders/"+id)) delayed.set(route);
                else route.resume();
            });
            row.getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Подробнее").setExact(true)).click();
            page.waitForCondition(() -> delayed.get()!=null);
            page.locator("#user").selectOption("bob");
            assertThat(page.locator("#orders > tr")).hasCount(0);
            assertThat(details).hasText("Выберите заказ для просмотра.");
            APIResponse actual=delayed.get().fetch();
            if(actual.status()!=200) throw new AssertionError("Real delayed response must be 200");
            delayed.get().fulfill(new Route.FulfillOptions().setResponse(actual));
            hold.set(false);
            assertThat(details).containsText(id);
            var late=App.JSON.readTree(details.textContent());
            Map<String,Object> race=new LinkedHashMap<>();
            race.put("check","Смена пользователя при задержанном GET деталей"); race.put("id",id);
            race.put("selected_user",page.locator("#user").inputValue());
            race.put("details_owner",late.path("owner").asText());
            race.put("real_response_status",actual.status());
            race.put("response_modified",false);
            race.put("old_owner_visible",!page.locator("#user").inputValue().equals(late.path("owner").asText()));
            record(root,checks,race);
            page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setPath(root.resolve("ui-user-switch-race.png")));
            page.unroute("**/api/orders/*");

            String bobTitle="Заказ Бориса "+UUID.randomUUID().toString().substring(0,8);
            create(page,bobTitle,"5");
            Locator bobRow=page.locator("#orders > tr").filter(new Locator.FilterOptions().setHasText(bobTitle));
            assertThat(bobRow.locator("td").nth(2)).hasText("4500");
            page.locator("#user").selectOption("alice");
            assertThat(page.locator("#orders > tr").filter(new Locator.FilterOptions().setHasText(bobTitle))).hasCount(0);
            record(root,checks,new LinkedHashMap<>(Map.of("check","Обычная смена пользователя","result","Список содержит только свои заказы")));

            int before=page.locator("#orders > tr").count();
            page.getByLabel("Название заказа").fill("Я".repeat(81));
            Response invalid=page.waitForResponse(r -> r.request().method().equals("POST") && r.url().equals(base+"/api/orders"), () -> button(page,"Создать заказ").click());
            if(invalid.status()!=400) throw new AssertionError("81 characters must be rejected");
            String error=App.JSON.readTree(invalid.text()).path("message").asText();
            assertThat(page.getByRole(AriaRole.ALERT)).hasText(error);
            assertThat(page.locator("#orders > tr")).hasCount(before);
            record(root,checks,new LinkedHashMap<>(Map.of("check","81 символ в UI","status",invalid.status(),"rows_unchanged",true)));

            String xss="<img src=x onerror=alert(1)>";
            create(page,xss,"1");
            Locator safeRow=page.locator("#orders > tr").filter(new Locator.FilterOptions().setHasText(xss));
            assertThat(safeRow.locator("td").first()).hasText(xss);
            assertThat(safeRow.locator("img")).hasCount(0);
            record(root,checks,new LinkedHashMap<>(Map.of("check","HTML в названии","literal_text",true,"img_elements",0,"dialogs",dialogs.get())));

            page.setViewportSize(390,844);
            Object dimensions=page.evaluate("() => ({viewport:innerWidth,documentWidth:document.documentElement.scrollWidth})");
            record(root,checks,new LinkedHashMap<>(Map.of("check","Viewport 390x844","dimensions",dimensions,"limitation","Desktop Chromium emulation, not a physical phone")));
            page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setPath(root.resolve("ui-mobile-390.png")));
            System.out.println(App.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(checks));
        }
    }
}
