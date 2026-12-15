import com.microsoft.playwright.*;
import com.microsoft.playwright.options.AriaRole;
import ru.mts.itmo.finalwork.App;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

public class ListRaceResearch {
    public static void main(String[] args)throws Exception {
        String base=args[0];Path root=Path.of(args[1]);
        List<Map<String,Object>> checks=new ArrayList<>();
        try(Playwright pw=Playwright.create();Browser browser=pw.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true))) {
            Page page=browser.newPage();page.setDefaultTimeout(5000);page.navigate(base);
            page.locator("#user").selectOption("bob");
            assertThat(page.locator("#orders > tr")).hasCount(2);
            AtomicReference<Route> delayed=new AtomicReference<>();
            page.route("**/api/orders",route->{if(route.request().method().equals("GET")&&delayed.get()==null)delayed.set(route);else route.resume();});
            page.locator("#user").selectOption("alice");
            page.waitForCondition(()->delayed.get()!=null);
            page.locator("#user").selectOption("bob");
            assertThat(page.locator("#orders > tr")).hasCount(2);
            APIResponse response=delayed.get().fetch();
            var actual=App.JSON.readTree(response.text());
            if(response.status()!=200||actual.isEmpty()||!actual.get(0).path("owner").asText().equals("alice"))throw new AssertionError("Expected real Alice list");
            delayed.get().fulfill(new Route.FulfillOptions().setResponse(response));
            assertThat(page.locator("#orders > tr")).hasCount(actual.size());
            Map<String,Object> race=new LinkedHashMap<>();
            race.put("check","Задержанный список прежнего пользователя");race.put("time_utc",Instant.now().toString());
            race.put("selected_user",page.locator("#user").inputValue());race.put("displayed_owner",actual.get(0).path("owner").asText());
            race.put("displayed_orders",actual.size());race.put("original_authorization",delayed.get().request().headers().get("authorization"));race.put("response_modified",false);
            checks.add(race);
            page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setPath(root.resolve("ui-list-user-race.png")));
            page.unroute("**/api/orders");
            Response denied=page.waitForResponse(r->r.request().method().equals("GET")&&r.url().contains("/api/orders/"),()->page.locator("#orders > tr").first().getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Подробнее").setExact(true)).click());
            if(denied.status()!=403)throw new AssertionError("Backend must still forbid reading the old owner's row");
            assertThat(page.getByRole(AriaRole.ALERT)).hasText("Нет доступа к заказу");
            checks.add(new LinkedHashMap<>(Map.of("check","API защищает чужую строку после гонки","status",denied.status(),"code",App.JSON.readTree(denied.text()).path("code").asText(),"time_utc",Instant.now().toString())));
            page.reload();
            assertThat(page.locator("#user")).hasValue("alice");
            checks.add(new LinkedHashMap<>(Map.of("check","Перезагрузка","result","Выбор пользователя возвращается к alice; детали очищены","time_utc",Instant.now().toString())));
            try(BrowserContext mobile=browser.newContext(new Browser.NewContextOptions().setViewportSize(390,844).setHasTouch(true).setIsMobile(true))) {
                Page phone=mobile.newPage();phone.setDefaultTimeout(5000);phone.navigate(base);
                String title="Проверка touch "+UUID.randomUUID().toString().substring(0,8);
                phone.getByLabel("Название заказа").fill(title);
                phone.getByLabel("Количество",new Page.GetByLabelOptions().setExact(true)).fill("1");
                phone.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Создать заказ").setExact(true)).tap();
                assertThat(phone.getByRole(AriaRole.ALERT)).hasText("Заказ создан");
                Locator row=phone.locator("#orders > tr").filter(new Locator.FilterOptions().setHasText(title));
                Locator cancel=row.getByRole(AriaRole.BUTTON,new Locator.GetByRoleOptions().setName("Отменить").setExact(true));
                cancel.scrollIntoViewIfNeeded();
                phone.screenshot(new Page.ScreenshotOptions().setFullPage(true).setPath(root.resolve("ui-mobile-actions.png")));
                cancel.tap();
                assertThat(phone.getByRole(AriaRole.ALERT)).hasText("Заказ отменён");
                assertThat(row.locator("td").nth(3)).hasText("CANCELLED");
                checks.add(new LinkedHashMap<>(Map.of("check","Touch emulation 390x844","created_and_cancelled",true,"limitation","Не проверены реальная клавиатура и физическое устройство","time_utc",Instant.now().toString())));
            }
        }
        App.JSON.writerWithDefaultPrettyPrinter().writeValue(root.resolve("ui-list-results.json").toFile(),checks);
        System.out.println(App.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(checks));
    }
}
