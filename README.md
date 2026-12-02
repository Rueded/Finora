<div align="center">

<img src="docs/assets/banner.png" alt="Finora — Every ringgit, quietly accounted for." width="100%" />

<br/>

[![Version](https://img.shields.io/badge/version-7.0.5-C69D52?style=for-the-badge&labelColor=121215)](./CHANGELOG_v7.0.md)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=121215)](#getting-started)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=121215)](https://kotlinlang.org/)
[![Gemini](https://img.shields.io/badge/AI-Gemini-8E75FF?style=for-the-badge&logo=googlegemini&logoColor=white&labelColor=121215)](https://ai.google.dev/)
[![Privacy](https://img.shields.io/badge/on--device-first-D5D9E2?style=for-the-badge&labelColor=121215)](#privacy--security)

**[English](#english)** &nbsp;·&nbsp; **[中文](#中文)**

</div>

---

<a name="english"></a>

## Overview

**Finora** is an Android personal-finance tracker designed around how money actually moves in Malaysia — bank transfers, e-wallets, DuitNow QR and multi-currency card spend. Instead of asking you to type in every coffee or ride, Finora reads the payment notifications you approve, parses them **on-device first**, falls back to Google Gemini only when needed, and files a clean, categorised transaction for you.

> No spreadsheets. No end-of-month guesswork. Just a ledger that keeps itself.

<br/>

<div align="center">
  <img src="docs/screenshots/home.jpg" width="19%" alt="Home" />
  <img src="docs/screenshots/stats.jpg" width="19%" alt="Statistics" />
  <img src="docs/screenshots/stats_breakdown.jpg" width="19%" alt="Breakdown" />
  <img src="docs/screenshots/budget.jpg" width="19%" alt="Budget" />
  <img src="docs/screenshots/chat.jpg" width="19%" alt="Finora AI" />
  <br/>
  <sub>Home · Statistics · Breakdown · Budget · Finora AI — captured in Demo Mode, no real data.</sub>
  <br/><br/>
  <img src="docs/screenshots/chat_cards.jpg" width="26%" alt="Finora AI with live transaction cards" />
  <br/>
  <sub>Ask in plain language — matching transactions come back as live, editable cards.</sub>
</div>

<br/>

## Highlights

| | |
|---|---|
| **Zero-effort capture** | Three-stage pipeline — instant on-device templates → Gemini extraction → **Smart Inbox** for anything offline or rate-limited. |
| **Finora AI** | Conversational copilot with persistent history. *"Breakfast RM 12, Grab 18 via TNG"* becomes two correctly categorised entries. |
| **Receipt OCR** | Snap or share a receipt: merchant, itemised lines, SST / service tax and rounding are extracted for you. |
| **Multi-currency** | SGD, USD, CNY, THB, EUR, GBP, JPY, AUD, IDR — original amount kept, MYR converted automatically. |
| **Reimbursable claims** | Mark expenses *Pending Claim* / *Settled* and track what you're owed at a glance. |
| **Real net worth** | Total Balance carries every account forward; monthly income, expense, net and MoM trend sit right beneath. |
| **Private by design** | Encrypted backups, biometric lock, OTP / TAC filtering, and a whitelist of monitored apps. |

## How it works

```mermaid
flowchart LR
    A[Payment notification] --> B{Monitored app?}
    B -- no --> X[Ignored]
    B -- yes --> C[OTP / marketing filter]
    C --> D{Local template match}
    D -- hit --> L[(Ledger · REGEX)]
    D -- miss --> E{Gemini available?}
    E -- yes --> M[(Ledger · AI)]
    E -- offline / quota --> S[Smart Inbox]
    S -- confirm or retry --> L
```

Every transaction records its **source** (`REGEX`, `AI`, `OCR`, `CHAT`, `MANUAL`, `SUBSCRIPTION`), so you always know how it got there — and can expand the original notification text.

## Feature details

<details>
<summary><b>Automatic tracking</b></summary>

- Local template matching for TNG eWallet, GrabPay, ShopeePay, Maybank MAE, CIMB OCTO, GXBank and Wise (foreign currency).
- Reads **only** apps you tick in *Monitored Apps*. OTP / TAC / login alerts and marketing pushes are dropped before anything leaves the device.
- **Smart Inbox** (`pending_notifications`) queues notifications that could not be parsed, with *Confirm*, *Retry AI* and *Dismiss* actions.
</details>

<details>
<summary><b>Finora AI copilot</b></summary>

- Multi-turn context from local Room chat history plus a live snapshot of budget, cashflow, accounts and categories.
- Multi-item logging, `UPDATE_LAST` / `DELETE_LAST` corrections, historical queries, and transaction cards that update live when edited.
- Bring your own Gemini key and model, or use the built-in defaults.
</details>

<details>
<summary><b>Manual entry & receipts</b></summary>

- Expression input (`12+5*2`), automatic merchant → category inference, duplicate detection within ±5 minutes.
- **Save as Draft** if you close with unsaved input.
</details>

<details>
<summary><b>Accounts & balance calibration</b></summary>

- Any number of accounts (Cash is built in). Transfers between accounts never count as spending.
- **Calibrate Balance** books a visible *Balance Adjustment* entry for the difference — your balance matches reality, the correction is auditable in the ledger, and it is **never** counted as income or expense in stats or budgets. Delete the entry to undo it.
</details>

<details>
<summary><b>Analytics & export</b></summary>

- Category donut, 6-month trend, daily rhythm, top merchants, and swipe-to-change-month across tabs.
- Monthly budget plus per-category budgets, with subscription-aware *Reserved* and *Daily Safe* figures.
- Export any month range to **Excel-friendly CSV** or a multi-page A4 **Financial Statement PDF**.
</details>

<details>
<summary><b>Demo Mode</b></summary>

A fully isolated sandbox for screenshots and walkthroughs — accounts, subscriptions, pending items, AI chat and reports all live in memory and **never touch your real ledger or Drive backup**.

*Settings → About & Privacy → tap the version number 5× → enter* `DEMO_ON` *(and* `DEMO_OFF` *to leave).*
</details>

## Tech stack

| Layer | Implementation |
|---|---|
| UI | Jetpack Compose · Material 3 · dark-first Carbon / Platinum / Champagne palette |
| Persistence | Room `v12` with incremental migrations `9 → 10 → 11 → 12` |
| AI | Google Gemini — `gemini-3.5-flash-lite` default, `gemini-2.5-flash-lite` fallback, custom key / model supported |
| Sync | Google Drive `appDataFolder` (encrypted ZIP) · Firebase |
| Security & export | AES (`EncryptionHelper`, random-IV v2) · BiometricPrompt · Android `PdfDocument` |
| Architecture | MVVM · Kotlin Coroutines · `StateFlow` |

## Getting started

```bash
git clone https://github.com/Rueded/Finora.git
cd Finora
./gradlew assembleDebug        # APK → app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # unit tests
```

Requires Android Studio (latest stable) and JDK 17. On first launch, grant **Notification Access** and choose the apps to monitor.

## Privacy & security

- Notification parsing is local-first; only text that needs AI is sent to Gemini, after OTP / marketing filtering.
- Backups are AES-encrypted; Drive sync uses the private `appDataFolder` of your own account.
- Optional biometric / device-credential app lock and a one-tap balance-hide toggle.

## Changelog

Full notes in [CHANGELOG_v7.0.md](./CHANGELOG_v7.0.md) or [GitHub Releases](https://github.com/Rueded/Finora/releases).

---

<a name="中文"></a>

## 简介

**Finora** 是一款以「无感自动记账」为核心的 Android 个人财务应用，专为马来西亚的支付场景打造：银行转账、电子钱包、DuitNow QR 与跨境多币种消费。你不必每喝一杯咖啡都手动录入——Finora 只读取你授权的 App 通知，**优先在本机用规则秒级解析**，必要时才交给 Google Gemini，然后自动生成分类清晰的账目。

> 没有表格，没有月底对账的焦虑，账本自己会长大。

<div align="center">
  <img src="docs/screenshots/home.jpg" width="19%" alt="首页" />
  <img src="docs/screenshots/stats.jpg" width="19%" alt="统计" />
  <img src="docs/screenshots/stats_breakdown.jpg" width="19%" alt="分类明细" />
  <img src="docs/screenshots/budget.jpg" width="19%" alt="预算" />
  <img src="docs/screenshots/chat.jpg" width="19%" alt="Finora AI" />
  <br/>
  <sub>首页 · 统计 · 分类明细 · 预算 · Finora AI（演示模式截图，不含真实数据）</sub>
</div>

## 核心亮点

| | |
|---|---|
| **无感记账** | 三层管道：本地模板（`REGEX`）→ Gemini 识别（`AI`）→ 离线/超额时进入 **Smart Inbox** 待确认队列。 |
| **Finora AI 助手** | 多轮对话、记录持久化。一句 *「早饭 RM 12，Grab 18 via TNG」* 自动拆成两笔并归类。 |
| **收据 OCR** | 拍照或分享截图，自动提取商户、商品明细、税费与凑整。 |
| **多币种** | 支持 SGD、USD、CNY、THB 等，保留原币种金额并自动折算 MYR（24 小时汇率缓存 + 离线兜底）。 |
| **报销追踪** | 一键标记 *待报销 / 已结算*，应收款一目了然。 |
| **累计总资产** | 总资产跨月累计所有账户余额；当月收入、支出、净额与月环比紧随其下。 |
| **隐私优先** | 加密备份、生物识别锁、验证码/营销通知本地拦截、监听 App 白名单。 |

## 功能详情

- **自动记账**：本地规则覆盖 TNG、GrabPay、ShopeePay、Maybank MAE、CIMB OCTO、GXBank 与 Wise；仅读取白名单 App；OTP/TAC/登录提醒在本地预先过滤。
- **Finora AI**：结合本地对话历史与实时预算/账户快照；支持一句话记多笔、口头修改/撤销上一笔、历史消费查询；对话中的账单卡片可实时编辑。
- **手动记账**：金额算式（`12+5*2`）、商户自动分类、5 分钟内重复提醒、未保存退出时**存为草稿**。
- **账户与余额校准**：支持多账户（内置现金）；转账不计入支出。**校准余额**会生成一条可见的「手动余额校准」记录来补差额——余额与实际一致、账目可追溯，且**不会**计入收入/支出统计与预算；删除该记录即可撤销。
- **统计与导出**：分类环形图、6 个月趋势、每日节奏、高频商户榜；左右滑动切换月份；可导出任意月份范围的 **CSV** 与 A4 **财务报表 PDF**。
- **演示模式（Demo Mode）**：完全隔离的沙盒——账户、订阅、待确认通知、AI 对话与报告均只存在内存中，**不会触碰真实账本与云端备份**。开启方式：*设置 → 关于与隐私 → 连点版本号 5 次 → 输入* `DEMO_ON`（`DEMO_OFF` 退出）。

## 技术栈

| 模块 | 实现 |
|---|---|
| 界面 | Jetpack Compose · Material 3 · 深色碳墨 / 铂金 / 香槟金主题 |
| 数据库 | Room `v12`，渐进式迁移 `9→10→11→12` |
| AI | Google Gemini（默认 `gemini-3.5-flash-lite`，自动回退 `gemini-2.5-flash-lite`，支持自定义 Key/模型） |
| 同步 | Google Drive `appDataFolder`（加密 ZIP）· Firebase |
| 安全与导出 | AES 加密（`EncryptionHelper`）· BiometricPrompt · Android `PdfDocument` |
| 架构 | MVVM · Kotlin Coroutines · `StateFlow` |

## 快速开始

```bash
git clone https://github.com/Rueded/Finora.git
cd Finora
./gradlew assembleDebug        # APK 位于 app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # 运行单元测试
```

需要最新稳定版 Android Studio 与 JDK 17。首次启动请授予「通知使用权」并勾选要监听的 App。

## 更新日志

完整说明见 [CHANGELOG_v7.0.md](./CHANGELOG_v7.0.md) 或 [GitHub Releases](https://github.com/Rueded/Finora/releases)。

---

<div align="center">

<img src="docs/assets/logo.png" width="56" alt="Finora" />

<sub>Built with care by <b>白开水</b> · Released under <a href="./LICENSE">GPL-3.0</a></sub>

</div>
