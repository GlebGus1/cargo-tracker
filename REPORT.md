# REPORT.md — «Cargo Tracker»: MVP + Часть 1 (объём, плотность, тарифы, локализация) + Часть 2 (фото, приёмка, публичный трекинг, аналитика, тариф, Docker) + Часть 3 (ADMIN по email, FREE по умолчанию, лимиты и админ-панель) + Часть 4 (исправление падения страницы партии из-за хуков)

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

**Что добавлено в Части 2** (вся детальная теория, запуск и разбор кода — в главе 6):

* **фотофиксация позиций**: загрузка `POST /api/items/{itemId}/photos`, сжатие до 800 px по ширине и
  перемодирование в JPEG, хранение файлов на диске в `./uploads/batches/{batchId}/`, публичная отдача
  `GET /api/files/**` (Spring ResourceHandler, кэш 1 час);
* **приёмка по местам**: `packagesExpected` / `packagesReceived` — счётчик вида `2/5` с подсветкой
  недовоза и излишков в форме, таблице, карточках партии, сводке аналитики и в Excel;
* **публичная страница заказа**: `GET /api/public/track/{token}` + маршрут `/track/:token`. Клиент видит
  состав, места, вес/объём, фотофиксацию и остаток к оплате, но не видит закупочные цены, курсы,
  комиссию байера и данные аккаунта;
* **аналитика по всем партиям**: `GET /api/analytics/summary` + страница `/analytics` (SQL-агрегаты,
  распределение по статусам, средние ставки, предупреждение о разных валютах);
* **взаиморасчёты с клиентом**: `clientCode`, `prepaymentLocal` и остаток `balanceDue` в API,
  карточках партии, списке партий и в Excel;
* **тариф аккаунта**: `UserPlan` (`FREE` / `PRO_TRIAL` / `PRO`) + `trialEndsAt` (30 дней), бейдж
  «Пробный PRO · N дн.» в шапке и поля `plan` / `trialDaysLeft` в `UserDto`;
  _(модель тарифа полностью пересмотрена в Части 3 — главы 1–6 описывают состояние на тот момент)_
* **Excel с фотографиями**: колонка «Фото / 照片» и встроенные миниатюры (Apache POI `XSSFDrawing`,
  `XSSFClientAnchor`), пересчитанные ширина колонки и высота строки;
* **Docker-деплой**: `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`,
  `docker-compose.yml` (MySQL + backend + frontend), `.env.example`, тома на базу и на загрузки;
* новые тесты: **41 → 55** (`PhotoAndTrackingIntegrationTest` 7, `AnalyticsBillingIntegrationTest` 5,
  расширенный `ExcelExportServiceTest` 8 — было 6).

**Что добавлено в Части 3** (вся детальная теория, запуск и разбор кода — в главе 7):

* **роль `ADMIN` только по совпадению email** со свойством `app.admin.email`: ни bootstrap-аккаунта
  с паролем из конфига, ни «первому зарегистрированному»; роль пересчитывается при старте,
  регистрации, входе и обновлении токена;
* **тариф FREE по умолчанию**: новый пользователь — `USER` + `FREE` + без срока, автоматический
  30-дневный `PRO_TRIAL` убран; `PRO`/`PRO_TRIAL` выдаёт только администратор;
* **администратор бессрочно на `PRO`** (`subscriptionEndsAt = null`), его тариф и блокировка защищены
  от изменений через админ-API;
* **лимит FREE `app.plan.free-batch-limit` (2)**: третья партия и любая выгрузка Excel (в том числе
  с фото) дают `403` с машинным кодом `PRO_REQUIRED`;
* **машинные коды ошибок** `PRO_REQUIRED`, `ACCOUNT_BLOCKED`, `ACCESS_DENIED`, `AUTH_REQUIRED` —
  фронт различает поведение по коду, а не по переведённому тексту;
* **блокировка учётки**: колонка `users.blocked`, вход и refresh отклоняются (`ACCOUNT_BLOCKED`),
  активная сессия на фронте гаснет интерцептором Axios;
* **админ-панель**: `GET /api/plan/info`, `GET /api/admin/users`, `PUT /api/admin/users/{id}/plan`,
  `PUT /api/admin/users/{id}/blocked` + страницы `/admin`, `/admin/users` с кнопками `+30 дней PRO`,
  `+90 дней PRO`, `Выдать PRO на 7 дней (Тест)`, `Сбросить на FREE`, `Блок / Разблок`;
* **бейдж тарифа в шапке**: `ADMIN · PRO` без дней, `PRO (до ДД.ММ.ГГГГ)` при активной подписке,
  кликабельный `FREE` с модалкой «что даёт PRO и у кого его просить»;
* **исправление единиц в сводке партий** («мест.» → валюта партии) и компактная таблица списка партий;
* новые тесты: **55 → 78** (`PlanAccessPolicyTest` 7, `AdminUserServiceTest` 7,
  `PlanAndAdminAccessIntegrationTest` 8, обновлённые `ExcelExportServiceTest` 9 и три интеграционных теста).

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
| `mvn -o test` (backend) | `BUILD SUCCESS`, **Tests run: 55, Failures: 0, Errors: 0** — `CostCalculatorTest` 13, `CostCalculationServiceTest` 9, `ExcelExportServiceTest` 8, `AuthControllerTest` 7, `CargoFlowVolumeBillingIntegrationTest` 6, `PhotoAndTrackingIntegrationTest` 7, `AnalyticsBillingIntegrationTest` 5 |
| `npm run build` (frontend) | успешно: `tsc --noEmit` без ошибок + `vite build` (3 172 модуля, `dist/` собран в 17 чанков) |
| Проверка словарей | скрипт на Node: **327** используемых ключей `t('...')` присутствуют во всех трёх локалях (по **353** ключа в каждом), наборы ключей словарей идентичны |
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
rem 55 тестов: CostCalculator 13 + CostCalculationService 9 + ExcelExport 8 + Auth 7 + сквозной по объёму 6 + фото/трекинг 7 + аналитика/тариф 5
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

---

# 6. Часть 2: фотофиксация, приёмка по местам, публичный трекинг, аналитика, тариф и Docker

## 6.1 Что сделано

### 6.1.1 Что изменилось в монорепозитории

```
cargo-tracker/
├── .env.example                  ← НОВОЕ: переменные для docker-compose
├── docker-compose.yml            ← НОВОЕ: MySQL + backend + frontend одной командой
├── .gitignore                    ← + uploads/, backend/uploads/, .env
├── backend/
│   ├── Dockerfile                ← НОВОЕ: 2-stage (Maven → JRE 17), том /app/uploads
│   ├── .dockerignore             ← НОВОЕ
│   └── src/main/java/com/cargotracker/
│       ├── config/WebConfig.java                     ← НОВОЕ: раздача /api/files/** с диска
│       ├── config/SecurityConfig.java                ← + /api/public/**, /api/files/**
│       ├── entity/UserPlan.java                      ← НОВОЕ: FREE / PRO_TRIAL / PRO
│       ├── entity/User.java                          ← + plan, trialEndsAt
│       ├── entity/PurchaseBatch.java                 ← + clientCode, publicTrackingToken, prepaymentLocal
│       ├── entity/BatchItem.java                     ← + packagesExpected/Received, photoUrls
│       ├── dto/analytics/AnalyticsSummaryDto.java    ← НОВОЕ
│       ├── dto/publicapi/{PublicBatchDto, PublicItemDto, PublicBoxDto,
│       │                    PublicTotalsDto, PublicPaymentDto}      ← НОВОЕ
│       ├── dto/batch/{BatchRequest, BatchResponse}   ← + клиент, предоплата, остаток, токен
│       ├── dto/item/{BatchItemRequest, BatchItemResponse}           ← + места и фото
│       ├── dto/auth/UserDto.java                     ← + plan / trialEndsAt / trialDaysLeft
│       ├── repository/projection/{StatusCount, UserBatchTotals,
│       │                          UserItemTotals, UserBoxTotals}    ← НОВОЕ (closed projections)
│       ├── service/storage/{StorageProperties, ImagePreprocessor,
│       │                    ProcessedImage, FileStorageService, StoredPhoto}  ← НОВОЕ
│       ├── service/photo/ItemPhotoService.java        ← НОВОЕ
│       ├── service/publicapi/PublicTrackingService.java ← НОВОЕ
│       ├── service/analytics/AnalyticsService.java    ← НОВОЕ
│       ├── service/export/{ExcelStyles, ExcelPhotoWriter} ← НОВОЕ (помощники POI)
│       ├── service/ExcelExportService.java            ← переписан: колонка фото + миниатюры + платёж
│       ├── web/{AnalyticsController, PublicTrackingController}       ← НОВОЕ
│       └── web/BatchItemController.java               ← + POST/DELETE …/photos
└── frontend/src/
    ├── api/{analytics.api.ts, tracking.api.ts}        ← НОВОЕ
    ├── api/{types.ts, item.api.ts}                    ← новые DTO-типы, загрузка/удаление фото
    ├── constants/upload.ts                            ← НОВОЕ: лимиты фото
    ├── components/PlanBadge.tsx                       ← НОВОЕ
    ├── components/common/PhotoThumbs.tsx              ← НОВОЕ
    ├── components/items/{ItemPhotoCell, PackagesCell}.tsx            ← НОВОЕ
    ├── components/batch/TrackingLinkButton.tsx        ← НОВОЕ
    ├── components/tracking/{TrackItemsTable, TrackBoxesTable}.tsx    ← НОВОЕ
    ├── components/{items/ItemsTable, items/ItemFormModal, batch/BatchFormModal,
    │              batch/SummaryCards}                 ← места, платёж, код клиента
    ├── pages/{AnalyticsPage, TrackPage}.tsx           ← НОВОЕ
    ├── components/AppLayout.tsx, App.tsx              ← меню «Аналитика», бейдж тарифа, роуты
    └── styles.css                                     ← миниатюры, бейдж, страница трекинга
```

Объём на текущий момент: **78** основных Java-класса (5 097 строк) и **7** тест-класса
(2 093 строки), **41** TS/TSX-файл (4 237 строк) и 3 словаря по **353** ключа. Самый большой
основной файл — `ExcelExportService.java`, **311 строк**; самый большой TSX —
`components/items/ItemFormModal.tsx`, **302 строки**; самый большой тест —
`CargoFlowVolumeBillingIntegrationTest`, **379 строк**. Лимит 300–400 строк из `AGENTS.md`
не превышен ни в одном файле.

### 6.1.2 Новые эндпоинты

| Метод / путь | Что делает | Доступ |
| --- | --- | --- |
| `POST /api/items/{itemId}/photos` | `multipart/form-data`, поле `files` (можно несколько), максимум 12 фото на позицию; сжимает и сохраняет файл, отдаёт массив `{url, width, height}` | владелец позиции |
| `DELETE /api/items/{itemId}/photos?url=…` | удалить одно фото (файл снимается с диска); без `url` — все фото позиции | владелец позиции |
| `GET /api/files/**` | раздача сохранённых фото (кэш 3600 с) | **публично** — миниатюры видны и на странице клиента |
| `GET /api/public/track/{token}` | карточка заказа для клиента по токену партии | **публично** |
| `GET /api/analytics/summary` | сводка по всем партиям текущего пользователя | авторизованные |

### 6.1.3 Что добавилось в схеме БД (только аддитивно, старое не трогается)

| Таблица | Новое | Как появилось |
| --- | --- | --- |
| `users` | `plan varchar(20) NOT NULL DEFAULT 'PRO_TRIAL'`, `trial_ends_at datetime` | в `columnDefinition` прописан `default`, поэтому у существующих строк сразу `PRO_TRIAL`, пустых значений нет |
| `purchase_batches` | `client_code varchar(60)`, `public_tracking_token varchar(64)` + уникальный индекс `uk_batch_public_token`, `prepayment_local decimal(18,2) NOT NULL` | токен ставит `@PrePersist`, а для старых записей — `ensureTrackingToken()` при выдаче партии |
| `batch_items` | `packages_expected int NOT NULL`, `packages_received int NOT NULL` | в коде дефолт `1`, но старым строкам MySQL проставит неявный `0` — после миграции места у старых позиций стоит заполнить руками |
| `batch_item_photos` (НОВАЯ) | `item_id` (FK `fk_item_photos_item`), `photo_index`, `url varchar(300)` | `@ElementCollection` + `@OrderColumn`: порядок фотофиксации фиксирован, в БД лежит только путь, а не бинарник |

### 6.1.4 Frontend: новые экраны и компоненты

* `pages/AnalyticsPage.tsx` — 4 карточки (обзор, структура затрат, взаиморасчёты, веса/объём),
  распределение партий по статусам с долями, средние ставки; предупреждение, если партии ведутся
  в разных местных валютах.
* `pages/TrackPage.tsx` — публичная страница `/track/:token`: полоска статуса (`Steps`), карточка
  взаиморасчётов (итог / предоплата / остаток либо тег «Оплачено»), веса и объёмы, состав заказа,
  коробки, фотофиксация, переключатель языка и внятное состояние «ссылка не найдена».
* `components/items/ItemPhotoCell.tsx` — `Upload` + `Image.PreviewGroup`: миниатюры (до 3 + «+N»),
  загрузка сразу после выбора файла, удаление по крестику, «удалить все».
* `components/items/PackagesCell.tsx` — счётчик `2/5` с цветом (недовоз — жёлтый, излишек — красный,
  совпадение — зелёный) и подсказкой.
* `components/batch/TrackingLinkButton.tsx` — копирование публичной ссылки + кликабельный адрес.
* `components/PlanBadge.tsx` — тариф аккаунта в шапке (`Пробный PRO · 27 дн.`).
* `components/common/PhotoThumbs.tsx`, `components/tracking/TrackItemsTable.tsx`,
  `components/tracking/TrackBoxesTable.tsx` — состав заказа на публичной странице (только просмотр).
* `api/item.api.ts` — `uploadPhotos` / `deletePhoto` (FormData + увеличенный таймаут 60 с),
  `api/analytics.api.ts`, `api/tracking.api.ts`; в `api/types.ts` — типы новых DTO.
* `ItemsTable` — колонки «Фотофиксация» и «Места» + итог по местам; `ItemFormModal` — поля
  ожидаемых/принятых мест и предупреждение о недовозе; `BatchFormModal` — «Код клиента» и
  «Предоплата» с подсказкой про остаток; `SummaryCards` — карточка «Взаиморасчёты» и строка мест;
  `BatchDetailPage` — тег клиента и кнопка копирования публичной ссылки; `BatchesPage` — колонка
  «Клиент» и красный остаток к оплате.

### 6.1.5 Деплой

`backend/Dockerfile` (2-stage) + `backend/.dockerignore`, `frontend/Dockerfile` (2-stage) +
`frontend/.dockerignore`, `frontend/nginx.conf`, `docker-compose.yml` (3 сервиса + 2 тома),
`.env.example`, дополненный `.gitignore` (`uploads/`, `.env`).

## 6.2 Как это работает (теория простыми словами)

### 6.2.1 Путь фотографии: браузер → диск → ссылка в БД → Excel

```
<Upload customRequest>          фронт: файл уходит сразу после выбора, кнопки «сохранить» нет
   → item.api.uploadPhotos()    FormData, поле files; boundary axios ставит сам
   → POST /api/items/42/photos  BatchItemController принимает MultipartFile[] (field files)
   → ItemPhotoService           лимит 12 фото на позицию, вставка в конец списка photoUrls
   → FileStorageService.store() валидация: пусто / ≤ 10 МБ / content-type начинается с image/
        → ImagePreprocessor     ImageIO: масштаб по ширине ≤ 800 px, JPEG quality 0.85,
                                прозрачный фон закрашивается белым (JPEG не умеет альфу)
        → имя вида 42-9f3c1a7b.jpg  (id позиции + 8 случайных символов UUID)
        → диск ./uploads/batches/7/42-9f3c1a7b.jpg
   → BatchItem.photoUrls        в БД только строка /api/files/batches/7/42-9f3c1a7b.jpg
```

Почему так, а не `BLOB` в MySQL: картинки по 5–10 МБ раздувают базу и медленно бэкапятся, а копию
файлового каталога снять проще. В БД лежит только путь, поэтому «удалить файл» и «удалить строку» —
разные операции: в `ItemPhotoService.delete` сначала диск, потом БД; при удалении позиции или партии
файлы чистятся **до** удаления записей, иначе на диске остаются «осиротевшие» файлы.

Защита от «выхода» за каталог: в `FileStorageService.resolve(...)` путь нормализуется
(`normalize()`), и если результат не начинается с корневого каталога загрузок — бросается
`BusinessRuleException`. Имя файла генерируется из UUID, а не берётся из имени, которое прислал
клиент, поэтому `../../etc/passwd` в путь просто не попадает.

Раздача: `WebConfig` регистрирует `ResourceHandler` на `/api/files/**` → `file:<абсолютный путь>`
(важно `file:` именно с абсолютным путём, иначе Spring станет искать файлы в classpath).
`SecurityConfig` отпускает `/api/files/**` без токена — иначе битыми были бы картинки и в карточке
партии, и на публичной странице, и в отправленных ссылках.

Две ошибки вынесены в `GlobalExceptionHandler` отдельно: `MaxUploadSizeExceededException` → **413**
с текстом «Файл слишком большой: сожмите фото перед загрузкой» (без обработчика Tomcat обрывает
запрос до контроллера, и фронт показывает бессмысленную 500), и `NoResourceFoundException` → **404**
(фото удалили, а ссылка осталась открытой в чьём-то браузере).

### 6.2.2 Публичная страница заказа: токен вместо логина

* `PurchaseBatch.publicTrackingToken` — 32 hex-символа (UUID без дефисов). Генерируется в
  `@PrePersist`, для существующих партий — `ensureTrackingToken()` при выдаче. Уникальный индекс
  `uk_batch_public_token` исключает пересечение ссылок.
* Это «секрет в URL»: доступ к `/api/public/**` открыт (`permitAll`), но токен нельзя угадать,
  а список всех заказов получить нельзя — эндпоинт принимает только конкретный токен.
* Ответ — **другой граф DTO** (`PublicBatchDto`), а не `BatchResponse`. Наружу не выходят:
  пользователь/логин/почта, закупочные цены в юанях, курсы `rateCnyToLocal` / `rateUsdToLocal`,
  `commissionPercent` и `buyerCommission`. Выходят: статус, состав (название, артикул, количество,
  места, вес, объём, коробка, трек по Китаю, фото), габариты коробок и три цифры взаиморасчётов —
  итог, предоплата, остаток.
* `balanceDue = max(totalCost − prepaymentLocal, 0)` считается на сервере, и отдельно кладётся флаг
  `fullyPaid`, чтобы клиентский код не нарисовал отрицательный остаток.
* Неизвестный **или слишком короткий** токен → `NotFoundException` → **404**, а не 403: по коду 403
  злоумышленник понял бы, что такая ссылка существует, и начал бы её перебирать.

### 6.2.3 Приёмка по местам (`2/5`)

`packages_expected` — сколько мест заявлено по накладной, `packages_received` — сколько реально
принято на складе. Это учётный факт: деньги от него не зависят (себестоимость считается по весу
и объёму коробок), поэтому поля лежат рядом с позицией и не участвуют в `CostCalculator`.

Фронт показывает `2/5` и подсвечивает случай: `received < expected` — жёлтый «недовоз N мест»,
`received > expected` — красный «лишние места», равные — зелёный. Итог по партии — сумма по позициям
(во фронтенде через `useMemo`, в аналитике и Excel — на бэкенде).

### 6.2.4 Аналитика: считать в SQL, а не в памяти

Вместо «загрузить все партии и всё пересложить» — четыре агрегирующих запроса с
`where user_id = ?`, результат в closed projections (`UserBatchTotals`, `UserItemTotals`,
`UserBoxTotals`, `StatusCount`):

```
batches  : count, sum(total_cost), sum(prepayment), distinct currencies
items    : count, sum(quantity), sum(packages_expected/received), sum(net_weight), sum(net_volume),
           sum(goods / china_shipping / buyer_commission / cargo / total_cost)
boxes    : count, sum(gross_weight), sum(volume), sum(cargo_cost_usd), сумма тарифа по базам
statuses : group by status → StatusCount(status, count)
```

`AnalyticsService` только складывает и делит в `BigDecimal` с `HALF_UP`; средние величины —
«сумма / база», с проверкой базы на ноль (`avg(...)` возвращает ноль вместо `ArithmeticException`).
Средняя ставка карго за кг показывается в **долларах** — это ставка перевозчика, она не зависит от
местной валюты партии; остальные средние — в местной валюте. Поэтому если у пользователя партии
в `RUB` и в `KZT`, складывать суммы нельзя: бэкенд присылает `currencies: ["KZT","RUB"]`, а фронт
ставит жёлтое предупреждение и не подписывает общий итог одной валютой.

### 6.2.5 Тариф аккаунта и пробный период

* `UserPlan`: `FREE` / `PRO_TRIAL` / `PRO`. По умолчанию `PRO_TRIAL` в трёх местах: в конструкторе
  сущности (`@Builder.Default`), при регистрации (`AuthService.register`) и в `default 'PRO_TRIAL'`
  самой колонки — поэтому существующие строки не остались `NULL` после `ddl-auto=update`.
* `trialEndsAt = now(UTC) + User.TRIAL_DAYS (30)`. Даты везде в UTC
  (`hibernate.jdbc.time_zone=UTC`), а браузер показывает локальное время через
  `Intl.DateTimeFormat` — поэтому «30 дней» означают одно и то же в любом часовом поясе.
* `UserDto.trialDaysLeft` считается на сервере (`ChronoUnit.DAYS.between(now, trialEndsAt)`,
  не меньше нуля) — фронт не работает с датами сам и не врёт из-за перевода стрелок.
* Сейчас тариф **ничего не блокирует**: показывается только бейдж в шапке. Так не ломаются
  существующие аккаунты и существующие тесты. Точка для будущего ограничения готова:
  `BatchAccessGuard` и сервисы, где уже есть `AuthUser` (id, роль) и, при необходимости,
  `User.plan` — достаточно одной проверки «план истёк → 402/403».

### 6.2.6 Фотографии внутри Excel (Apache POI)

`XSSFSheet.createDrawingPatriarch()` даёт `XSSFDrawing` — слой «накладных» объектов листа.
Картинка добавляется в два шага:

```java
int pictureIndex = workbook.addPicture(bytes, Workbook.PICTURE_TYPE_JPEG); // кладёт бинарник в архив
XSSFClientAnchor anchor = new XSSFClientAnchor(dx1, dy1, dx2, dy2, col1, row1, col2, row2);
drawing.createPicture(anchor, pictureIndex);   // привязка картинки к диапазону ячеек
```

`XSSFClientAnchor` задаёт «зацепки» в двух ячейках плюс смещения `dx/dy` в EMU
(1 пункт = 12700 EMU, 1 пиксель при 96 dpi ≈ 9525 EMU) — поэтому фото не «прыгает», когда
пользователь меняет ширину столбца. Высота строки ставится `setHeightInPoints(...)`, ширина
колонки — `setColumnWidth(col, знаков · 256)`. Реальные пиксели читаются из заголовка изображения
(`ImageIO.getImageReaders` → `getWidth/getHeight`), весь файл декодировать не нужно.

Правила, зашитые в `ExcelPhotoWriter`: не больше **2 фото на строку** (`MAX_PHOTOS_PER_ROW`), иначе
строка раздувается и лист невозможно читать; тип картинки по магическим байтам (`FF D8` → JPEG,
иначе PNG) — все загруженные фото нормализованы в JPEG ещё при хранении, поэтому GIF/WEBP в файле
не встречаются (в POI 5.3 константы `PICTURE_TYPE_GIF` нет, и она не нужна).

В `ExcelStyles` стили создаются **один раз на книгу** и переиспользуются: у XSSF жёсткий лимит на
число стилей (64k), поэтому `createCellStyle()` внутри цикла по строкам — это будущий битый файл.
Колонка «Фото / 照片» — нулевая, и пустая ячейка в ней создаётся всегда: не создадим — съедут
границы ячеек и стили остальных колонок.

Итоговые суммы в листе «Партия» берутся из `CostCalculationService.summaryOf(batchId)`, а не
пересчитываются в POI заново — цифры в интерфейсе и в файле обязаны совпадать до копейки.

### 6.2.7 Фронтенд: `Upload`, `Image.PreviewGroup` и FormData

* `beforeUpload` отсекает не-изображения и файлы больше 10 МБ **до** отправки: пользователь видит
  свою подсказку, а не 413 от сервера. На сервере проверка остаётся — фронт обходят прямым
  запросом.
* `customRequest` отправляет файл сам (Ant Design позволяет заменить свой XHR): один файл — один
  запрос, состояние загрузки видно прямо в миниатюре.
* `showUploadList={false}` — список рисуем руками, чтобы повесить удаление на конкретный `url`.
* `Image.PreviewGroup items={photoUrls}` — большая листалка со стрелками; в таблице показываем
  до 3 миниатюр + «+N», чтобы строка не растягивалась.
* У общего Axios-клиента таймаут 15 с — для фото на медленном канале мало, поэтому в `uploadPhotos`
  стоит `timeout: 60000`. `FormData` передаётся как есть: `Content-Type` с boundary ставит браузер,
  задавать его вручную нельзя — сервер не разберёт границы частей.
* `TrackPage` использует те же типы, что и рабочая карточка партии, но маршрут `/track/:token`
  находится **вне** `ProtectedRoute` — страница открывается по ссылке без логина.

### 6.2.8 Docker: как это собирается и где живут данные

* **backend**: `maven:3.9-eclipse-temurin-17` собирает jar (отдельным слоем `dependency:go-offline`,
  поэтому правка кода не заставляет заново качать зависимости), рантайм — `eclipse-temurin:17-jre`
  (без JDK и Maven образ в разы меньше), `USER 1000`, каталог `/app/uploads` вынесен в `VOLUME`.
* **frontend**: `node:20-alpine` (`npm ci` → `npm run build`) → `nginx:1.27-alpine`, куда копятся
  `dist/` и наш `nginx.conf`. В `.dockerignore` намеренно **не** включён `nginx.conf` — иначе он
  не попал бы в контекст сборки и `COPY nginx.conf` упал бы.
* **nginx**: `location /api/ { proxy_pass http://backend:8080/api/; }` — браузер обращается к тому же
  origin, поэтому CORS в бою не нужен (запас `APP_CORS_ALLOWED_ORIGINS` остаётся для отдельного
  запуска Vite). `try_files $uri $uri/ /index.html` — чтобы `F5` на `/track/abc…` не давал 404
  (про такой маршрут знает только React Router). `client_max_body_size 64m` — иначе nginx сам
  оборвёт загрузку фото раньше, чем её примет Spring.
* **docker-compose**: `db` (`mysql:8.4`) проходит healthcheck, и только потом стартует `backend`,
  иначе Hibernate падает на первой попытке подключения. `./db` подмонтирован в
  `/docker-entrypoint-initdb.d` — скрипт `CREATE DATABASE IF NOT EXISTS` выполняется ровно один раз
  при первой инициализации тома. Именованные тома `db-data` и `uploads` переживают
  `docker compose up -d --build` и пересборку образов, поэтому база и фотофиксация не теряются.
  Порты наружу настраиваются через `.env` (`FRONTEND_PORT`, `BACKEND_PORT`, `MYSQL_PORT`).

## 6.3 Инструкция по запуску (Часть 2)

### 6.3.1 Локальный запуск — как раньше, плюс пара деталей

```bat
cd D:\cargo-tracker\backend
set JAVA_HOME=D:\inteljidea\17jdk
mvn spring-boot:run        :: либо запуск класса CargoTrackerApplication из IDEA
cd D:\cargo-tracker\frontend
npm run dev
```

Схема обновится сама (`spring.jpa.hibernate.ddl-auto=update`): появятся `users.plan` (сразу
`PRO_TRIAL`), `users.trial_ends_at`, `purchase_batches.client_code / public_tracking_token /
prepayment_local`, `batch_items.packages_expected / packages_received` и таблица
`batch_item_photos`. Существующие данные не удаляются и не меняются; только старым строкам позиций
MySQL проставит неявный `0` в колонки мест — их стоит заполнить руками (в коде дефолт `1`).

Каталог загрузок локально — `backend/uploads/` (добавлен в `.gitignore`), переопределяется
переменной `APP_UPLOAD_DIR`. Лимиты в `application.properties`:
`app.photo.max-width=800`, `app.photo.max-source-bytes=10485760` (10 МБ на исходник),
`app.photo.max-per-item=12`, `spring.servlet.multipart.max-file-size=12MB`,
`spring.servlet.multipart.max-request-size=48MB`.

### 6.3.2 Проверка новых сценариев в интерфейсе

1. Партия → вкладка «Товары» → колонка «Фотофиксация»: загрузить одну или несколько картинок.
   Миниатюра появляется сразу, большая листалка — по клику, крестик удаляет фото и ссылку, и файл.
2. В форме товара: `Ожидается 5`, `Принято 2` → счётчик в таблице становится жёлтым, в карточках
   партии появляется строка «Места (принято / ожидается)».
3. «Настройки партии» → `Код клиента` и `Предоплата` → в карточках виден «Остаток к оплате»,
   в списке партий остаток горит красным, при полном покрытии — тег «Оплачено».
4. В карточке партии — кнопка копирования публичной ссылки. Открыть её в режиме инкогнито:
   `/track/{token}` показывает заказ без закупочных цен и курсов, язык переключается `中文 | RU | EN`,
   а битая ссылка даёт внятное «Заказ не найден», а не пустой экран.
5. Меню «Аналитика» → итоги по всем партиям, распределение по статусам, средние ставки; при партиях
   в разных местных валютах — жёлтое предупреждение.
6. «Скачать Excel» → лист «Товары» с колонкой «Фото / 照片» и встроенными миниатюрами; в листе
   «Партия» — `Код клиента`, `Места (принято / ожидается)`, `Предоплата, мест.`,
   `Остаток к оплате, мест.`. Подписи — на языке интерфейса (ru / en / zh).
7. В шапке справа — бейдж тарифа (`Пробный PRO · N дн.`): у нового пользователя 30 дней.

### 6.3.3 Деплой через Docker

```bash
cd D:\cargo-tracker
copy .env.example .env        # и обязательно поменять JWT_SECRET и пароли
docker compose up -d --build

docker compose ps             # db (healthy), backend, frontend
docker compose logs -f backend
```

Адреса: фронтенд — <http://localhost:8081>, API — <http://localhost:8080/api>.
Первый вход: `admin` / `Admin123!` (или свои значения из `.env`); регистрация даёт обычного
пользователя с `PRO_TRIAL` на 30 дней.

Куда смотрим данные:

```bash
docker compose exec backend ls -lR /app/uploads/batches
docker volume ls
```

Полезные команды: `docker compose restart backend` — только backend; `docker compose down` —
контейнеры падают, тома с базой и фото остаются; `docker compose down -v` — **удаляет тома вместе с
базой данных и фотофиксацией** (только при осознанной очистке, на рабочей машине не выполнять).

### 6.3.4 Тесты и сборка

```bash
cd D:\cargo-tracker\backend  && mvn -o test
cd D:\cargo-tracker\frontend && npm run build
```

`mvn -o test` — **55 тестов** (`CostCalculatorTest` 13, `CostCalculationServiceTest` 9,
`ExcelExportServiceTest` 8, `AuthControllerTest` 7, `CargoFlowVolumeBillingIntegrationTest` 6,
`PhotoAndTrackingIntegrationTest` 7, `AnalyticsBillingIntegrationTest` 5),
`BUILD SUCCESS`. `npm run build` — `tsc --noEmit` без ошибок + `vite build` (3 172 модуля).

Новые интеграционные тесты работают на H2 в режиме MySQL и в изолированных каталогах
`target/test-uploads-photos` и `target/test-uploads-analytics` — рабочая `cargo_tracker_db`
и реальные загрузки не затрагиваются. Покрыто: multipart → файл на диске → сжатие 1000×750 в
800×600 JPEG → раздача статики без токена; отказ не-изображению; отсутствие `unitPriceCny`,
`rateCnyToLocal`, `rateUsdToLocal`, `commissionPercent`, `buyerCommission`, `username` в публичном
ответе; запрет на загрузку фото в чужую позицию; удаление фото снимает файл с диска; миниатюра
присутствует в `xl/media/` готового `.xlsx`; регистрация даёт `PRO_TRIAL` и ~30 дней; `balanceDue`
считает сервер; формулы аналитики (`total = товар + доставка КНР + комиссия + карго`,
комиссия `5 %` от `товар + доставка КНР`).

## 6.4 На что обратить внимание в Части 2 (что стоит изучить самостоятельно)

1. **`backend/.../service/storage/FileStorageService.java`** и **`ImagePreprocessor.java`** —
   «безопасный файловый склад»: валидация типа и размера, имя из UUID, нормализация пути и проверка,
   что файл не выходит за каталог загрузок, масштабирование через `ImageIO` и перемодирование в JPEG
   (и почему прозрачность приходится закрашивать белым). Видны два осознанных компромисса: что делать
   с форматом, который JDK не читает (файл сохраняется как есть), и зачем нормализовать всё в один
   формат ради Excel и кэширования.
2. **`backend/.../service/publicapi/PublicTrackingService.java`** + **`dto/publicapi/*`** — как из той
   же сущности `PurchaseBatch` собирается **безопасный** граф ответа. Сравните с
   `PurchaseBatchService.get(...)`: там показаны цены и курсы, потому что данные видит владелец, а
   здесь ссылку видит посторонний человек — отсюда и отдельный DTO, и `NotFoundException` вместо 403.
3. **`backend/.../service/export/ExcelPhotoWriter.java`** — якоря `XSSFClientAnchor`, EMU, ширина
   колонки в 1/256 символа и высота строки в пунктах; рядом **`ExcelStyles.java`** — почему стили
   создаются один раз на книгу, а не в цикле по строкам.
4. **`backend/.../service/analytics/AnalyticsService.java`** + **`repository/projection/*`** —
   закрытые проекции и агрегация в SQL: как получить сводку по всем партиям четырьмя запросами
   вместо «выбрать всё и считать в цикле».
5. **`frontend/src/components/items/ItemPhotoCell.tsx`** и **`frontend/src/pages/TrackPage.tsx`** —
   два лица одного функционала: здесь загрузка и удаление через `Upload`/`customRequest`, там только
   просмотр через `Image.PreviewGroup`, но URL одни и те же — те самые `/api/files/...`.

Полезно посмотреть рядом: `config/WebConfig.java` (раздача статики с диска),
`config/SecurityConfig.java` (какие пути стали публичными и почему),
`service/photo/ItemPhotoService.java` (очерёдность «снять файл → убрать ссылку»),
`frontend/src/api/item.api.ts` (FormData и таймаут), `frontend/nginx.conf` (прокси и SPA-fallback),
`docker-compose.yml` (healthcheck MySQL и тома).

## 6.5 Что осталось за рамками Части 2 (осознанные ограничения)

* **Docker-конфигурация не собиралась на этой машине**: Docker CLI здесь не установлен, поэтому
  `docker compose up --build` не выполнялся. `Dockerfile`-ы, `nginx.conf` и `docker-compose.yml`
  выверены вручную и не мешают локальному запуску; при первом боевом запуске нужен интернет для
  загрузки базовых образов, `npm ci` и Maven-зависимостей.
* **backend против реальной `cargo_tracker_db` снова не запускался** (офлайн-Maven не подтягивает
  `spring-boot-maven-plugin`): фото, трекинг, аналитика и тариф покрыты 19 новыми автотестами на H2
  в режиме MySQL и с реальной файловой системой, но финальную проверку в браузере с MySQL нужно
  сделать после запуска backend (п. 6.3.2).
* Фотофиксация привязана к позиции, а не к коробке или партии; нет разделения по этапам
  (упаковка / вскрытие / брак) и в Excel кладутся только две первые миниатюры.
* Тариф (`FREE` / `PRO_TRIAL` / `PRO`) пока только отображается: лимиты («N активных партий на FREE»,
  «N МБ фотофиксации») не введены — для этого достаточно одной проверки в сервисах /
  `BatchAccessGuard`, все данные (`plan`, `trialEndsAt`, количество партий) уже есть.
* Публичная ссылка не отзывается и не пересоздаётся (нет кнопки «новый токен»), нет срока действия
  ссылки и rate limit на `/api/public/**` — при публичном хостинге это первый кандидат на доработку.
* Аналитика не складывает разные местные валюты в один итог (только предупреждение) и не имеет
  исторических срезов по месяцам; для отчётов за период нужен `group by` по дате партии.
* При удалении учётной записи файлы её партий не чистятся (нужен отдельный процесс-«уборщик»);
  при удалении партии и позиции очистка каталога реализована.

---

# 7. Часть 3: строгая роль ADMIN, тариф FREE по умолчанию и админ-панель

> **Важно к главе 6:** пункт 6.5 «Тариф пока только отображается: лимиты не введены» с этой части
> **неактуален**. Лимиты введены и работают на бэкенде; кроме того, полностью пересмотрена модель
> тарифа и роль администратора (автоматический `PRO_TRIAL` и bootstrap-аккаунт `admin/Admin123!`
> удалены). Далее — что именно изменилось, как это работает и как проверять.

## 7.1 Что сделано

### 7.1.1 Новая модель в двух абзацах

* **Администратор — это не отдельный аккаунт и не «первый зарегистрированный».** Роль `ADMIN`
  получает только тот пользователь, чей email **точно совпадает** со значением
  `app.admin.email` в конфиге. Никаких учётных записей «из конфига», никаких общих паролей.
* **Новый пользователь — это `USER` + `FREE`.** Никакого автоматического пробного `PRO_TRIAL`
  на 30 дней больше нет. `PRO` и `PRO_TRIAL` выдаёт **только администратор** руками через
  новую админ-панель.
* **На FREE можно вести `app.plan.free-batch-limit` партий (по умолчанию 2).** Попытка создать
  третью партию даёт `403` с машинным кодом `PRO_REQUIRED`. Выгрузка партии в Excel
  (в том числе с фотографиями) на FREE тоже запрещена — тот же код.
* **Администратор живёт на `PRO` бессрочно** (`plan = PRO`, `subscriptionEndsAt = null`), его
  нельзя понизить или заблокировать через админ-API — это защита «выстрелить себе в ногу».

### 7.1.2 Backend: роль, тариф, ограничения

| Файл | Что делает |
| --- | --- |
| `entity/User.java` | дефолт `plan = FREE`; поле `blocked` (новая колонка `blocked` в БД); поле `subscriptionEndsAt` вместо `trialEndsAt` (колонка в БД осталась `trial_ends_at`); методы `isAdmin()` и `isSubscriptionActive(now)` |
| `entity/UserPlan.java` | задокументированные смыслы: `FREE` — базовый, `PRO_TRIAL` — только вручную и со сроком, `PRO` — оплаченный/бессрочный |
| `config/AdminRoleInitializer.java` (заменил `AdminBootstrapInitializer`) | при старте **ничего не создаёт**: повышает того, чей email совпал с `app.admin.email`, и снимает роль с всех остальных `ADMIN` → они становятся `USER` + `FREE` |
| `service/support/AdminAccountPolicy.java` | `promote()` / `demote()` / `email()`; сравнение почты без учёта регистра |
| `service/support/PlanAccessPolicy.java` | `freeBatchLimit()`, `hasActivePro(user)`, `assertBatchCreationAllowed(userId)`, `assertExportAllowed(userId)` |
| `exception/PlanRestrictionException.java`, `exception/AccountBlockedException.java` | `403` + машинные коды `PRO_REQUIRED` и `ACCOUNT_BLOCKED` |
| `dto/error/ErrorResponse.java`, `exception/GlobalExceptionHandler.java`, `security/RestSecurityErrorHandler.java` | в теле каждой ошибки появилось поле `code`: `PRO_REQUIRED`, `ACCOUNT_BLOCKED`, `ACCESS_DENIED`, `AUTH_REQUIRED` |
| `service/AuthService.java` | регистрация всегда даёт `USER` + `FREE` + `blocked = false`; если почта совпала с `app.admin.email` — это администратор; при входе и `refresh` роль и блокировка пересчитываются, заблокированный вход → `ACCOUNT_BLOCKED` |
| `security/AppUserDetailsService.java` | `User.withUsername(...).disabled(user.isBlocked())` — блокировка срабатывает до проверки пароля |
| `service/PurchaseBatchService.java` | `assertBatchCreationAllowed(userId)` **до** сохранения партии |
| `service/ExcelExportService.java` | `assertExportAllowed(userId)` **до** `accessGuard`, пересчёта и работы Apache POI |
| `repository/UserRepository.java`, `repository/PurchaseBatchRepository.java`, `repository/projection/UserBatchCount.java` | `findAllByRole`, `findAllByOrderByCreatedAtDescUsernameAsc`, `countByUserId`, `readBatchesCountByUser` (число партий одним запросом, projection) |
| `dto/admin/AdminUserDto.java`, `dto/admin/GrantPlanRequest.java`, `dto/admin/BlockRequest.java`, `service/AdminUserService.java`, `web/AdminUserController.java` | API админ-панели: список пользователей с числом партий, выдача/сброс тарифа, блокировка/разблокировка |
| `dto/plan/PlanInfoDto.java`, `web/PlanController.java` | `GET /api/plan/info` — лимит FREE и контакт администратора, чтобы фронт не хранил «магическую двойку» |
| `config/SecurityConfig.java` | `/api/admin/**` требует `hasRole("ADMIN")`; `/api/plan/**` — просто авторизованного пользователя |
| `resources/application.properties` | `app.admin.email=${APP_ADMIN_EMAIL:admin@cargotracker.local}`, `app.plan.free-batch-limit=${APP_PLAN_FREE_BATCH_LIMIT:2}`; удалены `app.admin.bootstrap-enabled`, `app.admin.username`, `app.admin.password` |
| `.env.example`, `docker-compose.yml` | те же две переменные; переменные bootstrap-администратора удалены |

Новые эндпоинты:

```
GET  /api/plan/info                       # { freeBatchLimit, adminContact } — любому авторизованному
GET  /api/admin/users                     # список пользователей + batchesCount (только ADMIN)
PUT  /api/admin/users/{userId}/plan       # { plan: FREE|PRO|PRO_TRIAL, days, extend }
PUT  /api/admin/users/{userId}/blocked    # { blocked: true|false }
```

### 7.1.3 Backend: тесты (78 штук, `BUILD SUCCESS`)

| Тест | Кол-во | Что покрывает |
| --- | --- | --- |
| `service/support/PlanAccessPolicyTest.java` (новый) | 7 | третья партия на FREE → `PRO_REQUIRED`; `ADMIN` не смотрит на счётчик; активный `PRO` мимо лимита; истёкший `PRO` = FREE; `PRO_TRIAL` без даты не активен; выгрузка на FREE запрещена, `PRO`/`ADMIN` разрешены; машинный код |
| `service/AdminUserServiceTest.java` (новый) | 7 | выдача `PRO` от сегодня; повторная выдача продлевает **от остатка**; `extend = false` считает от сегодня; сброс на `FREE` чистит план и дату; `PRO` без `days` → ошибка; тариф администратора защищён; блокировка обычного пользователя работает, самоблокировка запрещена |
| `web/PlanAndAdminAccessIntegrationTest.java` (новый) | 8 | лимит FREE и `PRO_REQUIRED` на третьем запросе; запрет Excel; `/api/plan/info`; `/api/admin/**` для обычного пользователя → `ACCESS_DENIED`; после выдачи `PRO` лимит снят и Excel доступен; в таблице админа есть пользователь и `batchesCount`; админ не может сбросить свой тариф и заблокировать себя; заблокированный аккаунт не может ни войти, ни обновить токен (`ACCOUNT_BLOCKED`) |
| `service/ExcelExportServiceTest.java` (обновлён) | 9 | добавлена проверка: на FREE отказ бросается **до** `accessGuard.requireBatch(...)` и до обращения к репозиторию позиций |
| `web/AuthControllerTest.java` (обновлён) | 7 | в JSON `UserDto` появились `plan`, `proActive`, `blocked` |
| `web/CargoFlowVolumeBillingIntegrationTest.java`, `web/PhotoAndTrackingIntegrationTest.java` (обновлены) | 6 + 7 | тестовые пользователи становятся `ADMIN` совпадением email (им нужно больше двух партий), а не bootstrap-аккаунтом |
| `web/AnalyticsBillingIntegrationTest.java` (обновлён) | 5 | `app.admin.email` выставлен на несуществующий адрес → в тесте нет администратора; старый тест «регистрация даёт `PRO_TRIAL`» заменён на «регистрация даёт `FREE` без срока» |
| остальные (`CostCalculatorTest` 13, `CostCalculationServiceTest` 9) | 22 | без изменений |

### 7.1.4 Frontend: API и типы

* `api/types.ts` — в `UserDto`: `plan`, `subscriptionEndsAt`, `planDaysLeft`, `proActive`, `blocked`;
  новые типы `PlanInfoDto`, `AdminUserDto`, `GrantPlanPayload`; в `ApiErrorResponse` — `code`.
* `api/client.ts` — константа `ERROR_CODE` (`PRO_REQUIRED`, `ACCOUNT_BLOCKED`), функции `errorCode()`
  и `isProRequiredError()`; ответный интерцептор при `ACCOUNT_BLOCKED` вне авторизационных запросов
  снимает сессию и уводит на `/login?reason=blocked`; при отказе `refresh` причина та же, если
  отказ был из-за блокировки.
* `api/plan.api.ts` (новый) — `planApi.info()`.
* `api/admin.api.ts` (новый) — `adminApi.users()`, `adminApi.changePlan()`, `adminApi.setBlocked()`.

### 7.1.5 Frontend: интерфейс

* `components/PlanBadge.tsx` — три состояния бейджа в шапке: `ADMIN · PRO` (без дней и без «пробный»),
  `PRO (до ДД.ММ.ГГГГ)` для активного подписочного тарифа, `FREE` (кликабельный, открывает модалку).
* `components/plan/PlanUpgradeModal.tsx`, `components/plan/usePlanInfo.ts`,
  `components/plan/PlanGateProvider.tsx` (новые) — одна модалка «что даёт PRO и у кого просить» на всё
  приложение; лимит и почта администратора берутся с бэкенда.
* `auth/AdminRoute.tsx` (новый) + `App.tsx` — маршруты `/admin` (redirect) и `/admin/users`,
  доступ только для `ADMIN`; `components/AppLayout.tsx` — пункт меню «Администрирование» только для `ADMIN`.
* `pages/AdminUsersPage.tsx` + `components/admin/UserPlanActions.tsx` (новые) — таблица пользователей
  (пользователь, роль, тариф со сроком, число партий, доступ) и кнопки: `+30 дней PRO`, `+90 дней PRO`,
  `Выдать PRO на 7 дней (Тест)`, `Сбросить на FREE`, `Блок / Разблок`. Строка администратора показана,
  но кнопки на ней заблокированы с пояснением.
* `pages/BatchesPage.tsx` — исправлены единицы в сводке: «Карго (все партии)» и «Себестоимость (все
  партии)» больше не подписаны абсурдным «мест.», теперь это деньги с валютой партии (`RUB`, `USD`, `CNY`…);
  колонки таблицы сжаты (шаг `size="small"`, `scroll={{ x: 1240 }}`), чтобы типовые 1440 px экрана
  хватало без горизонтальной прокрутки; под заголовком — подсказка «Тариф FREE: партий X из Y» со ссылкой
  «Как получить PRO?».
* `components/batch/ExportButton.tsx`, `components/batch/BatchFormModal.tsx` — при `PRO_REQUIRED`
  помимо сообщения открывается та же модалка с условиями тарифа.
* `pages/LoginPage.tsx`, `auth/AuthContext.tsx` — отдельный понятный текст для заблокированной учётки
  (а не «сессия истекла»).
* `utils/format.ts` — `formatPlainDate()` для «до 15.11.2025» (не зависит от локали браузера).
* `src/i18n/locales/{ru,en,zh}.json` — 64 новых ключа (`app.menu.admin`, `app.plan.*`, `plan.modal.*`,
  весь раздел `admin.*`, `batches.freeHint*`, `common.close/confirm`, `auth.login.blocked*`), удалён
  ключ `batches.stats.localSuffix`; тексты подсказок на страницах входа и регистрации переписаны под
  новую модель (больше нет «демо-администратора из application.properties» и «30 дней пробного PRO»).

## 7.2 Как это работает (теория простыми словами)

### 7.2.1 Откуда берется роль ADMIN — только совпадение почты

Единственный источник роли — значение `app.admin.email` в конфиге. Проверка происходит в трёх местах:

1. **Старт приложения** (`AdminRoleInitializer`): если в базе есть пользователь с такой почтой —
   он `ADMIN`, `PRO`, без срока, разблокирован. Все остальные `ADMIN` в базе понижаются до `USER` + `FREE`.
2. **Регистрация** (`AuthService.register`): новый пользователь всегда `USER` + `FREE`; если он ввёл
   почту из `app.admin.email` — сразу становится администратором.
3. **Вход и обновление токена** (`AuthService.login/refresh`): роль и признак блокировки пересчитываются
   заново. Это закрывает главный риск JWT — старый токен не сохраняет привилегии, если роль сняли.

Практическое следствие: **если поменять `app.admin.email`, старый администратор при следующем старте
или входе станет обычным `USER` на FREE.** Поэтому в проекте оставлен прежний адрес
`admin@cargotracker.local` — он уже есть в рабочей базе.

### 7.2.2 Почему убрали bootstrap-администратора

Вариант «создать `admin` с паролем из конфига» или «первому зарегистрированному дать ADMIN» плох тем,
что пароль уезжает в `application.properties`/`.env`, а право администратора получает любой, кто успел
зарегистрироваться первым (или угадал этот момент). Теперь привилегия привязана к контролю над почтовым
ящиком: чтобы стать администратором, нужно владеть почтовым ящиком адреса из конфига, и этот адрес меняется
только через перезапуск сервиса.

### 7.2.3 Что значит «PRO активен» (одна формула на бэкенде)

```java
// User.isSubscriptionActive(now)
if (plan == null || plan == FREE)      -> false
if (subscriptionEndsAt == null)        -> true, только если plan == PRO   // бессрочный PRO (и администратор)
иначе                                  -> subscriptionEndsAt.isAfter(now)
```

`now` — `LocalDateTime.now(ZoneOffset.UTC)`, а в `application.properties` стоит
`hibernate.jdbc.time_zone=UTC`, поэтому срок не «плывёт» от перевода часов. Фронтенд эти выводы
не дублирует: он получает готовые `proActive` и `planDaysLeft`.

### 7.2.4 Лимит FREE и почему проверка идёт до «дорогой» работы

```java
// PurchaseBatchService.create(...)
planAccessPolicy.assertBatchCreationAllowed(userId);   // countByUserId >= freeBatchLimit -> 403 PRO_REQUIRED
```

Для `ADMIN` и для пользователя с активным `PRO`/`PRO_TRIAL` проверка просто пропускается.
В `ExcelExportService.exportBatch(...)` проверка тарифа стоит **самой первой** — до `accessGuard`,
до пересчёта себестоимости и до создания `XSSFWorkbook`: отказ должен быть мгновенным, а не через
2 секунды бесполезной работы процессора.

### 7.2.5 Машинные коды ошибок вместо переведённых строк

Раньше фронт различал ошибки только по тексту — а тексты переводятся на три языка и меняются.
Теперь в каждом ответе ошибки есть `code`:

| Код | Когда | Что делает фронт |
| --- | --- | --- |
| `PRO_REQUIRED` | третья партия на FREE, выгрузка Excel на FREE | `isProRequiredError(error)` → открывает модалку с условиями PRO и почтой администратора |
| `ACCOUNT_BLOCKED` | вход/refresh заблокированной учётки | снимает сессию, редирект на `/login?reason=blocked`, отдельный алерт |
| `ACCESS_DENIED` | обычный пользователь лезет в `/api/admin/**` | сообщения админ-раздела, экран «только для администратора» |
| `AUTH_REQUIRED` | истёкший/отсутствующий токен | штатный refresh-цикл или логин |

### 7.2.6 Как работает блокировка (цепочка насквозь)

1. Администратор жмёт «Блок» → `PUT /api/admin/users/{id}/blocked` → `AdminUserService.setBlocked(...)`.
2. `AppUserDetailsService` отдаёт Spring Security `User.withUsername(...).disabled(true)`, поэтому
   `DaoAuthenticationProvider` отказывает **до** сверки пароля (атака перебором по заблокированной
   учётке бессмысленна).
3. `AuthService` превращает отказ в `AccountBlockedException` → `403 { code: "ACCOUNT_BLOCKED" }`.
4. Активный сеанс тоже гаснет: интерцептор Axios видит `ACCOUNT_BLOCKED` в любом запросе и делает
   `forceLogout('blocked')` — чистит токены и уводит на `/login?reason=blocked`.

Самоблокировка запрещена на уровне сервиса (проверка «нельзя заблокировать самого себя» идёт раньше
проверки «администратора менять нельзя», иначе пользователь получил бы невнятное сообщение про `app.admin.email`).

### 7.2.7 Продление «от остатка» — зачем это нужно

```
base      = max(сейчас_UTC, subscriptionEndsAt)     // если подписка ещё действует — отсчитываем от её конца
newEndsAt = base + days                             // days = 30 / 90 / 7
```

Иначе каждая новая выдача «+30 дней» при остатке в 25 дней тихо съедала бы оплаченные дни.
Кнопка «7 дней (Тест)» передаёт `extend = false` — тестовый срок всегда считается от сегодняшнего дня,
чтобы удобно проверять сценарии истечения. `GrantPlanRequest` валидирует `days` в диапазоне 1…3650,
а `plan = PRO` без `days` отвергается (кроме администратора, у которого `PRO` бессрочный по правилу роли).

### 7.2.8 Перехватчики Axios — что изменилось

Схема «401 → один общий refresh → повтор запроса» осталась. Добавлено:

* до всей логики 401 проверяется `code === ACCOUNT_BLOCKED` (для не-авторизационных запросов) —
  сессия снимается сразу;
* если `refresh` не прошёл и отказ был про блокировку, причина разлогина — `blocked`, а не `expired`.

### 7.2.9 Одно модальное окно PRO на всё приложение

`components/plan/PlanGateProvider.tsx` держит единственный экземпляр `<PlanUpgradeModal>` и отдаёт
функцию `openProModal()` через контекст. Её вызывают: бейдж `FREE` в шапке, форма партии при отказе,
кнопка «Excel» при отказе. Держать шесть копий такого окна и шесть запросов `/api/plan/info` — верный путь
к расхождению текстов и цифр; здесь и текст, и лимит в одном месте.

### 7.2.10 Таблица партий: деньги — это деньги

`Statistic` «Карго (все партии)» и «Себестоимость (все партии)» подписывались
`batches.stats.localSuffix` = «мест.» (места, т. е. штуки груза). Это ошибка единиц: значения — деньги.
Теперь используется `moneyValue(totals.cargo, localCurrency)`, где `localCurrency` — валюта первой
партии в списке (партии одного аккаунта ведут в одной местной валюте), а ключ `localSuffix` удалён из
всех трёх локалей. Ширины колонок пересчитаны (статус 110, клиент 110, курсы 120, комиссия 70,
места 70, вес 120, объём 130, карго 110, себестоимость 110, действия 170) + `size="small"` — на экране
1440 px горизонтальной прокрутки нет.

## 7.3 Инструкция по запуску (Часть 3)

### 7.3.1 Схема базы обновится сама

```
spring.jpa.hibernate.ddl-auto=update
```

При первом запуске этой версии в `cargo_tracker_db`:

* добавится колонка `users.blocked` (`bit not null`, MySQL проставит существующим строкам `0`);
* колонка `users.trial_ends_at` **останется** как есть — в коде это поле `subscriptionEndsAt`
  (переименование колонки потребовало бы миграции, а смысла в нём нет);
* ничего не удаляется; старые пользователи с `PRO_TRIAL` сохранят запись, но если срок прошёл —
  `proActive = false`, то есть фактически они на FREE. Кнопка «Сбросить на FREE» приводит таких
  пользователей к чистому состоянию (`plan = FREE`, `subscriptionEndsAt = null`).

### 7.3.2 Запуск backend и frontend

```bat
cd D:\cargo-tracker\backend
set JAVA_HOME=D:\inteljidea\17jdk
mvn spring-boot:run            :: либо запуск CargoTrackerApplication из IDEA

cd D:\cargo-tracker\frontend
npm run dev                    :: http://localhost:5173
```

### 7.3.3 Как стать администратором (пошагово)

1. Откройте `backend/src/main/resources/application.properties` и посмотрите значение
   `app.admin.email` (по умолчанию `admin@cargotracker.local`).
2. Зарегистрируйтесь в интерфейсе с **этой** почтой (или зарегистрируйте нового пользователя и
   перезапустите backend — `AdminRoleInitializer` его повысит).
3. В шапке появится бейдж `ADMIN · PRO`, а в меню — пункт «Администрирование» (`/admin/users`).
4. Нужен другой администратор? Поменяйте `app.admin.email` (или переменную `APP_ADMIN_EMAIL`) и
   перезапустите backend: прежний администратор автоматически станет `USER` + `FREE`.

### 7.3.4 Как выдать PRO и проверить поведение FREE

1. `/admin/users` → найдите пользователя, у него в столбце «Тариф» тег `FREE`.
2. Нажмите `+30 дней PRO` — бейдж пользователя станет `PRO (до ДД.ММ.ГГГГ)`, в столбце «Партий»
   исчезнет пометка «лимит FREE исчерпан». `+90 дней PRO` продлит **от остатка**, а
   `Выдать PRO на 7 дней (Тест)` отсчитает срок от сегодня.
3. `Сбросить на FREE` (с подтверждением) возвращает пользователя в базовое состояние,
   `Блок` / `Разблок` закрывают и открывают вход. Строка администратора видна, но кнопки на ней
   неактивны — тариф и доступ администратора защищаются на бэкенде.
4. Под пользователем на FREE: создайте две партии — всё проходит; попытка третьей даёт красный
   текст и модалку «Что даёт тариф PRO» с почтой администратора; кнопка «Excel» у партии на FREE
   даёт тот же отказ и модалку. Подсказка под заголовком списка партий показывает
   «Тариф FREE: партий в работе 2 из 2».
5. Заблокируйте пользователя и попробуйте войти под ним — будет алерт «Аккаунт заблокирован»,
   а не «неверный пароль»; `refresh` существующей сессии тоже отсекается.

### 7.3.5 Деплой через Docker: переменные Части 3

```
APP_ADMIN_EMAIL=admin@cargotracker.local     # единственный источник роли ADMIN
APP_PLAN_FREE_BATCH_LIMIT=2                  # сколько партий можно вести на FREE
```

`APP_ADMIN_BOOTSTRAP_ENABLED`, `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD` из `.env.example` и
`docker-compose.yml` **удалены** — если они останутся в вашем `.env`, они просто игнорируются.

### 7.3.6 Тесты и сборка (проверено в этой части)

```bash
cd D:\cargo-tracker\backend  && mvn test        # 78 тестов, 0 Failures / 0 Errors / 0 Skipped, BUILD SUCCESS
cd D:\cargo-tracker\frontend && npm run build   # tsc --noEmit без ошибок + vite build (3 180 модулей)
```

Интеграционные тесты тарифа работают на H2 в режиме MySQL; рабочая `cargo_tracker_db` не затрагивается.
Тесты, которым нужно больше двух партий, намеренно делают тестового пользователя администратором
совпадением email, а `AnalyticsBillingIntegrationTest` ставит `app.admin.email` на несуществующий
адрес, чтобы проверить поведение чистого FREE.

## 7.4 На что обратить внимание (что стоит изучить самостоятельно)

1. **`backend/src/main/java/com/cargotracker/service/support/PlanAccessPolicy.java`** — весь тариф
   в одном месте: как считается `hasActivePro`, где именно проверяется лимит партий и выгрузки, как
   лимит отдаётся фронту. Меняя лимит или добавляя новое «платное» умение, правьте этот файл.
2. **`backend/src/main/java/com/cargotracker/service/AdminUserService.java`** вместе с
   **`config/AdminRoleInitializer.java`** — правила выдачи тарифа (продление от остатка, `extend`),
   защита администратора и то, как роль пересобирается при старте. Здесь же видно, почему самоблокировка
   проверяется раньше защиты администратора.
3. **`frontend/src/components/plan/PlanGateProvider.tsx`** вместе с **`frontend/src/api/client.ts`** —
   как одно общее модальное окно тарифа связано с интерцептором Axios, который различает ошибки по машинному
   коду (`PRO_REQUIRED`, `ACCOUNT_BLOCKED`), а не по переведённому тексту.

## 7.5 Что осталось за рамками Части 3 (осознанные ограничения)

* **Нет платёжного шлюза и самообслуживания:** PRO нельзя купить самому, только ручная выдача
  администратором. Для приёма оплаты нужен отдельный модуль (провайдер + автопродление в `AdminUserService`).
* **Нет журнала действий администратора:** кто, кому и когда выдал PRO или заблокировал — видно только
  из логов приложения. Для аудит-трейла нужна отдельная таблица `admin_audit_log`.
* **Нельзя понизить или заблокировать администратора из интерфейса** — это сделано специально
  (иначе один неверный клик оставляет систему без администратора). Управление ролью — только через
  `app.admin.email` и перезапуск.
* **Лимит FREE считает все партии пользователя, а не «активные».** Удаление партии освобождает слот
  (`countByUserId`), архивные/закрытые партии тоже считаются — при необходимости добавляется фильтр
  по статусу в `PurchaseBatchRepository.countByUserId(...)`.
* **Нет квот на фотофиксацию и объём хранилища** — тариф ограничивает только число партий и выгрузку Excel.
* **Одна «местная» валюта на аккаунт в сводке:** в карточках «Карго» и «Себестоимость» используется
  валюта первой партии; смешение валют по-прежнему лечится только предупреждением в аналитике.


---

# 8. Часть 4 (исправление критического бага): падение страницы партии — «Rendered more hooks than during the previous render»

## 8.1 Что сделано

* **`frontend/src/pages/BatchDetailPage.tsx`** — устранено нарушение «правил хуков» React.
  `useMemo` (расчёт `packages` для карточки сводки; до правки — строка 79) стоял **ниже** двух ранних
  выходов: `if (!Number.isFinite(id) || id <= 0) return …` и `if (!batch) return …`. Из-за этого
  страница партии падала сразу после того, как успевала отрисовать экран «Загрузка…». Теперь все
  вызовы хуков идут в самом начале тела компонента, до первого `if`: `App.useApp` → `useNavigate` →
  `useTranslation` → `useParams` → пять `useState` → `useCallback` (`load`) → `useEffect` →
  `useMemo` (`packages`). После ранних выходов остались только обычные вычисления (`readOnly`) и JSX,
  ни одного хука там больше нет.
* Расчёт внутри `useMemo` сделан защищённым: `(items ?? []).reduce(...)` вместо `items.reduce(...)`.
  Массивы `items` и `boxes` инициализированы пустыми массивами, поэтому при незагруженной партии
  получается `0 / 0`, а не обращение к `null`. Вычисление больше не зависит от того, пришёл ли
  `batch`, — и хук можно безопасно поднять к началу функции.
* **`frontend/scripts/scan-hooks.mjs`** (новый файл, без внешних зависимостей) — скрипт-страховка:
  обходит все `.tsx` в `src/` и печатает компоненты, где `useXxx()` стоит после раннего или условного
  `return`. Запуск: `node scripts/scan-hooks.mjs` → «Нарушений правил хуков не найдено».
* Проверены **все** страницы (`AnalyticsPage`, `AdminUsersPage`, `BatchesPage`, `TrackPage`,
  `LoginPage`, `RegisterPage`) и все компоненты в `src/components/**` — аналогичных нарушений нет.
  У вложенных компонентов `StatusLine` (в `AnalyticsPage.tsx`) и `PlanCell` (в `AdminUsersPage.tsx`)
  `useTranslation()` вызывается первым оператором функции, до условных `return`, — это корректно:
  набор хуков у них постоянен от рендера к рендеру.

## 8.2 Как это работает (теория простыми словами)

### 8.2.1 Почему React вообще считает количество хуков

Хуки не «привязаны» к месту в коде. React хранит их состояния в связанном списке и при каждом
рендере идёт по этому списку **по порядку вызова**: первый `useState` забирает ячейку №1, второй —
№2, `useCallback` — №10, `useMemo` — №12. Имена переменных для React не важны, важна именно
последовательность вызовов. Отсюда два запрета:

1. хуки вызывать только на верхнем уровне функции компонента (не внутри `if`, `for`, колбэков и
   не во вложенных функциях-рендерах);
2. порядок **и количество** вызовов должны совпадать между всеми рендерами компонента.

Если на одном рендере хуков больше, чем на предыдущем, React не может «дорисовать» список и
бросает `Rendered more hooks than during the previous render` (обратная ситуация — `Rendered fewer
hooks than expected`).

### 8.2.2 Что именно происходило в `BatchDetailPage`

| Рендер | Состояние | Сколько хуков вызвано |
| --- | --- | --- |
| 1-й (данные ещё грузятся) | `batch = null`, `items = []`, `boxes = []` | 11 хуков, затем срабатывает `if (!batch) return <Alert … />` — `useMemo` **не** выполняется, итого **11** |
| 2-й (вернулся `Promise.all([batchApi.get, itemApi.list, boxApi.list])`, `setBatch(...)` вызвал перерендер) | `batch` заполнен | те же 11 хуков **плюс** `useMemo` = **12** |

React помнит, что в прошлый раз список состоял из 11 ячеек, а теперь требует 12-ю, — исключение
прилетает ровно в строку `const packages = useMemo(...)`. Отсюда и кажущаяся «несвоевременность»
бага: при переходе на `/batches/{id}` на долю секунды показывался экран «Загрузка…», и только после
успешного ответа API страница умирала с белым экраном. Ни сами запросы, ни данные, ни Ant Design к
ошибке отношения не имели.

Второй ранний выход — `if (!Number.isFinite(id) || id <= 0)` — делал ту же дырку для «битых»
адресов вида `/batches/abc`: там `useMemo` не вызывался никогда, и ошибка возникала при любом
переходе с нормальной страницы на «битую» и обратно.

### 8.2.3 Как лечат такие баги

Лечение всегда одно: **все хуки — выше любого `return`**. Перенести `useMemo` внутрь JSX-ветки
нельзя — хук всё равно окажется в условном рендере. Правильная форма — вычисление с безопасными
значениями по умолчанию (`(items ?? [])`, `batch?.items ?? []`, `data?.x ?? 0`), а «красивый» JSX
остаётся ниже проверок. Тот же приём уже применён в `BatchesPage` (`useMemo` с `totals` до
`return`, `batches[0]?.localCurrency ?? ''`) и в `AnalyticsPage` (`data?.totalCost ?? 0`,
`data?.batchesByStatus?.[status] ?? 0`) — поэтому там ошибка и не возникала.

Дополнительно в проекте появился лёгкий `frontend/scripts/scan-hooks.mjs`, который находит этот
класс ошибок без ESLint: ищет в теле компонента верхнего уровня `return` (в том числе внутри
`if (…) { … return … }`) и смотрит, нет ли ниже вызова `use[A-Z]…(`.

### 8.2.4 Как поймать это заранее (ESLint)

Надёжный способ — `eslint-plugin-react-hooks`, правило `react-hooks/rules-of-hooks`. При проверке
этой правки оно запускалось временно (пакеты ставились без записи в `package.json`, конфиг после
проверки был удалён):
**49 файлов** `src/**/*.{ts,tsx}` — **0 ошибок и 0 предупреждений**, включая `exhaustive-deps`.
Чтобы повторить у себя:

```bash
cd D:\cargo-tracker\frontend
npm i -D eslint@9 @eslint/js@9 typescript-eslint@8 eslint-plugin-react-hooks@5
```

файл `eslint.config.mjs`:

```js
import js from '@eslint/js';
import reactHooks from 'eslint-plugin-react-hooks';
import tseslint from 'typescript-eslint';

export default tseslint.config(
  { ignores: ['dist', 'node_modules', 'scripts'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    files: ['src/**/*.ts', 'src/**/*.tsx'],
    plugins: { 'react-hooks': reactHooks },
    rules: {
      'react-hooks/rules-of-hooks': 'error',
      'react-hooks/exhaustive-deps': 'warn',
    },
  },
);
```

запуск: `npx eslint "src/**/*.{ts,tsx}"`. Что это правило действительно ловит именно такой баг,
проверено отдельно: во временно созданный файл-образец (удалён после проверки) был положен код
`useState` → `if (!data) return …` → `useMemo`, и ESLint выдал ровно ожидаемое:

```
React Hook "useMemo" is called conditionally. React Hooks must be called in the exact same order
in every component render. Did you accidentally call a React Hook after an early return?
```

Тот же тестовый код (`useState` → `if (!data) return …` → `useMemo`) скрипт `scan-hooks.mjs` тоже
находит, то есть оба инструмента реагируют правильно.

### 8.2.5 Почему `PlanCell` и `StatusLine` правила не нарушают

В них `useTranslation()` стоит первой строкой функции, а условные `return` (`if (user.role ===
'ADMIN') return …`) идут позже. Такой компонент всегда вызывает ровно один хук, сколько бы веток
`return` ни было, — порядок вызовов не ломается. Нарушение возникает только тогда, когда хук
оказывается **после** возможного выхода из функции.

## 8.3 Инструкция по запуску и проверке (Часть 4)

```bash
cd D:\cargo-tracker\frontend
npm run build                 # tsc --noEmit без ошибок + vite build (проверено: «✓ built in ~11 s»)
node scripts/scan-hooks.mjs   # «Нарушений правил хуков не найдено.»
```

Ручная проверка в браузере — сценарий, который раньше ронял страницу:

1. Backend: `cd D:\cargo-tracker\backend && mvn spring-boot:run`; frontend: `cd D:\cargo-tracker\frontend && npm run dev`.
2. Открыть список партий, кликнуть по названию партии → `/batches/{id}`.
3. **До** правки: на долю секунды экран «Загрузка…», затем белый экран и в консоли
   `Uncaught Error: Rendered more hooks than during the previous render`.
   **После** правки: карточки сводки с нулями на время загрузки, затем данные партии; переключение
   вкладок «Позиции» / «Места», кнопка «Пересчитать» и смена языка интерфейс не роняют.
4. Отдельно проверить «битый» адрес `/batches/abc` — должен быть красный `Alert`
   (`batch.detail.badId`) без исключения в консоли (этот выход тоже стоит ниже всех хуков).
5. Пройти `/admin/users` и `/analytics`: у `PlanCell` и `StatusLine` хуки объявлены до условных
   `return`, их поведение не менялось.

## 8.4 На что обратить внимание (что стоит изучить самостоятельно)

1. **`frontend/src/pages/BatchDetailPage.tsx`** — посмотрите на файл сверху вниз: сначала блок хуков
   (`App.useApp`, `useNavigate`, `useTranslation`, `useParams`, `useState`×5, `useCallback`,
   `useEffect`, `useMemo`), и только потом `if (!Number.isFinite(id) || id <= 0)` и `if (!batch)`.
   Это шаблон «хуки — всегда первыми» для любой страницы, которая что-то грузит.
2. **`frontend/scripts/scan-hooks.mjs`** — как тот же запрет проверяется без ESLint: найти в теле
   компонента верхнего уровня `return` и убедиться, что ниже нет `use[A-Z]…(`.
3. **`frontend/src/pages/BatchesPage.tsx`** (строки 33–74) — образец «как надо»: `useMemo` с `totals`
   объявлен до `return`, а значения по умолчанию (`b.summary.boxVolumeCbm ?? 0`,
   `batches[0]?.localCurrency ?? ''`) делают расчёт безопасным при пустом списке партий.
