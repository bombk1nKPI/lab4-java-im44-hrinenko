## Технології розробки на платформі Java 

# Лабораторна робота №4

# Метадані

**Тема:** Високопродуктивні сервіси на віртуальних потоках (Virtual Threads & Performance Benchmarking).  
**Мета:** Навчитися проєктувати високонавантажені I/O-bound сервіси нової генерації на стабільних механізмах Java 25 LTS, вимірювати та аналізувати метрики продуктивності (пропускна здатність, затримки latency, споживання пам'яті Heap та накладні витрати на потоки ОС) при масштабуванні до десятків тисяч одночасних запитів.

# Завдання

Необхідно розробити утилітарний сервіс обробки та агрегації даних відповідно до обраного варіанта. Сервіс **повинен містити три незалежні реалізації** одного й того самого бізнес-сценарію для порівняльного аналізу:

1. **Класична модель на платформних потоках**: використання пулу `ThreadPoolExecutor` з обмеженою кількістю потоків операційної системи (наприклад, фіксований пул на 10 потоків).  
2. **Асинхронна модель на CompletableFuture**: побудова неблокуючих реактивних ланцюжків із комбінуванням результатів через `CompletableFuture.allOf()` або `supplyAsync()`.  
3. **Сучасна модель на Virtual Threads**: використання легковагових віртуальних потоків (`Executors.newVirtualThreadPerTaskExecutor()`) для виконання блокуючих I/O-операцій без вичерпання ресурсів операційної системи.

Провести навантажувальний бенчмаркінг усіх підходів, виконати аналіз результатів.

## Точна специфікація пакетів, класів та методів

Усі класи повинні знаходитися в пакеті `ua.kpi.comsys.vthreads`.

## Вимоги до навантажувального бенчмаркінгу

Написати клас `PerformanceBenchmarkMain`, який запускає навантажувальний тест на 10 000 послідовно-паралельних запитів для кожного з 3 підходів (ThreadPool, CompletableFuture, Virtual Threads). Виміряти та вивести у консоль:

1. Загальний час виконання (Total Throughput / Latency).  
2. Кількість створених платформних потоків ОС під час піку.  
3. Споживання оперативної пам'яті (Heap Usage).

**Алгоритм проведення бенчмаркінгу:**

1. Фаза разогріву (Warm-up Phase): Виконати 1 000 запитів для прогріву JIT-компілятора Java.  
2. Замір фази виконання (Execution Phase): Виконати 10 000 паралельних запитів.  
3. Фіксація метри**к:**  
* **Throughput:** Кількість виконаних запитів за секунду (ops/sec).  
* **Latency Distribution:** Виміряти p50, p95 та p99 latency у мілісекундах.  
* **Peak Thread Count:** Зафіксувати максимальну кількість платформних потоків ОС через `ManagementFactory.getThreadMXBean().getPeakThreadCount()`.  
* **Heap Usage:** Обчислити використану оперативну пам’ять у мегабайтах: `(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)`.

### Варіант V=2: Фінансовий скоринг позичальників

#### Модель даних 

`package ua.kpi.comsys.vthreads;`

`import java.math.BigDecimal;`

`public record CreditRequest(`  
  `String taxId,`  
  `BigDecimal requestedAmount,`  
  `int termMonths`  
`) {}`  
`public record RiskScore(`  
  `String agencyName,`  
  `int score,`  
  `boolean isBlacklisted`  
`) {}`  
`public record ScoringVerdict(`  
  `String traceId,`  
  `CreditRequest request,`  
  `int finalScore,`  
  `boolean approved,`  
  `long processingTimeMs`  
`) {}`

#### Специфікація сервісу та API

`package ua.kpi.comsys.vthreads;`

`public interface FinancialScoringEngine {`  
  `ScoringVerdict evaluateRequest(CreditRequest request);`  
`}`

#### Архітектура взаємодії моделей даних та потік обробки (Scoring & Blacklist Validation):

* **Крок 1 (Валідація):** Клієнт передає `CreditRequest(taxId, requestedAmount, termMonths)`.  
* **Крок 2 (Паралельне опитування бюро):** Сервіс опитує 3 оціночні агентства (`Bureau CreditHistory`, `BankInternalScoring`, `BlacklistRegistry`). Запити виконуються паралельно з блокуючою затримкою 300–700 мс.  
* **Крок 3 (Обчислення фінального бала та перевірка стоп-факторів):** Кожне агентство повертає `RiskScore(agencyName, score, isBlacklisted)`.  
  * Підраховується середній арифмецевтичний балл: `finalScore = (score1 + score2 + score3) / 3`.  
  * Якщо **хоча б один** провайдер повернув `isBlacklisted == true`, то `approved = false`, а підсумковий `finalScore` обнуляється (`0`).  
  * Якщо `isBlacklisted == false`, то кредитна заявка вважається схваленою (`approved = true`), якщо `finalScore >= 650`.  
* **Крок 4 (Формування вердикту):** Створюється `ScoringVerdict` із `traceId` (`"TRACE-FIN-" + UUID`), виміряним часом `processingTimeMs` та підсумковим рішенням.

#### Матриця допустимих значень та правил валідації

| Модель / поле | Тип даних | Допустимі значення / Шаблон | Поведінка при порушенні |
| ----- | ----- | ----- | ----- |
| **CreditRequest taxId** | `String` | 10 цифрових символів (Український ІПН: `"\\d{10}"`) | `IllegalArgumentException` |
| **CreditRequest requestedAmount** | `BigDecimal` | Позитивне значення в діапазоні `[1000.00, 1000000.00] UAH` | `IllegalArgumentException` |
| **CreditRequest termMonths** | `int` | Ціле число від `1` до `120` місяців | `IllegalArgumentException` |
| **RiskScore score** | `int` | Кредитний рейтинг від `300` до `850` | Авто-генерація в бюро |

# 

# Вимоги до виконання лабораторної роботи

* GitHub Repository: Код розміщено у відкритому репозиторії на GitHub..  
* `Gradle` та `Version Catalog`: Проєкт конфігурується через `Gradle` із каталогом версій `gradle/libs.versions.toml.`  
* `README.md`: Файл у корені репозиторію має містити: опис проєкту, розрахунок варіанта та інструкцію із запуску тестів.     
* Здача: Прикріпити в Classroom посилання на репозиторій.

# Критерії оцінювання (Максимум 100 балів)

| Критерій | Бали |
| :---- | :---- |
| Реалізація Virtual Threads. Коректне використання `Executors.newVirtualThreadPerTaskExecutor()` без витоків ресурсів та зависань.   | 30 |
| Реалізовано всі 3 підходи (`ThreadPoolExecutor`, `CompletableFuture`, `VirtualThreads.` | 20 |
| Наявність класу вимірювання продуктивності на 10 000 запитів із порівняльним звітом. | 20 |
| Обробка винятків та валідація: Перевірка вхідних даних, генерація `IllegalArgumentException` та обробка збоїв I/Oх. | 10 |
| Дотримання пакетної структури `ua.kpi.comsys.vthreads.` Збірка за допомогою `Gradle` та використання libs.versions.toml. | 15 |
| Якість коду та Git: Осмислені коміти, дотримання Code Style, наявність README.md.   | 5 |

