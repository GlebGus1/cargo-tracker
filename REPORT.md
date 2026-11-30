# REPORT.md — «Cargo Tracker»: MVP + Часть 1 (объём, плотность, тарифы, локализация)

Учёт закупок с **1688 / Taobao** с автоматическим расчётом полной себестоимости каждой позиции
(товар + доставка по Китаю + комиссия байера + карго-доставка до нашего склада).

Работы выполнены по правилам проекта из `AGENTS.md`: Spring Boot 3 + Spring Security 6 (JWT),
Spring Data JPA + MySQL 8, `BigDecimal` с `RoundingMode.HALF_UP` для всех денег, React (Vite,
TypeScript, Ant Design, Axios, React Router), слои `Controller → Service → Repository`,
контроллеры отдают только DTO.

**Что добавлено в Части 1:**

* расчёт **объёма и плотности** карго-коробки (габариты → м³ → кг/м³ → признак «объёмного» груза);
* два способа тарификации доставки — **по весу** (`BY_WEIGHT`) и **по объёму** (`BY_VOLUME`),
  с обратной совместимостью имени поля тарифа (`tariffPerKgUsd` остаётся в БД и в API);
* объём товаров (`м³` на 1 единицу) и распределение стоимости коробки по чистому объёму позиций;
* **полная локализация интерфейса**: русский / английский / китайский (`i18next`), переключатель
  языка в шапке и на страницах входа, значение хранится в `localStorage`;
* **локализованный экспорт в Excel** — подписи листов и колонок на языке интерфейса (`?lang=ru|en|zh`);
* новые тесты: `CostCalculatorTest` (13), `CostCalculationServiceTest` (9), `ExcelExportServiceTest` (6),
  `CargoFlowVolumeBillingIntegrationTest` (6, сквозной тест на H2) + `AuthControllerTest` (7) = **41**.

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
│       ├── entity/               (User, Role, BatchStatus, BillingType, PurchaseBatch, BatchItem, CargoBox)
│       ├── repository/           (+ repository/projection — закрытые проекции сводки)
│       ├── dto/                  (auth, batch, item, box, error, export)
│       ├── security/             (JwtService, JwtAuthenticationFilter, AuthUser, ...)
│       ├── service/              (+ service/cost/CostCalculator, service/export/ExcelLabels,
│       │                            service/support/BatchAccessGuard)
│       ├── exception/            (+ GlobalExceptionHandler)
│       └── web/                  (4 REST-контроллера)
│   └── src/test/java/com/cargotracker/ (5 тест-классов, 41 тест)
└── frontend/                     ← Vite + React 18 + TypeScript + Ant Design 5 + Axios
    ├── vite.config.ts            ← dev-прокси /api → http://localhost:8080
    ├── .env.example
    └── src/
        ├── api/                  (client.ts с перехватчиками, types.ts, 4 api-модуля, tokenStore)
        ├── auth/                 (AuthContext, ProtectedRoute)
        ├── i18n/                 (index.ts + locales/ru.json, en.json, zh.json — по 306 строк)
        ├── pages/                (Login, Register, Batches, BatchDetail)
        ├── components/           (AppLayout, batch/, items/, boxes/)
        ├── constants/, utils/
        └── main.tsx, App.tsx, styles.css
```

Объём: **54** основных Java-класса (3 242 строки) + **5** тест-класса (1 257 строк), **29**
TS/TSX-файлов (2 949 строк) и 3 словаря локализации. Самый большой файл —
`service/ExcelExportService.java`, **306 строк**: лимит 300–400 строк из `AGENTS.md` не превышен
ни в одном файле (самый большой TSX — `components/boxes/BoxFormModal.tsx`, 285 строк).

### 1.2 Backend: созданные модули

| Слой | Классы | Назначение |
| --- | --- | --- |
| Сущности | `User`, `Role`, `BatchStatus`, `BillingType`, `PurchaseBatch`, `BatchItem`, `CargoBox` | 4 таблицы: `users`, `purchase_batches`, `batch_items`, `cargo_boxes`. Все деньги/весы — `DECIMAL` с явным `precision/scale`. `CargoBox` умеет считать объём из габаритов и плотность, `BillingType` — способ тарификации (`BY_WEIGHT`/`BY_VOLUME`) |
| Репозитории | `UserRepository`, `PurchaseBatchRepository`, `BatchItemRepository`, `CargoBoxRepository`, `BatchItemTotals`, `BatchBoxTotals` | JDBC-запросы только с привязкой к владельцу; сводка партии — двумя агрегирующими запросами (closed projection) |
| DTO (records) | `RegisterRequest`, `LoginRequest`, `RefreshRequest`, `AuthResponse`, `UserDto`, `TokenPair`, `BatchRequest`, `BatchResponse`, `CostSummaryDto`, `BatchItemRequest`, `BatchItemResponse`, `CargoBoxRequest`, `CargoBoxResponse`, `ErrorResponse`, `ExcelFile` | Сущности наружу не отдаются ни в одном эндпоинте |
| Security | `JwtService` (JJWT 0.12.6, HS256), `JwtAuthenticationFilter`, `AuthUser`, `AppUserDetailsService`, `RestSecurityErrorHandler`, `SecurityConfig` | Stateless JWT: access (15 мин) + refresh (7 дней), роли `ADMIN`/`USER`, `SecurityFilterChain` c лямбда-конфигурацией |
| Исключения | `NotFoundException`, `BusinessRuleException`, `InvalidCredentialsException`, `InvalidTokenException`, `GlobalExceptionHandler` | Единый JSON-ответ ошибки + `fieldErrors` для подсветки полей в форме |
| Сервисы | `AuthService`, `PurchaseBatchService`, `BatchItemService`, `CargoBoxService`, `CostCalculationService`, `CostCalculator`, `ExcelExportService`, `ExcelLabels`, `BatchAccessGuard` | Бизнес-логика, пересчёт себестоимости (вес/объём), экспорт `.xlsx` + словарь подписей `ExcelLabels` (ru/en/zh) |
| Контроллеры | `AuthController`, `PurchaseBatchController`, `BatchItemController`, `CargoBoxController` | `/api/auth/*`, `/api/batches/*`, `/api/items/*`, `/api/boxes/*`; экспорт — `/{id}/export` и `/{id}/export/excel?lang=` |
| Конфиг | `AdminBootstrapInitializer` | Если таблица `users` пуста — создаёт администратора (`app.admin.*` в `application.properties`) |

### 1.3 Схема данных (коротко)

* `users` — `username`, `email` (уникальные), `password` (BCrypt), `role` (`ADMIN`/`USER`).
* `purchase_batches` — привязка к `user_id`, `name`, `status`, `localCurrency`,
  `rate_cny_to_local`, `rate_usd_to_local`, `commission_percent`. Курсы хранятся **на партии**,
  а не глобально: разные партии одного пользователя могли покупаться по разным курсам.
* `batch_items` — `unit_price_cny`, `quantity`, `china_shipping_cny`, `weight_kg_per_unit`,
  **`unit_volume_cbm`** (объём 1 шт., `DECIMAL(18,6)`, новая колонка Части 1),
  `china_tracking_no`, `box_id` (nullable — «товар ещё не упакован»), **и 6 расчётных полей**:
  `goods_cost_local`, `china_shipping_cost_local`, `buyer_commission_cost_local`,
  `cargo_cost_per_unit_local`, `cost_per_unit_local`, `total_cost_local`.
* `cargo_boxes` — `box_number` (уникален в пределах партии), `gross_weight_kg`,
  `tariff_per_kg_usd` (тариф $/кг **или** $/м³ — имя колонки оставлено старым, чтобы не ломать
  существующую БД), `billing_type` (`varchar(20) NOT NULL DEFAULT 'BY_WEIGHT'`, новая колонка),
  `packing_usd`, `insurance_usd`, габариты `length_cm/width_cm/height_cm`,
  **`volume_cbm`** (`DECIMAL(18,4)`, считается из габаритов), расчётные
  `cargo_cost_usd`, `cargo_cost_local`, `net_weight_kg`.
  Плотность (`кг/м³`) и признак «объёмного» груза в БД **не хранятся** — это `@Transient`
  вычисляемые свойства `getDensityKgPerCbm()` / `isBulkyCargo()`, чтобы значение не могло «устареть».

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
| `GET /api/batches/{id}/export` (`?lang=ru\|en\|zh`) и `GET /api/batches/{id}/export/excel` | Скачивание `.xlsx` (3 листа, подписи на выбранном языке) | владелец |
| `GET/POST /api/batches/{id}/items` | Список / добавление позиции | владелец |
| `PUT/DELETE /api/items/{itemId}` | Правка / удаление позиции | владелец |
| `GET/POST /api/batches/{id}/boxes` | Список / добавление карго-коробки | владелец |
| `PUT/DELETE /api/boxes/{boxId}` | Правка / удаление коробки | владелец |

Любая запись (`POST/PUT/DELETE`) автоматически вызывает `CostCalculationService.recalculateBatch(...)`
— поэтому в БД всегда актуальные себестоимости, а фронтенд просто перезапрашивает список.

**Совместимость полей Части 1** (ничего не ломаем): запрос коробки принимает и `tariffUsd`, и старое
`tariffPerKgUsd` (если пришли оба — выигрывает `tariffUsd`), в ответе коробки отдаются оба имени,
плюс `billingType`, `volumeCbm`, `densityKgPerCbm`, `bulkyCargo`. `billingType = null` трактуется как
`BY_WEIGHT`, поэтому старые клиенты и старые строки БД работают как раньше.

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
* `utils/format.ts` (Intl-форматирование денег/веса/объёма/плотности/процентов и дат под текущий
  язык), `utils/formErrors.ts` (ошибки валидации 422 → подсветка полей Ant Design),
  `constants/batch.ts` (статусы, цвета, список `READ_ONLY` для `CLOSED`/`CANCELLED`,
  `BULKY_DENSITY_THRESHOLD = 100 кг/м³`).

#### Локализация (Часть 1)

* `i18n/index.ts` — инициализация `i18next` + `react-i18next`: три словаря (`ru`, `en`, `zh`),
  определение языка (`localStorage` → язык браузера → `ru`), функция `intlLocale()` для `Intl.*`,
  экспорт `setUiLanguage()`.
* `i18n/locales/ru.json`, `en.json`, `zh.json` — **по 250 ключей** (306 строк) во всех трёх словарях
  (меню, авторизация, статусы, формы, таблицы, уведомления, единицы измерения, подсказки формул,
  ключи `batch.status.*` и `boxes.billing.*`).
* `components/LanguageSwitcher.tsx` — переключатель `中文 / RU / EN` в шапке (`AppLayout`) и на
  страницах входа/регистрации; выбор сохраняется в `localStorage` (`cargo_ui_lang`).
* `main.tsx` — локаль Ant Design (`ruRU` / `enUS` / `zhCN`) подставляется по `i18n.language`, поэтому
  подсказки и пагинация самих компонентов Ant Design тоже переведены.
* Все тексты кнопок, колонок, валидаций и `message.error(...)` идут из `t(...)` — ни одной
  «зашитой» строки в JSX (проверено скриптом: 233 используемых ключа есть во всех трёх словарях,
  наборы ключей словарей идентичны).
* `components/boxes/BoxFormModal.tsx` — тип тарификации, габариты (Д×Ш×В), ручной объём,
  живой предпросмотр «объём → плотность → стоимость коробки» и бейдж объёмного груза.
* `components/boxes/BoxesTable.tsx` — колонки «Тип тарифа», «Габариты», «Объём, м³»,
  «Плотность, кг/м³» (цветной бейдж при плотности < 100), тариф показывается как `$/кг` или `$/м³`.
* `components/items/ItemFormModal.tsx` / `ItemsTable.tsx` — поле «Объём 1 шт., м³» и колонки
  «Объём/шт» и «Объём позиции»; карточки сводки показывают чистый объём и объём коробок.
* `api/batch.api.ts` — в запрос экспорта добавлен `params: { lang }`, а имя файла разбирается и из
  `filename*=UTF-8''...` (RFC 5987), чтобы русские и китайские названия партии не превращались в `?????`.

### 1.6 Результаты проверок

| Проверка | Результат |
| --- | --- |
| `mvn -o test` (backend) | `BUILD SUCCESS`, **Tests run: 41, Failures: 0, Errors: 0** (`CostCalculatorTest` — 13, `CostCalculationServiceTest` — 9, `ExcelExportServiceTest` — 6, `AuthControllerTest` — 7, `CargoFlowVolumeBillingIntegrationTest` — 6) |
| `npm run build` (frontend) | успешно: `tsc --noEmit` без ошибок + `vite build` (3 160 модулей, `dist/` собран) |
| Проверка словарей | скрипт на Node: 233 используемых ключа `t('...')` присутствуют во всех трёх локалях, расхождений в наборах ключей нет |
| Схема MySQL | служба `MySQL80` работает (`localhost:3306`, БД `cargo_tracker_db` не тронута); на копии таблицы проверено, что MySQL 8.0.46 принимает новый аддитивный DDL и ставит старым строкам `billing_type='BY_WEIGHT'`, `volume_cbm=0.0000`, `unit_volume_cbm=0.000000` |

Тесты покрывают именно то, что требовалось: чистый расчёт `CostCalculator` (в том числе `BY_VOLUME`,
распределение по объёму, запасные варианты «по весу» и «по количеству», защита от деления на ноль),
оркестрацию `CostCalculationService` (Mockito: доли коробки, пересчёт объёма из габаритов, ручный
объём), подписи Excel на трёх языках, `AuthController` (регистрация/логин/refresh/валидация) и
**сквозной сценарий** `партия → коробка с габаритами → товары → пересчёт → экспорт` на H2
(in-memory, `MODE=MySQL`), чтобы не писать в рабочую базу.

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

### 2.3 Формула себестоимости: объём, плотность и распределение карго (по объёму / весу / количеству)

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

Стоимость карго-коробки (тариф универсальный: `tariffUsd` = `tariffPerKgUsd`, колонка в БД
не переименована, чтобы не ломать существующую схему):

```
база тарифа  = grossWeightKg, если billingType = BY_WEIGHT
             = volumeCbm,     если billingType = BY_VOLUME
freightUsd   = база тарифа · tariffUsd
boxCostUsd   = freightUsd + packingUsd + insuranceUsd
boxCostLocal = boxCostUsd · rateUsdToLocal
```

Объём и плотность (`CargoBox.applyVolumeFromDimensions()` + `@Transient`-свойства):

```
volumeCbm = lengthCm · widthCm · heightCm / 1 000 000   (см³ → м³, масштаб 4 знака)
density   = grossWeightKg / volumeCbm                    (кг/м³; 0 если объёма нет — деления на ноль нет)
bulky     = density > 0 и density < 100 кг/м³            (груз «объёмный», выгоднее тариф за м³)
```

Если заданы все три габарита — объём считается из геометрии и перезаписывает ручную цифру;
если габаритов нет, работает введённый вручную `volumeCbm`; если нет ни того, ни другого — объём 0.

Ключевой момент — **распределение стоимости коробки по позициям**
(`CostCalculator.splitBoxCostLocal`), приоритет базы распределения:

```
1) BY_VOLUME и суммарный чистый объём позиций > 0 → доля = boxCostLocal · netVolume / Σ netVolume
2) иначе, если суммарный чистый вес > 0            → доля = boxCostLocal · netWeight / Σ netWeight
3) иначе (веса и объёмы не заполнены)              → доля = boxCostLocal · quantity / Σ quantity
```

то есть при тарифе за объём «везёт» тот товар, что занимает больше метров, а при тарифе за вес —
более тяжёлый. Если ни вес, ни объём не заданы, стоимость делится **пропорционально количеству**,
чтобы деньги доставки никуда не пропали и никогда не было деления на ноль. Товары без коробки
(`box_id = null`) остаются без карго-составляющей — так корректно считается промежуточное состояние
«товар выкуплен, но ещё не упакован».

**Числовой пример** (из unit-теста): коробка 25 кг, тариф 3.4 $/кг, упаковка 10 $ →
`25 · 3.4 + 10 = 95 $`; при курсе 100 ₽/$ это 9 500 ₽. В коробке два товара с нетто-весом
2.5 кг и 15 кг (всего 17.5 кг): лёгкий получает `9500 · 2.5/17.5 = 1 357.14 ₽`, тяжёлый —
`9500 · 15/17.5 = 8 142.86 ₽`. В тесте проверяется ровно это, включая пересчёт при изменении веса.

**Числовой пример (по объёму)** — из сквозного теста `CargoFlowVolumeBillingIntegrationTest`:
коробка 50×40×30 см = **0.06 м³**, тариф 45 $/м³, упаковка 10 $ и страховка 5 $ →
`0.06 · 45 + 10 + 5 = 17.70 $`; при курсе 87 это **1539.90** в локальной валюте. Внутри два товара:
2 шт. по 0.02 м³ (0.04 м³) и 1 шт. по 0.01 м³, база распределения 0.05 м³, поэтому первый получает
`1539.90 · 0.04/0.05 = 1231.92` (по 615.96 за штуку), второй — `307.98`. Плотность коробки
`12 / 0.06 = 200 кг/м³` — груз тяжёлый, а не объёмный (порог 100 кг/м³).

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
* `downloadBatchExcel(...)` в `batch.api.ts` — отдельный путь: ответ `responseType: 'blob'`, плюс
  параметр `?lang=` (текущий язык интерфейса), имя файла берётся из `Content-Disposition` —
  сначала из `filename*=UTF-8''...` (RFC 5987, чтобы русские и китайские названия не превращались
  в `?????.xlsx`), затем создаётся временная `<a download>`.

### 2.8 Экспорт в Excel (Apache POI)

`ExcelExportService` (SXSSF — потоковый режим, работает на больших партиях) создаёт `.xlsx` из трёх
листов: «Партия» (курсы, комиссия, веса, **объём коробок**, 4 слагаемые себестоимости, итог),
«Товары» (все позиции с раскладкой по слагаемым, объёмом на единицу и ценой за штуку) и «Коробки»
(веса, тип тарифа, габариты, объём, плотность, итог в $ и в локальной валюте).
Подписи листов и колонок берутся из `service/export/ExcelLabels` — **ru / en / zh** (словарь
неизменяемый, поиск по ключу O(1)), язык выбирается по параметру `?lang=` контроллера
`PurchaseBatchController#exportBatch`; неизвестное значение → русский. Имена листов тоже локализованы
(«Партия/Товары/Коробки», `批次/商品/货箱`, `Batch/Items/Boxes`) — с учётом ограничений Excel
(не больше 31 символа, запрет на `: / \ ? * [ ]`).
Стили (денежный формат, выделение итогов) применяются к ячейкам, а не к колонкам, поэтому файл
пригоден для дальнейшего пересчёта в Excel. Тест `ExcelExportServiceTest` читает готовый workbook
обратно и проверяет подписи именно на уровне ячеек для всех трёх языков.

### 2.9 Статусы партии

`DRAFT → PURCHASING → IN_TRANSIT → RECEIVED → CLOSED`, плюс `CANCELLED`.
`CLOSED`/`CANCELLED` — только чтение (и на бэкенде, и на фронте), `RECEIVED` редактировать можно:
пересчёт после фактического взвешивания — нормальная ситуация.

### 2.10 Локализация интерфейса (i18next) и как язык доходит до Excel

**Frontend.** `frontend/src/i18n/index.ts` подключает `i18next` + `react-i18next`:

```
порядок выбора языка: localStorage('cargo_ui_lang') → язык браузера (zh/en/ru) → 'ru'
```

* Словари — три JSON-файла (`locales/ru.json`, `en.json`, `zh.json`), все три содержат один и тот же
  набор из 250 ключей; `fallbackLng: 'ru'`, поэтому пропущенный ключ не покажет сырой `a.b.c`.
* В компонентах — `const { t } = useTranslation()` и `t('items.columns.unitVolume')`. Подстановка
  значений — интерполяцией: `t('items.summary', { weight, volume, cargo })`.
* Тексты, которые зависят от состояния, получают ключ из состояния, а не склеиваются строками:
  `statusLabelKey(status)` → `t('batch.status.RECEIVED')`, `billingLabelKey(type)` →
  `t('boxes.billing.BY_VOLUME')`. Так словарь остаётся плоским и проверяемым скриптом.
* Локаль Ant Design (`ruRU` / `enUS` / `zhCN`) выбирается в `main.tsx` по `i18n.language`, поэтому
  подписи пагинации и подсказки самих компонентов Ant Design тоже переведены.
* Числа форматируются через `Intl.NumberFormat(intlLocale(lang), ...)`: русские тысячи — пробелом
  (`1 539,90`), английские — запятой (`1,539.90`), китайские — по группам (`1,539.90`). Для денег
  указывается код валюты (CNY/USD) или просто число + единица из словаря, чтобы «¥» и «元» не
  дублировались.
* Язык хранится в `localStorage`, поэтому выбор переживает перезагрузку страницы; `AppLayout`, а
  также `LoginPage`/`RegisterPage` рендерят `LanguageSwitcher` (`中文 | RU | EN`).
* Смена языка не требует перезапросов данных: подписи берутся из словаря, а таблицы перерисовываются
  реактивно (`useTranslation` подписан на событие `languageChanged`).

**Как язык попадает в Excel.** В `ExportButton` и `batch.api.ts` имя файла и запрос формируются с
текущим языком: `GET /api/batches/{id}/export?lang=zh`. Бэкенд (`PurchaseBatchController`) принимает
`lang` и передаёт его в `ExcelExportService.exportBatch(...)`, который берёт подписи из
`ExcelLabels.of(lang)`; неизвестное значение → русский. Имя файла кодируется по RFC 5987 (`filename*=UTF-8''Партия_中文_7.xlsx`),
а фронт его так же разбирает — иначе кириллица/иероглифы теряются на уровне заголовка.

**Почему статусы/тарифы не переводятся на бэкенде в JSON.** API отдаёт enum-значения (`IN_TRANSIT`,
`BY_VOLUME`) — это стабильный контракт; перевод — дело клиента. Для Excel это исключение: файл
потребляет человек, поэтому там подписи уже переведены на языке запроса.

---

## 3. Инструкция по запуску

### 3.0 Окружение (что уже стоит на этой машине)

| Компонент | Где |
| --- | --- |
| JDK 17 | `D:\inteljidea\17jdk` (в `PATH` нет `java`, нужен `JAVA_HOME`) |
| Maven 3.9.3 | `C:\Users\User\.m2\wrapper\dists\apache-maven-3.9.3-bin\326f10f4\apache-maven-3.9.3\bin\mvn.cmd` |
| Node/npm | `D:\nodejs` (Node 26, npm 11) |
| MySQL 8 | служба `MySQL80` **запущена**, `localhost:3306`, база `cargo_tracker_db` (`root`), таблица `users` уже содержит админа |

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

**Миграция под Частью 1 (если база уже создана ранее).** Изменения только аддитивные — старые колонки
и данные не трогаются, Hibernate сам добавит: `cargo_boxes.billing_type` (`DEFAULT 'BY_WEIGHT'`),
`cargo_boxes.volume_cbm`, `cargo_boxes.length_cm/width_cm/height_cm`, `batch_items.unit_volume_cbm`.
Старые коробки попадут в режим `BY_WEIGHT` с нулевым объёмом — расчёт не изменится. Это проверено на
копии таблицы прямо в MySQL 8.0.46 (старым строкам проставились `BY_WEIGHT` и нули), тестовые таблицы
после проверки удалены.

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

> Если Maven работает без интернета (как на этой машине), `mvn -o spring-boot:run` может упасть с
> «Plugin `spring-boot-maven-plugin:3.3.5` or one of its dependencies could not be resolved» — плагин
> запуска не скачан в локальный репозиторий, хотя сами зависимости проекта на месте. Варианты: запустить
> приложение из IntelliJ IDEA (класс `CargoTrackerApplication`), либо один раз выполнить
> `mvn spring-boot:run` с доступом в интернет, дальше снова работать офлайн. Сборка и тесты офлайн
> работают: `mvn -o test` — 41 тест, `BUILD SUCCESS`.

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

1. «Регистрация» → создать пользователя (или войти `admin/admin123`). В правом верхнем углу —
   переключатель `中文 | RU | EN`: проверьте, что меню, колонки и подсказки меняются сразу, а после
   перезагрузки страницы выбранный язык остаётся.
2. «Новая партия»: название, валюта `RUB`, курсы `CNY → 12.5`, `USD → 90`, комиссия `5 %`.
3. Вкладка «Товары» → «Добавить товар»: 100 шт чехлов, цена `8.5 ¥`, доставка по Китаю `120 ¥`,
   вес `0.18 кг`, объём `0.0012 м³`. В форме сразу видна прикидка себестоимости за штуку **без** карго.
4. Вкладка «Коробки карго» → «Добавить коробку»: `BOX-001`, брутто `24 кг`, тип тарификации
   **«По объёму» (`BY_VOLUME`)**, тариф `45 $/м³`, упаковка `8 $`, страховка `5 $`, габариты
   `60 × 50 × 40 см`. В предпросмотре появятся объём `0.12 м³`, плотность и итог коробки;
   при плотности ниже 100 кг/м³ — бейдж «объёмный груз».
5. Вернуться в «Товары» и в поле «Коробка карго» выбрать `BOX-001` → сохранить. Колонки
   «Карго / шт» и «Себестоимость / шт» пересчитаются **по объёму позиций**; сводка сверху покажет
   чистый объём и объём коробок.
6. Переключить у коробки тип тарификации на «По весу» (`BY_WEIGHT`) — та же сумма карго начнёт
   распределяться по весу, а тариф в таблице покажется как `$/кг`.
7. Менять курсы партии (кнопка «Настройки партии») — себестоимость **всех** позиций пересчитается
   автоматически; то же происходит при изменении веса/габаритов/объёма.
8. «Скачать Excel» → `.xlsx` с тремя листами, подписи на том языке, который выбран в интерфейсе.

### 3.5 Шаг 5 — тесты и сборка

```bat
cd D:\cargo-tracker\backend  && mvn -o test
rem 41 тест: CostCalculator 13 + CostCalculationService 9 + ExcelExport 6 + Auth 7 + сквозной 6
cd D:\cargo-tracker\frontend && npm run build
rem tsc --noEmit + vite build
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
   Чистые `BigDecimal`-формулы без Spring и БД: `boxFreightUsd`/`boxCargoCostUsd` (тариф по весу
   **или** по объёму), `netVolume`/`netWeight`, `splitBoxCostLocal` (распределение доставки:
   объём → вес → количество, есть и legacy-версия с двумя аргументами), `costItem`, `divide` и `zeroIfNull`.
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

4. **`backend/src/main/java/com/cargotracker/entity/CargoBox.java`** — как доменная сущность берёт на
   себя вычисления: `applyVolumeFromDimensions()` (габариты → объём), `@Transient`
   `getDensityKgPerCbm()` / `isBulkyCargo()` (плотность не хранится и не может устареть),
   `billingTypeOrDefault()` и алиас `getTariffUsd()` для обратной совместимости со старой колонкой.

5. **`frontend/src/i18n/index.ts` + `frontend/src/components/boxes/BoxFormModal.tsx`** — настройка
   `i18next` (язык из `localStorage`, `Intl`-локали) и форма, которая живым предпросмотром повторяет
   формулы бэкенда: габариты → объём → плотность → стоимость коробки. Сравните эти формулы с
   `CostCalculator` — так видно, где дублируется бизнес-логика, и стоит ли перенести её на сервер
   целиком (сейчас предпросмотр только подсказка, настоящие цифры считает backend).

Полезно посмотреть рядом: `config/SecurityConfig.java` (как выглядит актуальный Spring Security 6),
`service/support/BatchAccessGuard.java` (изоляция данных и блокировка закрытых партий),
`repository/BatchItemRepository.java` (closed projection вместо выборки всех товаров),
`service/export/ExcelLabels.java` (неизменяемый словарь подписей ru/en/zh — как легко добавить
четвёртый язык выгрузки).

---

## 5. Что осталось за рамками MVP (осознанные ограничения)

* **Прямого запуска backend с реальной MySQL не было**: Maven на этой машине работает офлайн и не может
  скачать `spring-boot-maven-plugin` (`mvn -o spring-boot:run` падает на разрешении плагина). Поэтому
  проверка разбита на части: (1) 41 автотест, включая сквозной сценарий `партия → коробка с габаритами →
  товары → пересчёт → экспорт` на H2 в режиме MySQL; (2) прямая проверка схемы в рабочем MySQL 8.0.46 на
  копии таблицы (новый DDL принимается, старые колонки и данные не меняются, тестовые таблицы удалены).
  То есть контракт «Hibernate добавит новые колонки сам» подтверждён, но прогнать UI в браузере против
  `cargo_tracker_db` нужно будет после запуска backend (см. пункт про офлайн-Maven в 3.2).
* Объём товара (`unit_volume_cbm`) и габариты коробки вводятся вручную: нет справочника упаковки SKU,
  нет расчёта **объёмного веса** по коэффициенту перевозчика (например 1/5000 для курьерки) и нет
  автоматического подсказа, каким тарифом (`BY_WEIGHT` или `BY_VOLUME`) перевозчик посчитает дешевле —
  сейчас это сравнивает сам пользователь (порог 100 кг/м³ показан как бейдж «объёмный груз»).
* `GET /api/batches` делает по 2 count-запроса на партию (умеренный N+1). Для сотен партий стоит
  вынести сводку в один запрос с `group by` или в материализованную вьюху.
* Курсы валют хранятся как факт партии, но нет истории курсов и авто-обновления с внешнего API;
  нет учёта фактического (взвешенного) веса после доставки, частичных поставок, растаможки и
  наценки — это следующий слой.
* Миграции: вместо `ddl-auto=update` в проде лучше Flyway/Liquibase.
* Локализация: три полных словаря грузятся в бандл сразу (все 250 ключей × 3 языка). При росте
  объёма текстов стоит разбить словари по разделам и подключить ленивую загрузку
  (`i18next-http-backend` + `NS`), чтобы в начальный бандл попадал только активный язык.
* Сборка frontend предупреждает о чанке >500 kB (`index-*.js`, ~254 kB gzip — это в основном Ant
  Design). Лечится динамическими импортами страниц и `build.rollupOptions.output.manualChunks`;
  для MVP оставлено как есть (внутри одного файла лимит строк не нарушен).
* Refresh-токены stateless (не отзываются). Для отзыва нужна таблица «чёрного списка»
  refresh-токенов или хранение refresh-токена в БД.
* `jwt.secret` и `app.admin.password` в `application.properties` — только для локальной разработки.
