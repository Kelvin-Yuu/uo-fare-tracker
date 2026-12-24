# UO Radar（快运雷达）系统架构文档

本文档记录 `Kelvin-Yuu/uo-fare-tracker`（包名：`com.kelvinyuu.uofaretracker`）的最终架构设计、Room 数据库表结构、核心领域模型、可插拔 Adapter 契约、后台调度与可靠性策略，以及分阶段里程碑规划。

---

## 1. 架构目标与演进原则

1. **个人 / 亲友自用优先（Offline-First & Zero-Login）**：
   - 无账号系统、无强制云端依赖，全部业务数据存储于设备本地 Room 数据库，提供版本化 JSON 完整导出/导入备份。
2. **渐进式可扩展（Progressive Architecture）**：
   - **Phase 1（Milestone 1–3）**：纯本地 Android 客户端独立运行，零运维成本。
   - **Phase 2（可选 Milestone 4）**：通过 `PromoSourceAdapter`、`FarePriceProvider` 与 `CustomHttpJsonFareProvider` 等稳定接口，未来可平滑接入轻量云端聚合服务（如 Cloudflare Workers / FastAPI + 官方邮件路由），客户端领域层与表现层无需重构。
3. **合规与高信噪比**：
   - 严禁绕过反爬/验证码或逆向封闭平台私有签名；优先使用官网公开页 Conditional GET、标准 RSS/Webhook 及 Android 端侧合法能力（`ACTION_SEND`、离线 ML Kit OCR、用户显式授权的本地 `NotificationListenerService`）。
   - 严格过滤非机票周边噪音，通知捕获默认静默入库，抢票精确闹钟由用户主动触发。

---

## 2. 系统总体架构与数据流

### 2.1 分层组件图

```mermaid
flowchart TD
    subgraph External["外部数据源与系统入口"]
        WEB["HK Express 官网 (/zh-hk/offers · /zh-cn/offers · /media-centre · 首页通告)"]
        RSS["自定义 RSS / Atom / JSON Webhook"]
        FARES["多源查价 (SerpApi · SearchApi.io · Travelpayouts · Custom HTTP · Mock)"]
        FX["open.er-api.com 每日免费汇率"]
        STATUS["航班动态 (官网深链 · 可选 AirLabs / AeroDataBox)"]
        DEVICE["端侧输入 (ACTION_SEND · ML Kit OCR · NotificationListener · 可选 AI API)"]
    end

    subgraph App["Android App (com.kelvinyuu.uofaretracker)"]
        subgraph UI["UI Layer (Jetpack Compose + Material 3 + ViewModel)"]
            DEALS["DealsScreen (优惠雷达)"]
            TRACK["TrackerScreen (航线追踪 + LCC计算器)"]
            TRIPS["TripsScreen (多人多程行程 + 年度统计)"]
            SET["SettingsScreen (源管理 + 汇率/语言 + HyperOS引导)"]
        end

        subgraph Data["Data & Adapter Layer"]
            ADAPTERS["Adapters (PromoSourceAdapter · FarePriceProvider · AiPromoParser · FlightStatusProvider)"]
            REPOS["Repositories (Promo · FareWatch · Trip · Airport · ExchangeRate)"]
            WORKERS["Background (PromoSyncWorker · FareWatchWorker · AlarmReceiver · BootCompletedReceiver)"]
        end

        subgraph Core["Core Domain & Infrastructure"]
            CALC["Calculators (LccTotalCost · ExchangeRate · CheckInReminder · PromoDeduplicator · TripAnalytics)"]
            PARSER["Parsers (HkExpressWebParser · BookingConfirmationTextParser · BackupJsonSerializer)"]
            NET["Network (ConditionalHttpClient · ExchangeRateApi)"]
            NOTIF["Notification (NotificationChannelManager · UoNotificationDispatcher · ExactAlarmScheduler)"]
            DB["Room UoDatabase (9 Entities + 6 DAOs)"]
            PREF["UserPreferencesStore (DataStore) + SecureKeyStore (Android Keystore AES-GCM)"]
        end
    end

    WEB --> ADAPTERS
    RSS --> ADAPTERS
    FARES --> ADAPTERS
    FX --> NET
    STATUS --> ADAPTERS
    DEVICE --> PARSER

    WORKERS --> REPOS
    ADAPTERS --> PARSER
    ADAPTERS --> NET
    REPOS --> ADAPTERS
    REPOS --> CALC
    REPOS --> DB
    REPOS --> PREF
    REPOS --> NOTIF
    WORKERS --> NOTIF

    DEALS --> REPOS
    TRACK --> REPOS
    TRIPS --> REPOS
    SET --> REPOS
    SET --> PREF
```

### 2.2 多源航班查价智能路由时序

```mermaid
sequenceDiagram
    participant Worker as FareWatchWorker / UI
    participant Router as FareProviderRouter
    participant Quota as UserPreferencesStore (配额守卫)
    participant RT as 实时源 (SerpApi / SearchApi.io)
    participant Cal as 日历源 (Travelpayouts / SearchApi 日历)
    participant DB as Room (watched_routes & price_snapshots)
    participant Notif as UoNotificationDispatcher

    Worker->>Router: queryRoute(watch)
    alt 固定日期 (isFlexibleDates = false)
        Router->>Quota: 检查实时源月度配额
        alt 配额充足
            Router->>RT: 查询指定日期 UO 直飞航班
        else 配额达上限或无 Key
            Router->>Cal: 尝试日历缓存源或降级 DemoMock / 提示手动快照
        end
    else 弹性日期区间 (isFlexibleDates = true)
        Router->>Cal: 优先查询月度/区间低价日历
        opt 日历无数据且用户配置了实时源
            Router->>RT: 抽样查询窗口内代表日期
        end
    end
    Router->>DB: 写入 PriceSnapshotEntity 并重算 currentLowest / average / historicalLowest
    Router->>Router: 判定告警条件 (price <= target OR drop >= 15% vs avg OR new historical low)
    opt 触发降价提醒
        Router->>Notif: 发送 uo_price_drop_alert 高优通知
    end
```

---

## 3. 工程模块结构与锁定技术栈

### 3.1 验证锁定的依赖矩阵（`android/gradle/libs.versions.toml`）

| 组件 | 版本 | 说明 |
| :--- | :--- | :--- |
| Gradle Wrapper | `8.11.1` | 位于 `android/gradlew` 与 `android/gradlew.bat` |
| Android Gradle Plugin (AGP) | `8.7.3` | `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26` |
| Kotlin / Compose Compiler / Serialization | `2.1.10` | 避开 2.1.20 与 HiltWorker 元数据兼容问题；`jvmTarget = "17"` |
| KSP | `2.1.10-1.0.30` | 驱动 Room 与 Hilt 代码生成 |
| Compose BOM | `2025.02.00` | Material 3、Material Icons、UI Tooling |
| Hilt / AndroidX Hilt | `2.55` / `1.2.0` | `hilt-android`, `hilt-work`, `hilt-navigation-compose` |
| Room | `2.6.1` | `room-runtime`, `room-ktx`, `room-compiler` |
| WorkManager | `2.10.0` | 禁用默认 `WorkManagerInitializer`，使用 `HiltWorkerFactory` |
| Navigation Compose / DataStore / Browser | `2.8.6` / `1.1.2` / `1.8.0` | 路由、偏好设置、Chrome Custom Tabs |
| OkHttp / Retrofit / Serialization JSON / Jsoup | `4.12.0` / `2.11.0` / `1.7.3` / `1.18.3` | 网络请求、SSR `__NEXT_DATA__` 与 HTML/XML 解析 |
| 单元测试 | JUnit `4.13.2` · Coroutines Test `1.9.0` · MockWebServer `4.12.0` | 纯 JVM 快速回归测试 |

> **镜像策略**：`android/settings.gradle.kts` 在 `pluginManagement` 和 `dependencyResolutionManagement` 中将 Google Maven Central 镜像（`https://maven-central.storage-download.googleapis.com/maven2/`）置于首位，其次 `google()` 与 `mavenCentral()`，避免公共 Maven 仓库限流（HTTP 429）。

### 3.2 包结构规范（`com.kelvinyuu.uofaretracker`）

```text
com.kelvinyuu.uofaretracker
├── UoFareTrackerApp.kt             # @HiltAndroidApp + Configuration.Provider (HiltWorkerFactory)
├── MainActivity.kt                 # 单 Activity Compose 宿主 + ACTION_SEND 分享入口
├── core/
│   ├── domain/
│   │   ├── model/                  # PromoPlatform, PromoCategory, FeedSourceType, UoFareTier,
│   │   │                           # CurrencyCode, AppLanguage, BookingChannel, PromoDealDraft,
│   │   │                           # TripAnalyticsSummary
│   │   └── calculator/             # ExchangeRateConverter, LccTotalCostCalculator,
│   │                               # CheckInReminderCalculator, PromoDeduplicator
│   ├── database/
│   │   ├── entity/                 # 9 张 Room Entity + BookingOrderWithDetails
│   │   ├── dao/                    # AirportDao, FeedSourceDao, PromoDealDao,
│   │   │                           # WatchedRouteDao, BookingDao, ExchangeRateDao
│   │   ├── DatabaseConverters.kt
│   │   └── UoDatabase.kt           # RoomDatabase (version = 1)
│   ├── preferences/                # UserPreferences, UserPreferencesStore, SecureKeyStore
│   ├── network/                    # ConditionalHttpClient, ExchangeRateApi, 查价/AI/动态 DTO
│   ├── parser/                     # HkExpressWebParser, BookingConfirmationTextParser,
│   │                               # BackupJsonSerializer, RssParser (M3), Ocr/AiParser (M3)
│   ├── notification/               # NotificationChannelManager, UoNotificationDispatcher,
│   │                               # ExactAlarmScheduler
│   └── di/                         # DatabaseModule, NetworkModule, RepositoryModule
├── data/
│   ├── source/                     # PromoSourceAdapter, HkExpressOfficialSourceAdapter,
│   │                               # FarePriceProvider 实现 (M2), FlightStatusProvider (M2)
│   └── repository/                 # AirportRepository, ExchangeRateRepository, PromoRepository,
│                                   # TripRepository, FareWatchRepository (M2)
├── worker/                         # PromoSyncWorker, FareWatchWorker (M2),
│                                   # AlarmReceiver, BootCompletedReceiver
├── service/                        # UoNotificationListenerService (M3)
└── ui/
    ├── theme/                      # Color.kt (#662D91/#FF6D00/#00A878), Type.kt, Theme.kt
    ├── navigation/                 # 底部 4 Tab 导航与二级路由
    ├── deals/                      # 优惠雷达列表、详情、导入弹窗
    ├── tracker/                    # 航线追踪、价格趋势图、LCC 总价计算器
    ├── trips/                      # 多人多程行程卡、录入/解析、年度统计
    └── settings/                   # 币种汇率、语言、源看板、API Key、备份、HyperOS 引导
```

---

## 4. Room 数据库设计（`UoDatabase` v1）

### 4.1 实体关系图

```mermaid
erDiagram
    airports {
        string iata PK
        string nameZhHans
        string nameZhHant
        string nameEn
        string region
        string timezone
        boolean supportsOnlineCheckIn
        string departureTerminalHint
    }

    feed_sources {
        long id PK
        string name
        string type
        string url
        boolean enabled
        int pollIntervalMinutes
        string etag
        string lastModified
        long lastSyncedAt
        string lastError
    }

    promo_deals {
        long id PK
        string contentHash UK
        long sourceId FK
        string platform
        string category
        string title
        string summary
        string promoCode
        string minPriceLabel
        string fareTierHint
        string routesJson
        long bookingStartAt
        long bookingEndAt
        string travelPeriodText
        string url
        boolean isBookmarked
        boolean isNotified
        boolean alarmScheduled
        long discoveredAt
        long lastSeenAt
    }

    watched_routes {
        long id PK
        string originIata FK
        string destinationIata FK
        string tripType
        boolean isFlexibleDates
        string departDateStart
        string departDateEnd
        string returnDateStart
        string returnDateEnd
        string preferredFareTier
        string preferredProvider
        int targetPriceAmount
        string targetCurrency
        int currentLowestPriceHkd
        int averagePriceHkd
        int historicalLowestPriceHkd
        string priceLevel
        boolean alertEnabled
        int pollIntervalHours
        long lastCheckedAt
        long createdAt
    }

    price_snapshots {
        long id PK
        long watchId FK
        string flightNumber
        string departureIso
        string arrivalIso
        int priceHkd
        string originalCurrency
        int originalAmount
        string fareTier
        string provider
        long capturedAt
    }

    booking_orders {
        long id PK
        string pnr
        string bookingChannel
        int totalPaidAmount
        string paidCurrency
        string notes
        long createdAt
    }

    flight_segments {
        long id PK
        long bookingId FK
        int segmentOrder
        string flightNumber
        string originIata FK
        string destinationIata FK
        long departureEpochMillis
        long arrivalEpochMillis
        string departureTerminal
        string arrivalTerminal
        boolean checkInReminderEnabled
    }

    passenger_allowances {
        long id PK
        long bookingId FK
        long segmentId
        string passengerName
        string fareTier
        boolean hasCabinBag
        int checkedBagKg
        string seatNumber
    }

    exchange_rates {
        string currencyCode PK
        double ratePerHkd
        long updatedAt
        string source
    }

    feed_sources ||--o{ promo_deals : "1:N"
    watched_routes ||--o{ price_snapshots : "1:N"
    booking_orders ||--|{ flight_segments : "1:N (CASCADE)"
    booking_orders ||--|{ passenger_allowances : "1:N (CASCADE)"
    airports ||--o{ watched_routes : "origin / dest"
    airports ||--o{ flight_segments : "origin / dest"
```

### 4.2 关键表设计说明

1. **航点预置表（`AirportEntity` / `assets/uo_airports.json`）**：
   - 预置香港快运主要航点网络（香港、日本、韩国、台湾、东南亚、中国内地），首次访问由 `AirportRepository` 惰性灌库。
   - 明确标记 `HKG` 的 `departureTerminalHint = "T2 · U区值机"`。
   - 明确标记 6 个**不支持网上值机**始发站：`PQC`（富国岛）、`NGB`（宁波）、`SYX`（三亚）、`CZX`（常州）、`WUX`（无锡）、`YIW`（义乌），`supportsOnlineCheckIn = false`。
2. **优惠情报与范围过滤（`PromoDealEntity`）**：
   - `contentHash` 唯一索引由 `PromoDeduplicator` 按标准化 URL/标题与预订起始日计算 SHA-256 生成，防止多源重复插入。
   - `category` 枚举（`FLASH_SALE` / `NEW_ROUTE` / `TRAVEL_ALERT` / `PARTNER_OTHER`）用于 UI 与通知默认过滤周边推广。
3. **规范化多人多程行程模型（`BookingOrderEntity` + `FlightSegmentEntity` + `PassengerAllowanceEntity`）**：
   - 相比扁平单表，三表关联结构原生支持「同一 6 位 PNR 下 2+ 名同行乘客、去程/回程/开口多航段、不同乘客或不同航段购买不同票价档位/托运行李/座位号」。
   - Room 关联 POJO `BookingOrderWithDetails`（`@Embedded order` + `@Relation segments` + `@Relation passengers`）供 UI 一次响应式查询渲染。
   - 级联删除（`ForeignKey.CASCADE`）确保删除订单时自动清理关联航段与乘客行李明细，并由 `TripRepository` 同步取消对应 `AlarmManager` 值机闹钟。
4. **汇率缓存表（`ExchangeRateEntity`）**：
   - 以 `1 HKD` 为基准存储 `CNY`、`HKD`、`MOP` 汇率（默认安全兜底：`1 HKD = 0.92 CNY = 1.03 MOP`）。
   - `ExchangeRateRepository` 每日自动从 `https://open.er-api.com/v6/latest/HKD` 更新，若用户在 `UserPreferences` 中设置了手动覆写汇率（`manualCnyPerHkd` / `manualMopPerHkd`），则优先使用手动值。
5. **前瞻兼容 M2**：`WatchedRouteEntity` 与 `PriceSnapshotEntity` 在 `UoDatabase` v1 中即完成建表，避免 Milestone 2 阶段引入复杂的破坏性数据库迁移。

---

## 5. 可插拔 Adapter 与核心领域契约

### 5.1 优惠源适配器（`PromoSourceAdapter`）

```kotlin
interface PromoSourceAdapter {
    fun supports(type: FeedSourceType): Boolean
    suspend fun fetch(source: FeedSourceEntity): PromoFetchResult
}
```

- **Milestone 1 实现**：`HkExpressOfficialSourceAdapter`，支持 `OFFICIAL_OFFERS_HK`、`/zh-cn/offers` (`OFFICIAL_OFFERS_CN`)、`/zh-hk/about-us/media-centre` (`OFFICIAL_MEDIA_HK`) 与首页重要出行通告 (`OFFICIAL_ALERTS`)；底层通过 `ConditionalHttpClient` 传递 `ETag`/`If-Modified-Since`，通过 `HkExpressWebParser` 优先遍历 Next.js `__NEXT_DATA__` 并回退 Jsoup DOM 语义提取，同时执行 `PromoCategory` 分类。
- **Milestone 3 实现**：`RssWebhookSourceAdapter`，支持标准 RSS 2.0 / Atom XML 与通用 JSON Webhook。
- **Phase 2 扩展点**：`CloudAggregatorSourceAdapter`，对接云端聚合接口，复用相同 `PromoRepository` 去重与通知流水线。

### 5.2 多源航班查价适配器（`FarePriceProvider`）与路由器（Milestone 2）

```kotlin
interface FarePriceProvider {
    val providerId: String
    val supportsFlexibleCalendar: Boolean
    val supportsRealtimeFixedDate: Boolean
    suspend fun queryFares(request: FareQueryRequest): Result<FareQueryResponse>
}
```

内置实现与路由规则：
- **实时源**：`SerpApiGoogleFlightsProvider`（250/月免费，`include_airlines=UO`，提取航班明细与 `price_insights`）、`SearchApiGoogleFlightsProvider`（100/月免费，兼容实时与日历）。
- **日历源**：`TravelpayoutsCalendarProvider`（免费缓存月度低价日历）。
- **扩展与兜底**：`CustomHttpJsonFareProvider`（自定义 HTTP JSON 端点与字段路径）、`DemoMockFareProvider`（内置演示数据）、手动快照录入（`MANUAL`）。
- **配额守卫**：每次真实 API 请求前校验 `UserPreferences` 中对应源的月度计数与预算上限（如 SerpApi 默认 220/250），触顶自动暂停后台轮询并提示用户。

### 5.3 混合智能解析流水线（`core/parser`）

1. **离线规则层（默认，M1/M3）**：
   - `BookingConfirmationTextParser`：从确认邮件/短信/微信消息提取 6 位 PNR（过滤 `HKEXPR`/`FLIGHT`/`RETURN` 等常见误匹配）、`UO\d{2,4}` 航班号、IATA 航段对、起降日期时间、票价档位、行李重量、实付金额与乘客姓名。
   - `SmartPromoTextParser`（M3）：从小红书/微信分享文本提取活动标题、航点、优惠码、开抢时间与价格标签。
2. **端侧离线 OCR 层（M3）**：Google ML Kit `text-recognition-chinese`，完全在设备端识别截图/活动海报文字。
3. **可选 AI 增强层（`AiPromoParser`，M3）**：当用户主动在设置页填入 **Gemini** 或 **OpenAI 兼容** API Key 与端点时，可在导入弹窗中按需点击「AI 智能提取」，以结构化 JSON 输出复杂海报字段。

### 5.4 核心领域计算器（纯 Kotlin，100% 单元测试覆盖）

- **`ExchangeRateConverter`**：任意金额在 `CNY` / `HKD` / `MOP` 间无损换算与格式化输出。
- **`LccTotalCostCalculator`**：输入基础裸票价、航段数、四档票价、额外托运行李、选座费及**可编辑税费预设**（默认香港离境税 HK$120 + 安检建设费 HK$155 + 目的地税费 HK$180），输出单项明细、三币种总价及四档横向比价结果。
- **`CheckInReminderCalculator`**：计算 T-48h 网上值机开启、T-24h 行李/T2 复查、T-75m 自助托运截止、T-60m 人工柜台截止、T-30m 登机口关闭；自动识别 HKG 始发（提示「香港国际机场二号客运大楼 T2 · U 区值机」）与 6 个不支持网上值机始发站（`PQC`/`NGB`/`SYX`/`CZX`/`WUX`/`YIW`）。
- **`TripAnalyticsSummary` 计算**：按年份统计总订单数、总航段数、换算至主币种的总花费与单航段均价、已打卡机场 IATA 频次。**明确不包含买后票价变动/后悔追踪逻辑**。

### 5.5 航班动态提供者（`FlightStatusProvider`，Milestone 2）

- 默认提供 **HK Express 官方航班动态深链**（Chrome Custom Tabs 一键直达）。
- 可选扩展 `AirLabsFlightStatusProvider` 与 `AeroDataBoxFlightStatusProvider`（用户自填 Key），在行程卡片中按需刷新实时延误、航站楼与登机口。

---

## 6. 后台调度、精确闹钟与 HyperOS / MIUI 可靠性

### 6.1 调度分工

| 组件 | 触发方式 | 职责 |
| :--- | :--- | :--- |
| `PromoSyncWorker` | `WorkManager` 周期任务（默认 60 分钟）+ 手动触发 | 轮询启用的官网/RSS 源，更新 `etag`/`lastModified`/`lastError`，去重入库并按高信噪比规则推送 |
| `FareWatchWorker`（M2） | `WorkManager` 周期任务（按监控任务间隔） | 按固定/弹性路由查价，写入快照，检查目标价 / ≥15% 跌幅 / 历史新低并推送告警 |
| `ExactAlarmScheduler` | `AlarmManager`（`SCHEDULE_EXACT_ALARM`，无权限降级 `setAndAllowWhileIdle`） | ① 用户手动点击「设闹钟」的闪促开抢闹钟（默认 T-15m 与 T-2m）；② 行程 T-48h 网上值机 / T-24h 行前核查闹钟 |
| `BootCompletedReceiver` | `BOOT_COMPLETED` & `MY_PACKAGE_REPLACED` | 设备重启或更新后调用 `goAsync()` 从 Room 重建全部未过期精确闹钟 |
| `UoNotificationListenerService`（M3） | 系统通知回调（默认关闭，用户显式授权） | 仅监听微信/小红书/HK Express App 包名，本地匹配关键词并**静默入库**；仅当命中关注航线或核心闪促词才发提醒 |

### 6.2 通知渠道分级（4 级）

1. `uo_flash_sale_alarm`（`IMPORTANCE_HIGH`）：用户手动设定的抢票精确闹钟（T-15m / T-2m）。
2. `uo_price_drop_alert`（`IMPORTANCE_HIGH`）：航线价格达目标价、较均价降 ≥15% 或创历史新低。
3. `uo_trip_checkin`（`IMPORTANCE_HIGH`）：起飞前 T-48h 网上值机与 T-24h 行李/T2 提示。
4. `uo_promo_feed`（`IMPORTANCE_DEFAULT`）：符合类别与航点偏好的新优惠情报。

### 6.3 小米 / 红米（HyperOS / MIUI）保活设计

设置页检测并展示设备保活状态清单，提供系统设置跳转：
- 自启动管理（MIUI/HyperOS `AutoStartManagementActivity` 兼容跳转与降级应用详情页）
- 电池优化白名单 / 省电策略「无限制」（`Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`）
- 精确闹钟权限（`Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` + `AlarmManager.canScheduleExactAlarms()` 状态检测）
- 通知权限（`POST_NOTIFICATIONS`）与可选通知使用权（`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`）

---

## 7. 安全、隐私与备份机制

- **密钥加密**：所有第三方可选 API Key（SerpApi / SearchApi.io / Travelpayouts / Gemini / OpenAI / AirLabs / AeroDataBox）均通过 `SecureKeyStore`（Android Keystore AES-256-GCM）加密存储于应用私有目录，绝不写入明文日志或普通备份文件。
- **隐私零上传**：PNR、乘客姓名、行程费用、通知栏匹配原文与 OCR 图片均仅在本地处理和存储（仅当用户主动点击可选 AI 解析时，才将当前单条待解析文本发送至用户自配的 AI 端点）。
- **JSON 备份规范（`BackupJsonSerializer`）**：包含 `schemaVersion`、`exportedAt`、`orders`（含嵌套 `segments` 与 `passengers`）、`feedSources`、`watchedRoutes`，明确**排除加密 API Key** 以防分享备份文件时泄露密钥。

---

## 8. 里程碑交付与测试策略

| 里程碑 | 交付重点 | 必过验证 |
| :--- | :--- | :--- |
| **Milestone 1** | 工程脚手架、9 表 Room DB、官网繁/简+媒体中心抓取与降噪过滤、优惠雷达（含手动开抢闹钟）、多人多程我的行程（行李防坑/HKG T2/T-48h 闹钟/日历同步/年度统计）、汇率与 JSON 备份、HyperOS 引导 | `assembleDebug` + `testDebugUnitTest`（计算器、官网 HTML Fixture、确认单解析、JSON 备份）→ 推送 `main` |
| **Milestone 2** | 多源查价适配器（SerpApi/SearchApi.io/Travelpayouts/Custom HTTP/Mock）、固定/弹性路由、配额守卫、价格曲线、可编辑税费 LCC 四档总价计算器、可选航班动态 API | `assembleDebug` + `testDebugUnitTest`（MockWebServer 多源解析、路由与配额熔断）→ 推送 `main` |
| **Milestone 3** | 自定义 RSS/Webhook 源、`ACTION_SEND` 分享接入、离线 ML Kit 中文 OCR、可选 Gemini/OpenAI 兼容 AI 解析、可选静默高信噪比通知栏监听 | `assembleDebug` + `testDebugUnitTest` + `lintDebug` → 推送 `main` |
| **Milestone 4（可选）** | `backend/` 轻量云端聚合与官方 Newsletter 邮件路由，Android 新增 `CloudAggregatorSourceAdapter` | 端云联调与回归测试 |
