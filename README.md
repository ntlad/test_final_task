# Тесты магазина

Нужны Java 21 и Maven 3.9+.

## Подготовка

```bash
mvn test-compile
mvn exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
```

На Linux для установки браузера используйте `install --with-deps chromium`.

## Запуск приложения

```bash
mvn compile exec:java -Dexec.mainClass=ru.mts.itmo.finalwork.App
```

Открыть http://127.0.0.1:8080. Остановить — Ctrl+C. После остановки заказы удаляются.

## Проверки

```bash
java tools/RunChecks.java preflight  # проверка окружения
java tools/RunChecks.java full       # все тесты
java tools/RunChecks.java smoke      # три основных сценария
java tools/RunChecks.java failure    # проверка падения CI
```

В тестах пока заглушки, поэтому `full` завершится с ошибкой. Для `smoke` ещё нужно выбрать три теста.
Результаты сохраняются в `artifacts/`. Отчёт Allure: `mvn allure:serve`.

## CI

На push и pull request GitHub Actions запускает `preflight`.
Другой режим можно выбрать в **Actions → Checks → Run workflow**.
Логи и отчёты доступны в **Artifacts** на странице запуска.

## Нагрузка

При запущенном приложении:

```bash
java tools/LoadProbe.java http://127.0.0.1:8080 100 2
```

[Задание](docs/Задание.md) · [Спецификация](docs/Спецификация.md) · [Отчёт](Отчёт.md)
