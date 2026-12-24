# UO雷达 / UO Radar — 香港快运（HK Express）优惠监控与行程助手 App

面向个人及亲友自用的原生 Android 应用（Kotlin + Jetpack Compose + Material 3），专为**香港快运航空（HK Express，IATA：`UO`）**高频出行场景设计：**零登录、离线优先、本地 Room 数据库 + JSON 一键备份**，支持纯本机开箱即用，也可按需连接自托管 **Cloudflare Workers Cloud Companion**（当前已迭代至 **v1.4.0 / Milestone 1–4 完整实现**）。

> **为什么需要 UO雷达？**
> 香港快运作为典型的低成本航空（LCC），票价分为 **Ultra Lite / Lite / Essential / Max** 四档且行李规则差异极大（如 `Ultra Lite` 与 `Essential` 均不含 7kg 登机箱，登机口补购费约 HK\$800），加之香港国际机场采用 **T2 二号客运大楼 · U 区** 值机、部分内地及东南亚航点不支持网上值机，以及抢票活动多分散在官网与社交平台。**UO雷达**将「官方优惠聚合 + 开抢双闹钟 + 含税四档算价 + 登机牌防坑管理」集于一身，全部数据仅存本机。

---

## 核心功能一览

> 下方按版本里程碑汇总已实现能力：**`v1.0.0`（M1 核心）** · **`v1.1.0`（M2 查价）** · **`v1.2.0`（M3 端侧智能）** · **`v1.3.0`（全量多语言与视觉打磨）** · **`v1.4.0`（M4 Cloud Companion）**。

### 1. 优惠雷达（Deals）
- **官方直采与严格降噪 `[v1.0.0]`**：自动礼貌抓取 HK Express 官网繁/简活动页（`/zh-hk/offers`、`/zh-cn/offers`）、媒体中心（`/zh-hk/about-us/media-centre`）与首页重要出行通告；**默认聚焦「机票闪促 + 新航线首航 + 重要运营通告」**，自动过滤 Klook / 酒店 / 保险 / 信用卡 / 接驳车船等周边推广（设置页可按需开启）。
- **手动录入与系统分享导入 `[v1.0.0]`**：支持 Android 系统分享（`ACTION_SEND`）以及应用内粘贴小红书/微信/官网文案，自动提取优惠价格、票价档位、优惠码与航点代码，一键存入本地雷达。
- **克制、高信噪比提醒 `[v1.0.0]`**：闪促开抢精确闹钟（默认 **T-15 分钟 + T-2 分钟**）由用户在活动卡片上**手动点击「设闹钟」**触发，并在设备重启后自动恢复（`BootCompletedReceiver`），绝不自动打扰。
- **多平台智能解析与端侧 OCR `[v1.2.0 / M3]`**：支持自定义 RSS / Atom / JSON Webhook 订阅源、端侧 **ML Kit 中文离线 OCR** 海报识别、可选用户自填 **Gemini / OpenAI 兼容 API Key** 智能解析以及可选静默通知栏监听。
- **云端 24 小时聚合同步 `[v1.4.0 / M4]`**：可按需接入自托管 Cloudflare Workers（`backend/`）的 `/v1/deals` 与 `/v1/sync` 接口，配合 `ETag` / `If-None-Match` 实现省流同步。

### 2. 航线追踪（Track）与廉航真实总价计算器
- **廉航真实总价计算器 `[v1.0.0]`**：内置 30+ HK Express 航点（[uo_airports.json](android/app/src/main/assets/uo_airports.json)），横向对比 **Ultra Lite（轻便飞）/ Lite（经济飞）/ Essential（随心飞）/ Max（无忧飞）** 四档落地总价，支持额外 20kg/32kg 托运、标准选座与 9 项可编辑机场税费/附加费微调，自动给出最省档位推荐并实时展示 **CNY / HKD / MOP** 三币种金额。
- **多源自动查价、趋势图与云端共享缓存 `[v1.1.0–v1.4.0]`**：支持 **SerpApi Google Flights**、**SearchApi.io**、**Travelpayouts Data API**、Custom HTTP JSON 与 Demo Mock 多源智能路由与月度配额保护；开启 **Cloud Companion 共享查价缓存** 后，`AUTO` 模式优先查询 `/v1/fares`，未命中或异常时无缝回退本机直连查价源。

### 3. 我的行程（Trips）
- **多人多程规范化管理与智能粘贴 `[v1.0.0 已上线]`**：支持手动录入及确认单全文离线正则解析；单个 6 位 PNR 订单支持绑定**多名乘客 + 往返/多段航班**，精确记录每位乘客各自的票价档位、登机箱权限、托运重量与座位号。
- **UO 专属行前防坑 `[v1.0.0 已上线]`**：
  - 按四档规则清晰提示尺寸与重量限额，针对 `Ultra Lite` 与 `Essential` 明确标红**不含机舱登机箱，登机口补购费约 HK\$800**。
  - **香港国际机场 T2 · U 区值机提示**（含自助托运截止 T-75m、人工柜台截止 T-60m、登机口关闭 T-30m）。
  - **起飞前 48 小时网上值机精确闹钟**：自动排除不支持网上值机的始发站（`PQC` 富国岛、`NGB` 宁波、`SYX` 三亚、`CZX` 常州、`WUX` 无锡、`YIW` 义乌）并转为机场柜台提示。
- **高效行前工具与年度统计 `[v1.0.0 已上线]`**：
  - 一键复制 PNR 并通过 Chrome Custom Tabs 直达 `mybooking.hkexpress.com` 管理预订与航班动态网页（后续 M2 可选接入 AirLabs / AeroDataBox 实时动态 API）。
  - 一键同步航班日程至手机系统日历（`CalendarContract`）。
  - **年度出行统计**：汇总年度/全部年份总花费、飞行航段数、均价及已打卡目的地（**刻意不做买后降价追踪**，买定离手不内耗）。

### 4. 多币种、多语言与本地备份（Settings）
- **币种与汇率 `[v1.0.0 已上线]`**：默认 **人民币（CNY）** 主显示，支持 **HKD / MOP** 一键切换；每日自动拉取并本地缓存 `open.er-api.com` 免费汇率（含离线兜底值），并支持在设置页**手动覆写固定汇率**。
- **应用语言与桌面名称 `[v1.0.0 已上线]`**：Android 系统应用名随系统语言自动显示 **UO雷达**（简）/ **UO雷達**（繁）/ **UO Radar**（英）；设置页支持切换语言偏好（注：v1.0.0 部分 Compose 界面文案仍以简体中文为主，完整多语言资源化将在后续迭代补齐）。
- **纯本地隐私与备份 `[v1.0.0 已上线]`**：PNR、乘客信息、API Key（Android Keystore AES-256-GCM 加密）全部仅保存在本地；支持版本化 **JSON 一键导出/导入备份**（合并导入 / 覆盖恢复）。

---

## 技术栈与仓库结构

- **Android 工程**：Kotlin `2.1.10` · Gradle `8.11.1` · AGP `8.7.3` · KSP `2.1.10-1.0.30` · `minSdk 26` / `compileSdk 35` / `targetSdk 35`
- **UI & 架构**：Jetpack Compose (BOM `2025.02.00`) · Material 3 · Navigation Compose · Clean Architecture + MVVM · Hilt `2.55`
- **本地与网络**：Room `2.6.1` (9 张规范化实体表) · DataStore `1.1.2` · WorkManager `2.10.0` · OkHttp `4.12.0` · Retrofit `2.11.0` · Kotlinx Serialization `1.7.3` · Jsoup `1.18.3` · Google ML Kit Chinese OCR

```text
uo-fare-tracker/
├── .gitignore
├── README.md
├── docs/
│   └── architecture.md        # 详细架构设计、Room 表结构、Adapter 契约与路线图
├── backend/                   # Cloudflare Workers Cloud Companion（v1.4.0 / M4）
│   └── README.md              # Cloud Companion 部署、D1/KV/Cron 与 API 说明
└── android/                   # Android Studio 工程根目录
    ├── gradlew / gradlew.bat
    ├── settings.gradle.kts    # 已内置 Google Maven Central 镜像优先策略
    ├── gradle/libs.versions.toml
    └── app/src/
        ├── main/              # 核心源码、uo_airports.json、简/繁/英多语言资源
        └── test/              # 单元测试与 HTML / JSON / 确认单 Fixture
```

详细架构与数据库设计请查阅 [docs/architecture.md](docs/architecture.md)，Cloud Companion 部署说明请查阅 [backend/README.md](backend/README.md)。

---

## 里程碑规划（Milestones）

- **Milestone 1（核心 MVP · ✅ `v1.0.0`）**：Android 工程脚手架、9 表 Room 数据库、HK Express 官网繁/简与媒体中心抓取、优惠雷达（含严格范围过滤、`ACTION_SEND` 分享/文本解析录入与手动开抢闹钟）、可编辑税费 LCC 四档总价对比计算器、多人多程我的行程（行李防坑 / T2 U 区 / T-48h 闹钟 / 日历同步 / 年度统计）、CNY/HKD/MOP 汇率与 JSON 备份、Android Keystore API Key 加密配置区。
- **Milestone 2（多源价格追踪 · ✅ `v1.1.0`）**：SerpApi / SearchApi.io / Travelpayouts / Custom HTTP / Demo Mock 多源适配器与固定/弹性日期智能路由、月度配额保护、价格趋势折线图。
- **Milestone 3（多平台闭环与端侧智能 · ✅ `v1.2.0` / `v1.3.0`）**：自定义 RSS / Webhook 源、端侧 ML Kit 海报/确认单离线 OCR、可选 Gemini / OpenAI 兼容 AI 解析、可选静默高信噪比通知栏监听，以及简/繁/英全量多语言资源化。
- **Milestone 4（Cloud Companion · ✅ `v1.4.0`）**：基于 Cloudflare Workers 的轻量云端伴侣（[backend/README.md](backend/README.md)），提供 `/v1/deals`（24h 优惠聚合 + ETag）、`/v1/sync`（远端抓取触发）与 `/v1/fares`（共享查价缓存代理），Android 端在设置页支持 AES-GCM 加密配置、连接测试与 `AUTO` 查价云端优先回退。

---

## 下载安装与本地构建指南

### 方式一：直接下载发行版安装包（推荐）

前往本仓库 **[GitHub Releases](https://github.com/Kelvin-Yuu/uo-fare-tracker/releases)** 下载最新版 **`UO-Radar-v1.0.0.apk`**（约 `2.9 MB`，已开启 R8 混淆与资源压缩并附带正式签名，支持 Android 8.0+ / `arm64-v8a` 等全架构），传送至手机直接点击安装即可。

### 方式二：源码编译（Windows `D:\workspace` + Android Studio）

### 环境准备
1. **Git**：安装 Git for Windows。
2. **JDK**：安装 JDK 17 或 JDK 21（Android Studio 自带 JetBrains Runtime 亦可）。
3. **Android Studio**：建议安装 **Android Studio Ladybug (2024.2) 或更新版本**，在 SDK Manager 中勾选安装 **Android SDK Platform 35** 与 **Build-Tools 35.0.0**。

### 1. 拉取代码到 `D:\workspace`

打开 Windows PowerShell 或命令提示符：

```powershell
# 首次克隆
mkdir D:\workspace -Force
cd D:\workspace
git clone https://github.com/Kelvin-Yuu/uo-fare-tracker.git
cd D:\workspace\uo-fare-tracker

# 后续同步最新里程碑代码
cd D:\workspace\uo-fare-tracker
git pull origin main
```

### 2. 使用 Android Studio 打开并运行

1. 打开 Android Studio，选择 **Open**，定位到 **`D:\workspace\uo-fare-tracker\android`**（注意打开的是 `android` 子目录）。
2. 等待 Gradle Sync 完成（`settings.gradle.kts` 已优先配置 Google Maven Central 镜像，大幅减少依赖拉取限流问题）。
3. 连接小米/红米手机（开启 USB 调试）或启动 Android 模拟器（API 26+），点击顶部 **Run (`app`)** 即可直接安装运行。

### 3. 命令行编译 Debug APK 与运行单元测试

在 **Windows PowerShell** 中执行：

```powershell
cd D:\workspace\uo-fare-tracker\android

# 运行全部单元测试
.\gradlew.bat testDebugUnitTest

# 打包 Debug APK
.\gradlew.bat assembleDebug
```

在 **Linux / macOS** 中执行：

```bash
cd android
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

构建成功后，安装包位于：
`android\app\build\outputs\apk\debug\app-debug.apk`

可通过 `adb install -r android\app\build\outputs\apk\debug\app-debug.apk` 安装到手机，或直接发送给亲友侧载安装。

---

## 小米 / 红米（HyperOS / MIUI）保活与提醒配置指南

HyperOS / MIUI 默认后台省电策略较严格，为确保**后台定时抓优惠/查价、开抢精确闹钟（T-15m/T-2m）、起飞前 T-48h 值机提醒**以及可选的**通知栏捕获**稳定生效，建议安装后按 App 内「设置 → 小米/红米保活引导」完成以下配置：

1. **允许自启动**：`设置 → 应用设置 → 授权管理 → 自启动管理 → 开启「UO雷达」`（确保手机重启后 `BootCompletedReceiver` 自动恢复已设定的抢票/值机闹钟）。
2. **省电策略设为无限制**：长按桌面图标 → `应用信息 → 省电策略 → 选择「无限制」`（防止 `WorkManager` 后台同步被系统冻结）。
3. **开启精确闹钟权限**：`应用信息 → 权限管理 → 闹钟和提醒 → 允许`（Android 12+ 精确响铃必备）。
4. **开启通知与悬浮/锁屏展示**：`应用信息 → 通知管理 → 开启允许通知`，并确保 `抢票开售闹钟`、`目标价降价提醒`、`行程值机与行李提醒` 三个渠道允许响铃、震动与锁屏显示。
5. **（可选）开启通知使用权**：仅当你希望在后续版本自动本地捕获微信/小红书/HK Express App 的优惠推送时，在 `设置 → 隐私保护 → 特殊权限设置 → 通知使用权` 中勾选本应用。所有匹配均在本地执行、静默入库，不上传任何通知内容。
6. **（推荐）后台卡片加锁**：打开多任务视图，长按「UO雷达」卡片并点击锁形图标，防止一键清理内存时终止后台服务。

---

## 可选 API Key 配置说明

本应用**不填任何 API Key 即可正常使用** `v1.0.0` 已上线的官网优惠监控、LCC 总价计算器、多人多程行程管理与 JSON 备份恢复能力。如需为后续 M2/M3 自动化能力提前配置密钥，可在应用内「采集与设置」页填入（使用 Android Keystore AES-256-GCM 本地加密保存）：

| 能力 | 可选服务 | 免费额度 / 用途 |
| :--- | :--- | :--- |
| 固定日期自动查价 | **SerpApi** (Google Flights) | 约 250 次/月免费，支持 `UO` 航司筛选与 `price_insights` |
| 实时 / 日历查价 | **SearchApi.io** (Google Flights) | 约 100 次/月免费，补充实时与日历查询 |
| 弹性日期低价日历 | **Travelpayouts Data API** | 免费缓存月度低价矩阵，适合看整月便宜日期 |
| 复杂海报 AI 解析 | **Gemini API** 或 **OpenAI 兼容接口** | 仅在离线正则/OCR 解析复杂小红书/微信图文不够准确时按需调用 |
| 实时航班动态 | **AirLabs** / **AeroDataBox** | 可选替代官网动态网页，直接在行程卡内查询延误与登机口 |

---

## 隐私与合规声明

- **纯本地数据**：所有 PNR、乘客信息、追踪任务、本地通知匹配结果、OCR 截图与加密 API Key 仅存储在你的设备本地，不接入任何第三方统计 SDK，无开发者服务器收集数据。
- **合规采集**：绝不采用绕过验证码/WAF 或逆向私有协议等手段；对公开官网页面遵守 `ETag` / `Last-Modified` 条件请求与礼貌轮询间隔。
