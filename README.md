# Тесты магазина

Нужны Java 21 и Maven 3.9+.

Проверено на macOS 15.2: Java 21.0.13.1, Maven 3.9.9, Playwright 1.56.0.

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

Открыть http://127.0.0.1:8080. Остановить - Ctrl+C. После остановки заказы удаляются.

## Проверки

```bash
java tools/RunChecks.java preflight  # проверка окружения
java tools/RunChecks.java full       # все тесты
java tools/RunChecks.java smoke      # три основных сценария
java tools/RunChecks.java failure    # проверка падения CI
```

В `full` входят 10 сценариев и 3 проверки окружения.
В `smoke` - расчёт скидки, защита чужого заказа и создание с отменой через UI.
Результаты сохраняются в `artifacts/`. Отчёт Allure: `mvn allure:serve`.
Сохранённые прогоны, CSV и исследование - в `results/`; выводы - в [отчёте](Отчёт.md).

## CI

На push и pull request GitHub Actions запускает `full`.
Другой режим можно выбрать в **Actions -> Checks -> Run workflow**.
Логи и отчёты доступны в **Artifacts** на странице запуска.

## Нагрузка

При запущенном приложении:

```bash
java tools/LoadProbe.java http://127.0.0.1:8080 100 2
```

[Задание](docs/Задание.md) · [Спецификация](docs/Спецификация.md) · [Отчёт](Отчёт.md)
