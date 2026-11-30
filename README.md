<div align="center">

# Finora

*Every ringgit, quietly accounted for.*

[![Kotlin](https://img.shields.io/badge/Kotlin-Android-blue.svg)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack_Compose-Material3-green.svg)](https://developer.android.com/jetpack/compose)
[![AI Powered](https://img.shields.io/badge/AI-Google_Gemini-orange.svg)](https://ai.google.dev/)
[![Version](https://img.shields.io/badge/Version-v7.0.0-d4b475.svg)](./CHANGELOG_v7.0.md)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0+-brightgreen.svg)]()

**[English](#english)** &nbsp;·&nbsp; **[中文](#中文)**

</div>

<br>

<!--
Tip for adding screenshots without exposing personal data:
Open Settings -> About & Privacy -> tap the version number (v7.0.0) 5 times -> enter DEMO_ON
Take screenshots in Demo Mode, save them into docs/screenshots/, then replace the comment below:

<p align="center">
  <img src="docs/screenshots/home.png" width="24%" />
  <img src="docs/screenshots/insights.png" width="24%" />
  <img src="docs/screenshots/plan.png" width="24%" />
  <img src="docs/screenshots/ai_chat.png" width="24%" />
</p>
-->

---

<a name="english"></a>

## English

Finora is an Android personal finance tracker built around how everyday payments actually happen — bank transfers, e-wallets, DuitNow QR, and multi-currency card spend. Instead of forcing manual entry for every coffee or ride, it reads approved payment notifications locally, parses them via deterministic rules + Google Gemini, and records structured transactions automatically.

### Core Features

- **Automatic Notification Tracking (`NotificationListenerService`)**:
  - Three-stage pipeline: fast on-device template matching (`REGEX` for TNG eWallet, GrabPay, ShopeePay, Maybank MAE, CIMB OCTO, GXBank/Wise foreign currency) → Google Gemini extraction (`AI`) → Smart Inbox queue when offline or rate-limited.
  - Only reads notifications from apps you explicitly check in **Monitored Apps**. Sensitive OTP/TAC/login alerts and marketing pushes are filtered before leaving the device.
- **Finora AI Copilot**:
  - Multi-turn conversational assistant backed by local Room chat history (`chat_messages`) and live financial context (monthly budget, cashflow, accounts, categories).
  - Supports natural-language multi-item logging, correcting/undoing the latest entry, querying historical totals, and live-synced transaction cards that update immediately when edited.
- **Receipt OCR & Manual Entry**:
  - Snap a receipt or share an image from another app to extract merchant, itemized lines, SST/service tax, and rounding.
  - Built-in expression math input (`12+5*2`), automatic merchant-to-category inference, duplicate-entry detection within 5 minutes, and **Save as Draft** prompts if you close with unsaved input.
- **Multi-Currency & Reimbursable Claims**:
  - Tracks foreign currency payments (SGD, USD, CNY, THB, EUR, GBP, JPY, AUD, IDR) with original amounts preserved and automatic MYR conversion (cached 24h exchange rates + offline fallback).
  - Flag expenses as **Pending Claim** / **Settled** to keep reimbursable amounts separate and trackable.
- **Cumulative Wealth & Analytics**:
  - **Total Balance** carries over cumulative historical net worth across all accounts; monthly Income, Expense, and Net are shown clearly underneath alongside a Month-over-Month (MoM) trend badge.
  - Interactive category donut chart, 6-month spending trend, daily spend rhythm, top merchants leaderboard, and horizontal swipe gestures to switch months across tabs.
- **Export, Backup & Privacy**:
  - Local encrypted Room & preference backups (random-IV AES JSON + optional Google Drive encrypted ZIP sync with receipt images).
  - Custom month-range exports to **Excel-friendly CSV** (summary + category breakdown + itemized ledger) and **Financial Statement PDF** (`PdfDocument` multi-page A4 report).
  - Optional Biometric / Device Credential App Lock and transparent transaction source attribution (`REGEX`, `AI`, `OCR`, `CHAT`, `MANUAL`, `SUBSCRIPTION`).

### AI Model & Tech Stack

| Layer | Implementation |
|---|---|
| UI | Jetpack Compose · Dark-First Carbon/Platinum/Champagne Palette · Material 3 |
| Persistence | Room (`v12` with incremental migrations `9→10→11→12`) |
| AI Engine | Google Gemini (`gemini-3.5-flash-lite` default with `gemini-2.5-flash-lite` fallback) |
| Cloud & Sync | Google Drive `appDataFolder` API (encrypted ZIP) · Firebase |
| Exports & Security | Android `PdfDocument` · AES encryption (`EncryptionHelper`) · BiometricPrompt |
| Architecture | MVVM · Kotlin Coroutines · `StateFlow` |

### Release History

See full notes in [CHANGELOG_v7.0.md](./CHANGELOG_v7.0.md) or [GitHub Releases](https://github.com/Rueded/Finora/releases).

---

<a name="中文"></a>

## 中文

Finora 是一款以“无感自动记账”为核心的 Android 个人财务应用，覆盖银行通知、电子钱包、DuitNow QR 以及跨境多币种消费。你不需要每次消费后手动输入：应用只会在你明确勾选的 App 范围内本地读取付款通知，优先通过本地规则秒级提取，再结合 Google Gemini 完成结构化归类与入账。

### 核心功能

- **三层自动记账管道**：
  - 本地高速规则匹配（`REGEX`，覆盖 TNG、GrabPay、ShopeePay、Maybank MAE、CIMB OCTO 及 Wise 等多币种模板）→ Google Gemini 智能识别（`AI`）→ 离线或超额时自动进入 **Smart Inbox** 待确认队列，支持一键重试或确认入账。
  - 仅读取你在「监听 App 白名单」勾选的应用；验证码（OTP/TAC）、登录提醒和纯营销推送会在本地预先拦截。
- **Finora AI 对话助手**：
  - 对话记录持久化存储于本地 Room 数据库，支持结合多轮对话上下文与实时预算/账户快照进行追问。
  - 支持一句话记多笔（如 *“早饭 RM 12，Grab 18 via TNG”*）、口头修改或撤销最近一笔交易、查询历史消费统计；对话中显示的交易卡片支持点击实时编辑并同步刷新，或一键跳转定位到对应月份账本。
- **收据 OCR 与手动记账细节**：
  - 支持拍照、相册选图或从其他 App 分享截图提取商户、商品明细、税费和凑整。
  - 支持金额算式输入、商户自动推断分类、5 分钟内同商户同金额防重复提醒，以及退出未保存时弹窗询问**存为草稿（Save as Draft）**。
- **多币种自动换算与报销追踪**：
  - 原生支持 `MYR`、`SGD`、`USD`、`CNY`、`THB` 等多币种记账与通知识别，保留外币原金额并自动折算为 MYR（本地缓存 24 小时汇率 + 离线兜底）。
  - 支持将支出标记为 **待报销（Pending Claim）** / **已结算（Settled）**，首页提供一键筛选与快捷核销。
- **累计资产、月度统计与手势交互**：
  - 顶部 **总资产结余（Total Balance）** 跨月累计历史收支与账户初始余额，下方单独展示当月收入、支出、净额与月环比趋势徽章（MoM）。
  - 统计页包含 6 个月趋势图、交互式分类环形图、每日消费节奏与高频商户榜；明细/统计/预算三大主页面支持**左右滑动切换月份**。
- **财报导出、加密备份与隐私控制**：
  - 支持自选起始至结束月份（及全部历史）导出 **Excel 汇总报表（CSV）** 与 A4 多页排版 **财务报表（PDF）**。
  - 所有账单详情底部均会标注记录来源（AI / 规则匹配 / OCR / 对话 / 手动等），通知自动入账支持展开查看原始通知文本。
  - 支持加密本地 JSON 备份恢复、Google Drive 私有空间加密 ZIP 同步（含收据图片），以及可选的生物识别应用锁。

### 技术栈

| 模块 | 实现 |
|---|---|
| 界面 | Jetpack Compose · 深色碳墨 / 铂金 / 香槟金主题 · Material 3 |
| 本地数据库 | Room（版本 `12`，支持渐进式无损迁移 `9→10→11→12`） |
| AI 引擎 | Google Gemini（默认 `gemini-3.5-flash-lite`，支持自动回退 `gemini-2.5-flash-lite` 与自定义 Key/模型） |
| 云同步与服务 | Google Drive API（加密 ZIP）· Firebase |
| 报表与安全 | Android `PdfDocument` · AES 加密备份 · BiometricPrompt |
| 架构 | MVVM · Kotlin Coroutines · `StateFlow` |

### 更新日志

完整更新说明见 [CHANGELOG_v7.0.md](./CHANGELOG_v7.0.md) 或 [GitHub Releases](https://github.com/Rueded/Finora/releases)。

---

<div align="center">

*Built by 白开水.*

</div>
