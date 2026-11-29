# REPORT.md — MVP «Cargo Tracker»

Учёт закупок с **1688 / Taobao** с автоматическим расчётом полной себестоимости каждой позиции
(товар + доставка по Китаю + комиссия байера + карго-доставка до нашего склада).

Работы выполнены по правилам проекта из `AGENTS.md`: Spring Boot 3 + Spring Security 6 (JWT),
Spring Data JPA + MySQL 8, `BigDecimal` с `RoundingMode.HALF_UP` для всех денег, React (Vite,
TypeScript, Ant Design, Axios, React Router), слои `Controller → Service → Repository`,
контроллеры отдают только DTO.

---

## 1. Что сделано

### 1.1 Структура монорепозитория

```
cargo-tracker/
├── AGENTS.md
├── REPORT.md                     ← этот файл
├── .gitignore
├── db/create_database.sql        ← разовая команда создания БД
├── backend/                      ← Maven, Java 17, Spring Boot 3.3.5
│   ├── pom.xml
│   └── src/main/java/com/cargotracker/
│       ├── CargoTrackerApplication.java
│       ├── config/               (SecurityConfig, AdminBootstrapInitializer)
│       ├── entity/               (User, Role, BatchStatus, PurchaseBatch, BatchItem, CargoBox)
│       ├── repository/           (+ repository/projection — закрытые проекции сводки)
│       ├── dto/                  (auth, batch, item, box, error, export)
│       ├── security/             (JwtService, JwtAuthenticationFilter, AuthUser, ...)
│       ├── service/              (+ service/cost/CostCalculator, service/support/BatchAccessGuard)
│       ├── exception/            (+ GlobalExceptionHandler)
│       └── web/                  (4RestController-а)
│   └── src/test/java/com/cargotracker/ (3 тест-класса, 18 тестов)
└── frontend/                     ← Vite + React 18 + TypeScript + Ant Design 5 + Axios
    ├── vite.config.ts            ← dev-прокси /api → http://localhost:8080
    ├── .env.example
    └── src/
        ├── api/                  (client.ts с перехватчиками, types.ts, 4 api-модуля, tokenStore)
        ├── auth/                 (AuthContext, ProtectedRoute)
        ├── pages/                (Login, Register, Batches, BatchDetail)
        ├── components/           (AppLayout, batch/, items/, boxes/)
        ├── constants/, utils/
        └── main.tsx, App.tsx, styles.css
```

Объём: **52** основных Java-класса + **3** тест-класса (~3 200 строк), **27** TS/TSX-файлов
(~2 300 строк). Самый большой файл — 256 строк, то есть лимит 300–400 строк не превышен нигде.

### 1.2 Backend: созданные модули

| Слой | Классы | Назначение |
| --- | --- | --- |
| Сущности | `User`, `Role`, `BatchStatus`, `PurchaseBatch`, `BatchItem`, `CargoBox` | 4 таблицы: `users`, `purchase_batches`, `batch_items`, `cargo_boxes`. Все деньги/весы — `DECIMAL` с явным `precision/scale` |
| Репозитории | `UserRepository`, `PurchaseBatchRepository`, `BatchItemRepository`, `CargoBoxRepository`, `BatchItemTotals`, `BatchBoxTotals` | JDBC-запросы только с привязкой к владельцу; сводка партии — двумя агрегирующими запросами (closed projection) |
| DTO (records) | `RegisterRequest`, `LoginRequest`, `RefreshRequest`, `AuthResponse`, `UserDto`, `TokenPair`, `BatchRequest`, `BatchResponse`, `CostSummaryDto`, `BatchItemRequest`, `BatchItemResponse`, `CargoBoxRequest`, `CargoBoxResponse`, `ErrorResponse`, `ExcelFile` | Сущности наружу не отдаются ни в одном эндпоинте |
| Security | `JwtService` (JJWT 0.12.6, HS256), `JwtAuthenticationFilter`, `AuthUser`, `AppUserDetailsService`, `RestSecurityErrorHandler`, `SecurityConfig` | Stateless JWT: access (15 мин) + refresh (7 дней), роли `ADMIN`/`USER`, `SecurityFilterChain` c лямбда-конфигурацией |
| Исключения | `NotFoundException`, `BusinessRuleException`, `InvalidCredentialsException`, `InvalidTokenException`, `GlobalExceptionHandler` | Единый JSON-ответ ошибки + `fieldErrors` для подсветки полей в форме |
| Сервисы | `AuthService`, `PurchaseBatchService`, `BatchItemService`, `CargoBoxService`, `CostCalculationService`, `CostCalculator`, `ExcelExportService`, `BatchAccessGuard` | Бизнес-логика, пересчёт себестоимости, экспорт `.xlsx` |
| Контроллеры | `AuthController`, `PurchaseBatchController`, `BatchItemController`, `CargoBoxController` | `/api/auth/*`, `/api/batches/*`, `/api/items/*`, `/api/boxes/*` |
| Конфиг | `AdminBootstrapInitializer` | Если таблица `users` пуста — создаёт администратора (`app.admin.*` в `application.properties`) |

### 1.3 Схема данных (коротко)

* `users` — `username`, `email` (уникальные), `password` (BCrypt), `role` (`ADMIN`/`USER`).
* `purchase_batches` — привязка к `user_id`, `name`, `status`, `localCurrency`,
  `rate_cny_to_local`, `rate_usd_to_local`, `commission_percent`. Курсы хранятся **на партии**,
  а не глобально: разные партии одного пользователя могли покупаться по разным курсам.
* `batch_items` — `unit_price_cny`, `quantity`, `china_shipping_cny`, `weight_kg_per_unit`,
  `china_tracking_no`, `box_id` (nullable — «товар ещё не упакован»), **и 6 расчётных полей**:
  `goods_cost_local`, `china_shipping_cost_local`, `buyer_commission_cost_local`,
  `cargo_cost_per_unit_local`, `cost_per_unit_local`, `total_cost_local`.
* `cargo_boxes` — `box_number` (уникален в пределах партии), `gross_weight_kg`,
  `tariff_per_kg_usd`, `packing_usd`, `insurance_usd`, габариты, расчётные
  `cargo_cost_usd`, `cargo_cost_local`, `net_weight_kg`.

То, что посчитано, **лежит в базе**, а не пересчитывается «на лету» при каждой выдаче: список
партий читается одним агрегирующим запросом, а Excel-экспорт берёт уже готовые суммы.

### 1.4 REST API

| Метод / путь | Что делает | Доступ |
| --- | --- | --- |
| `POST /api/auth/register` | Регистрация (всегда роль `USER`) | все |
| `POST /api/auth/login` | Логин, возвращает access + refresh + профиль | все |
| `POST /api/auth/refresh` | Обновление пары токенов по refresh-токену | все |
| `GET /api/auth/me` | Текущий пользователь | авторизованные |
| `GET /api/batches` | Список партий пользователя + сводка затрат | авторизованные |
| `POST /api/batches` | Создать партию (курсы, комиссия, валюта) | авторизованные |
| `GET/PUT/DELETE /api/batches/{id}` | Карточка / правка / удаление партии | владелец |
| `GET /api/batches/{id}/export` | Скачивание `.xlsx` (3 листа) | владелец |
| `GET/POST /api/batches/{id}/items` | Список / добавление позиции | владелец |
| `PUT/DELETE /api/items/{itemId}` | Правка / удаление позиции | владелец |
| `GET/POST /api/batches/{id}/boxes` | Список / добавление карго-коробки | владелец |
| `PUT/DELETE /api/boxes/{boxId}` | Правка / удаление коробки | владелец |

Любая запись (`POST/PUT/DELETE`) автоматически вызывает `CostCalculationService.recalculateBatch(...)`
— поэтому в БД всегда актуальные себестоимости, а фронтенд просто перезапрашивает список.

### 1.5 Frontend: созданные экраны и компоненты

* `api/client.ts` — экземпляр Axios + **два перехватчика**: запрос подставляет
  `Authorization: Bearer <access>`, ответ на `401` делает **один** общий `refresh`-запрос
  (очередь через `refreshPromise`, флаг `_retried`, защита от зацикливания) и повторяет исходный
  запрос; если refresh не удался — разлогин и редирект на `/login?reason=expired`.
* `api/types.ts` — TypeScript-типы, 1-в-1 повторяющие DTO бэкенда.
* `auth/AuthContext.tsx`, `auth/ProtectedRoute.tsx` — состояние пользователя, восстановление
  сессии из `localStorage` через `/auth/refresh`, защита маршрутов.
* `pages/LoginPage.tsx`, `pages/RegisterPage.tsx`.
* `pages/BatchesPage.tsx` — таблица партий (курсы, статус, вес, карго, итоговая себестоимость) +
  4 карточки суммарной статистики + создание/правка/удаление/экспорт.
* `pages/BatchDetailPage.tsx` — карточки курсов и структуры себестоимости, вкладки «Товары» и
  «Коробки карго», кнопка «Пересчитать».
* `components/batch/` — `BatchFormModal` (партия), `SummaryCards`, `ExportButton`.
* `components/items/` — `ItemsTable` (с итоговой строкой), `ItemFormModal` (с живой прикидкой
  себестоимости ещё до сохранения).
* `components/boxes/` — `BoxesTable`, `BoxFormModal` (формула коробки показана прямо в форме).
* `utils/format.ts` (Intl-форматирование денег/веса/процентов), `utils/formErrors.ts`
  (ошибки валидации 422 → подсветка полей Ant Design), `constants/batch.ts` (статусы, цвета,
  «только чтение» для `CLOSED`/`CANCELLED`).

### 1.6 Результаты проверок

| Проверка | Результат |
| --- | --- |
| `mvn test` (backend) | `BUILD SUCCESS`, **Tests run: 18, Failures: 0, Errors: 0** (`CostCalculatorTest` — 7, `CostCalculationServiceTest` — 4, `AuthControllerTest` — 7) |
| `npm run build` (frontend) | успешно: `tsc --noEmit` без ошибок + `vite build` (3 099 модулей, `dist/` собран) |

Тесты покрывают именно то, что требовалось: чистый расчёт `CostCalculator`, оркестрацию
`CostCalculationService` (Mockito, проверка, что доли коробки распределяются по весу и что
`saveAll` сохраняет пересчитанные значения) и `AuthController` (регистрация/логин/refresh/валидация
через `MockMvc`).

---

## 2. Как это работает (теория простыми словами)

### 2.1 JWT и `OncePerRequestFilter`

HTTP не помнит, «кто» прислал запрос, поэтому сервер каждый раз читает токен.
`JwtAuthenticationFilter` наследуется от `OncePerRequestFilter` — это обещание «выполниться ровно
один раз на запрос» (иначе фильтр мог бы сработать повторно при внутреннем `forward`).

Что происходит в `doFilterInternal`:

1. Берём заголовок `Authorization: Bearer ...`.
2. `JwtService.readAuthUser(token, "access")` проверяет подпись (HS256, secret из `jwt.secret`),
   срок годности и **тип токена** — refresh-токен вместо access не примут.
3. Если всё ок, кладём в `SecurityContextHolder` объект `AuthUser` (id, username, роль) с authority
   `ROLE_USER`/`ROLE_ADMIN`.
4. Если токена нет или он битый — контекст остаётся пустым, а `SecurityConfig` сам отвечает `401`
   через `AuthenticationEntryPoint` (`RestSecurityErrorHandler`).

В `SecurityConfig` нет устаревшего `WebSecurityConfigurerAdapter`: только `SecurityFilterChain`
с лямбдами, `csrf disable` (у нас REST + токен в заголовке, cookie не используем),
`sessionCreationPolicy(STATELESS)` и `addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)`.

Дальше контроллеры получают пользователя через `@AuthenticationPrincipal AuthUser authUser` —
это и есть источник «чьи данные» для изоляции.

### 2.2 Изоляция данных по пользователю

Правило: пользователь никогда не видит чужие партии. Реализовано не «на честном слове», а в двух
местах:

* `PurchaseBatchRepository.findByIdAndUserId(batchId, userId)`, `BatchItemRepository
  .findByIdAndUserId`, `CargoBoxRepository.findByIdAndUserId` — доступ к строке возможен только
  вместе с проверкой владельца (через `JOIN` в самом запросе).
* `BatchAccessGuard.requireBatch(...)` — единая точка: если партия чужая или удалённая, бросается
  `NotFoundException` → HTTP `404`. Клиент не узнаёт, существует ли чужая партия.

Дополнительно `BatchAccessGuard.assertEditable(...)` блокирует правки в статусах `CLOSED`
и `CANCELLED` (иначе «зафиксированная» себестоимость поехала бы задним числом). Фронтенд зеркалит
это правило: кнопки правки задизейблены, пока партия закрыта.

### 2.3 Формула себестоимости (и почему карта «Карго» делится по весу)

Всё считается в **локальной валюте партии** (например, рубли), а исходные цены приходят в юанях и
долларах. Для каждой позиции:

```
1) Товар          goods      = unitPriceCny · quantity · rateCnyToLocal
2) Доставка КНР   shipping   = chinaShippingCny · rateCnyToLocal
3) Комиссия       commission = (goodsCNY + shippingCNY) · commissionPercent / 100 · rateCnyToLocal
4) Карго          cargo      = доля коробки, в которую упакована позиция
5) Итого          total      = goods + shipping + commission + cargo
6) За 1 штуку     perUnit    = total / quantity
```

Стоимость карго-коробки:

```
boxCostUsd   = grossWeightKg · tariffPerKgUsd + packingUsd + insuranceUsd
boxCostLocal = boxCostUsd · rateUsdToLocal
```

Ключевой момент — **распределение стоимости коробки по позициям**
(`CostCalculator.splitBoxCostLocal`):

```
доля позиции = boxCostLocal · (нетто-вес позиции / суммарный нетто-вес всех позиций коробки)
```

то есть тяжёлый товар «везёт» больше доставки, чем лёгкий. Если вес у всех позиций коробки нулевой
(вес ещё не заполнен), стоимость делится **пропорционально количеству**, чтобы деньги доставки
никуда не пропали. Товары без коробки (`box_id = null`) остаются без карго-составляющей — так
корректно считается промежуточное состояние «товар выкуплен, но ещё не упакован».

**Числовой пример** (из unit-теста): коробка 25 кг, тариф 3.4 $/кг, упаковка 10 $ →
`25 · 3.4 + 10 = 95 $`; при курсе 100 ₽/$ это 9 500 ₽. В коробке два товара с нетто-весом
2.5 кг и 15 кг (всего 17.5 кг): лёгкий получает `9500 · 2.5/17.5 = 1 357.14 ₽`, тяжёлый —
`9500 · 15/17.5 = 8 142.86 ₽`. В тесте проверяется ровно это, включая пересчёт при изменении веса.

### 2.4 Почему `BigDecimal`, а не `double`

`double` — двоичная дробь: `0.1 + 0.2 = 0.30000000000000004`. На тысячах позиций и коробках ошибка
накапливается и «бьётся» копейка в итогах. Поэтому:

* все деньги/курсы/веса — `BigDecimal`, в БД — `DECIMAL(18,4/6)` и `DECIMAL(18,2)`;
* **два масштаба**: промежуточный `CALC_SCALE = 10` (при делении на вес/количество не теряем знаки)
  и финальный `MONEY_SCALE = 2` с `RoundingMode.HALF_UP` (округление «как в кассе»: 0.005 → 0.01);
* `zeroIfNull` страхует от `NullPointerException` в агрегатах и формулах.

### 2.5 Автоматический пересчёт после любого изменения

`CostCalculationService` — оркестратор: он загружает партию, позиции и коробки, зовёт чистый
`CostCalculator` (в котором нет ни Spring, ни БД — поэтому расчёт тестируется как обычная функция)
и сохраняет результаты.

Порядок пересчёта важен:

1. считаем стоимость каждой коробки (нужен вес брутто и тариф) и **её нетто-вес** (сумма весов
   лежащих в ней товаров — фронтенд показывает эти два числа рядом, чтобы видеть «полезность» коробки);
2. раскладываем стоимость коробки по её позициям;
3. для каждой позиции пересчитываем товар/доставку КНР/комиссию/итог/цену за штуку;
4. считаем сводку партии.

Вызов `recalculateBatch(batchId)` стоит в **каждой** мутации: создание/правка/удаление партии,
позиции, коробки, а также перед выдачей одной партии (`PurchaseBatchService.get`). Поэтому смена
курса в партии мгновенно меняет себестоимость каждой позиции, и вручную ничего «обновлять» не нужно.

### 2.6 Сводка партии без N+1

Для списка партий полный пересчёт не делаем — используем уже сохранённые расчётные поля.
`BatchItemRepository.readTotals` и `CargoBoxRepository.readTotals` — это JPQL-агрегаты
(`count`, `sum`), результат в **closed projection** (`BatchItemTotals`, `BatchBoxTotals`):
Spring Data сам генерирует прокси-объект по getter-ам интерфейса, поэтому в память не грузятся
все товары и коробки, а конструктор DTO не зависит от порядка полей запроса.

### 2.7 Перехватчики Axios (`frontend/src/api/client.ts`)

* **Request interceptor** — берёт access-токен из `tokenStore` (`localStorage`) и подставляет
  `Authorization: Bearer ...` во все запросы. Не нужно думать о токене в каждом компоненте.
* **Response interceptor** — ловит `401`. Access живёт 15 минут, поэтому большинство запросов
  отваливается именно на нём. Логика: не лезем в refresh для самих эндпоинтов `/auth/*`; один общий
  `refreshSession()` на все параллельные `401` (иначе 10 упавших запросов сделают 10 refresh-запросов);
  повторяем исходный запрос один раз (`_retried`); если refresh-токена нет или он недействителен —
  чистим хранилище и уводим пользователя на `/login`.
* `downloadBatchExcel(...)` в `batch.api.ts` — отдельный путь: ответ `responseType: 'blob'`, имя файла
  берётся из заголовка `Content-Disposition`, затем создаётся временная `<a download>`.

### 2.8 Экспорт в Excel (Apache POI)

`ExcelExportService` (SXSSF — потоковый режим, работает на больших партиях) создаёт `.xlsx` из трёх
листов: «Партия» (курсы, комиссия, веса, 4 слагаемые себестоимости, итог), «Товары» (все позиции с
раскладкой по слагаемым и ценой за штуку) и «Коробки» (веса, тариф, итог в $ и в локальной валюте).
Стили (денежный формат, выделение итогов) применяются к ячейкам, а не к колонкам, поэтому файл
пригоден для дальнейшего пересчёта в Excel.

### 2.9 Статусы партии

`DRAFT → PURCHASING → IN_TRANSIT → RECEIVED → CLOSED`, плюс `CANCELLED`.
`CLOSED`/`CANCELLED` — только чтение (и на бэкенде, и на фронте), `RECEIVED` редактировать можно:
пересчёт после фактического взвешивания — нормальная ситуация.

---

## 3. Инструкция по запуску

### 3.0 Окружение (что уже стоит на этой машине)

| Компонент | Где |
| --- | --- |
| JDK 17 | `D:\inteljidea\17jdk` (в `PATH` нет `java`, нужен `JAVA_HOME`) |
| Maven 3.9.3 | `C:\Users\User\.m2\wrapper\dists\apache-maven-3.9.3-bin\326f10f4\apache-maven-3.9.3\bin\mvn.cmd` |
| Node/npm | `D:\nodejs` (Node 22) |
| MySQL 8 | служба `MySQL80` установлена, но во время разработки была **остановлена** |

### 3.1 Шаг 1 — подготовить MySQL

```bat
:: запустить службу (нужны права администратора)
net start MySQL80

:: создать базу (пароль по умолчанию root)
"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -uroot -proot < D:\cargo-tracker\db\create_database.sql
```

Если MySQL под другим логином/паролем — поправьте `backend/src/main/resources/application.properties`
(`spring.datasource.username` / `password`). Таблицы Hibernate создаст сам
(`spring.jpa.hibernate.ddl-auto=update`) при первом запуске.

### 3.2 Шаг 2 — backend (порт 8080)

```bat
cd D:\cargo-tracker\backend
set JAVA_HOME=D:\inteljidea\17jdk
mvn spring-boot:run
```

Если `mvn` не в `PATH` (как здесь):

```bat
cd D:\cargo-tracker\backend
set JAVA_HOME=D:\inteljidea\17jdk
C:\Users\User\.m2\wrapper\dists\apache-maven-3.9.3-bin\326f10f4\apache-maven-3.9.3\bin\mvn.cmd spring-boot:run
```

При старте, если таблица `users` пуста, создаётся администратор из `application.properties`:
логин `admin`, пароль `admin123` (пароль и `jwt.secret` обязательно поменять для продакшена;
секрет можно передать переменной окружения, не меняя файл).

### 3.3 Шаг 3 — frontend (порт 5173)

```bat
cd D:\cargo-tracker\frontend
npm install
copy .env.example .env
npm run dev
```

Открыть <http://localhost:5173>. Vite проксирует `/api` на `http://localhost:8080`
(настроено в `vite.config.ts`), поэтому CORS на время разработки не мешает, а в `SecurityConfig`
CORS всё равно настроен под `http://localhost:5173` — это нужно для боевого деплоя.

### 3.4 Шаг 4 — проверочный сценарий в интерфейсе

1. «Регистрация» → создать пользователя (или войти `admin/admin123`).
2. «Новая партия»: название, валюта `RUB`, курсы `CNY → 12.5`, `USD → 90`, комиссия `5 %`.
3. Вкладка «Товары» → «Добавить товар»: 100 шт чехлов, цена `8.5 ¥`, доставка по Китаю `120 ¥`,
   вес `0.18 кг`. В форме сразу видна прикидка себестоимости за штуку **без** карго.
4. Вкладка «Коробки карго» → «Добавить коробку»: `BOX-001`, брутто `24 кг`, тариф `3.6 $/кг`,
   упаковка `8 $`, страховка `5 $`.
5. Вернуться в «Товары» и в поле «Коробка карго» выбрать `BOX-001` → сохранить. В колонках
   «Карго / шт» и «Себестоимость / шт» появятся новые значения, сводка сверху пересчитается.
6. Менять курсы партии (кнопка «Настройки партии») — себестоимость **всех** позиций пересчитается
   автоматически; то же происходит при изменении веса товара или тарифа коробки.
7. «Скачать Excel» → `.xlsx` с тремя листами.

### 3.5 Шаг 5 — тесты и сборка

```bat
cd D:\cargo-tracker\backend  && mvn test
cd D:\cargo-tracker\frontend && npm run build
```

### 3.6 Быстрая проверка API из консоли (без браузера)

```bash
curl -s -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"demo","email":"demo@mail.com","password":"demo12345"}'

# токен из ответа (accessToken) подставляем в следующие запросы
curl -s -H "Authorization: Bearer <TOKEN>" http://localhost:8080/api/batches
```

---

## 4. На что обратить внимание (что стоит изучить самостоятельно)

1. **`backend/src/main/java/com/cargotracker/service/cost/CostCalculator.java`** — сердце проекта.
   Чистые `BigDecimal`-формулы без Spring и БД: `boxCargoCostUsd`, `splitBoxCostLocal`
   (распределение доставки по весу с запасным вариантом «по количеству»), `costItem`.
   Обратите внимание на два масштаба (`CALC_SCALE`/`MONEY_SCALE`) и на то, что округление ставится
   только в конце каждого шага — так итоги сходятся до копейки.

2. **`backend/src/main/java/com/cargotracker/service/CostCalculationService.java`** — как чистая
   математика превращается в транзакционную операцию: загрузка партии, `priceBoxes(...)`
   (коробка → доли по позициям), запись результатов в `batch_items`/`cargo_boxes`, сборка
   `CostSummaryDto`. Поняв этот файл, вы понимаете весь цикл «изменили курс → обновилась
   себестоимость».

3. **`frontend/src/api/client.ts`** — единая точка работы с API: два перехватчика Axios, очередь на
   `refresh` (один общий промис вместо нескольких), защита от повторного refresh, понятный разбор
   ошибок (`errorMessage`, `fieldErrors`), плюс скачивание файла как `Blob` в `api/batch.api.ts`.

Полезно посмотреть рядом: `config/SecurityConfig.java` (как выглядит актуальный Spring Security 6),
`service/support/BatchAccessGuard.java` (изоляция данных и блокировка закрытых партий),
`repository/BatchItemRepository.java` (closed projection вместо выборки всех товаров).

---

## 5. Что осталось за рамками MVP (осознанные ограничения)

* **Runtime-проверка с MySQL не выполнялась**: служба `MySQL80` на машине остановлена, поэтому
  бэкенд не стартовал с реальной БД. Проверены сборка, 18 unit-тестов и продакшен-сборка фронтенда;
  после запуска MySQL схема создастся автоматически (`ddl-auto=update`).
* `GET /api/batches` делает по 2 count-запроса на партию (умеренный N+1). Для сотен партий стоит
  вынести сводку в один запрос с `group by` или в материализованную вьюху.
* Курсы валют хранятся как факт партии, но нет истории курсов и авто-обновления с внешнего API;
  нет учёта фактического (взвешенного) веса и объёмного веса, частичных поставок, растаможки и
  наценки — это следующий слой.
* Миграции: вместо `ddl-auto=update` в проде лучше Flyway/Liquibase.
* Refresh-токены stateless (не отзываются). Для отзыва нужна таблица «чёрного списка»
  refresh-токенов или хранение refresh-токена в БД.
* `jwt.secret` и `app.admin.password` в `application.properties` — только для локальной разработки.
