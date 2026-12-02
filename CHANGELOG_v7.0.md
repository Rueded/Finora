# Finora v7.0.5 — Two-Device Sync, Privacy & Flagship Polish

### English
- **Two-Device Google Drive Sync**: Pull-Merge-Push backup logic prevents devices from overwriting each other, 30-day deletion tombstones keep deleted entries removed across phones, auto-syncs silently on resume, and receipt attachments upload incrementally with local orphan cleanup.
- **Privacy Shield & R8 Optimization**: Added `FLAG_SECURE` Privacy Screen toggle in Settings (blurs app switcher preview & blocks screenshots), enabled R8 minification & resource shrinking (Release APK reduced to `5.77 MB`), and added a daily local bill reminder notification for subscriptions due today or tomorrow.
- **AA Split, Insights & Draft UX**: Fixed Add Expense sheet closing when dismissing the soft keyboard, added AA split (`My Share` / `Paid Full + Claim`) & reimbursement income settlement, added 7-day upcoming bills strip in Plan, filter reset & haptics, plus Global Multi-Currency Net Worth and 6-Month Net Cashflow chart in Insights.

### 中文
- **双设备无感云同步**：上传前自动先拉取合并（Pull-Merge-Push），新增 30 天删除墓碑防止已删账单复活，切回前台自动静默同步，支持收据附件增量上传与孤儿缓存清理。
- **隐私安全与安装包瘦身**：设置新增「隐私防窥屏」（后台隐藏预览并禁止截屏），Release 开启 R8 代码混淆与资源压缩（APK 缩减至 `5.77 MB`），新增每日订阅扣款本地提醒通知。
- **AA 分账、净现金流与交互打磨**：修复收起键盘连带关闭记账弹窗的问题，支持 AA 多人分摊与报销回款一键入账，预算页增加未来 7 天待扣款卡片，统计页新增多币种总净资产折算与 6 个月净现金流柱状图。

---

# Finora v7.0.3 — VIP Server Edition & Forced Update

- **VIP is now server-side**: entitlements live in Firebase (`entitlements/<uid>/grants`) and are bound to the user's Google account. Reinstalling or switching phones restores VIP after signing in with the same Google account. A local cache can only be upgraded by the server, never downgraded, so existing VIP users keep their access.
- **Remote-configurable plans**: plans, prices (in sen), free daily AI quota and promo text are read from `app_config/vip`. Built-in defaults are unchanged (RM 9.90 / RM 89.90 / RM 199, 5 free AI requests per day), so prices can change without shipping a new APK.
- **Safer DuitNow payments**: every purchase creates a unique order (reference + a random 1-9 sen suffix). The receiver device grants VIP only when the amount and the payer name or order reference match a pending order. Raw notification text is no longer uploaded, and the old `global_payments` node is removed.
- **New VIP screen**: dynamic plan cards, order and payment sheet, Google account card, free-vs-VIP summary, and redeem via server-verified codes.
- **Forced update**: `app_updates/latest` supports `minVersionCode` and `force`. Builds below the minimum get a dialog that cannot be dismissed (only "Update now" or "Exit app"), and the requirement is cached so going offline does not unlock an old build. Versions up to 7.0.2 do not contain this check and cannot be forced remotely; the server-side rules protect against them instead.
- **Auto-sync between devices**: on every app start (and when returning to the app, at most once a minute) Finora silently pulls the Drive backup and adds any transactions, accounts, subscriptions and memories that are missing on this device. It only adds; it never deletes or overwrites settings, budgets or your API key. Backups are paused while a restore is running so stale data cannot overwrite the cloud copy. Note: an entry deleted on one device can come back from the other device's backup.
- **Fix**: swiping down the Add Expense sheet with unsaved input, then tapping "Keep Editing", left an invisible sheet blocking the home screen. The sheet now stays open until you choose Save Draft or Discard.
- **Fix**: an unescaped apostrophe in `values/strings.xml` broke resource merging.
- **Deploy**: new `firebase/database.rules.json`, `firebase/app_config_vip.json` and the "VIP server" and "Forced update" sections of `firebase/部署说明.md`. Version bumped to 7.0.3 (versionCode 28).
- **Known limits**: the free daily quota counter is local, and a rooted phone can still edit local VIP flags. A backend that proxies AI requests would close both.

---

# Finora v7.0.2 — Chat Query & Redeem Security

- **Finora AI queries**: category and keyword are now separate filters. "What did I spend on food?" returns only the Food category (previously Transport items leaked in because the raw chat message was searched and the model mixed category names with loose synonyms). Calibration entries are never returned.
- **Redeem codes are server-verified**: removed every hard-coded code (`白开水06260715`, `FREE30DAYS`, `EARLYBIRD30`) from the APK. Codes are hashed (SHA-256) and looked up in Firebase `redeem_codes/<hash>`; the plan lives on the server, each code can be claimed once, and clients cannot list codes. Generate codes with `tools/redeem-code-generator.html`; setup steps are in `firebase/部署说明.md`.
- **Developer tools**: VIP activation/reset in the hidden About dialog now exists only in debuggable builds (`VIP_ON` / `VIP_OFF`).
- **Backups**: user-supplied backup *files* no longer restore VIP state (they could be hand-crafted); VIP is restored only from the private Drive copy.

---

# Finora v7.0.1 — Demo & Calibration Fixes

- **Demo Mode is now a true sandbox**: accounts, subscriptions, pending notifications, AI chat history and AI reports are held in memory. Calibrating, dismissing, adding or deleting inside Demo Mode no longer reads or writes the real database (previously calibration silently did nothing in Demo Mode, and could alter a real account that shared a name such as `Cash`).
- **Demo balances**: opening balances are back-solved from the sample ledger so every demo account is positive (TNG eWallet used to go negative).
- **Pending Review → Dismiss / Confirm / Retry AI** now work in Demo Mode.
- **Demo AI budget**: AI Advisor reports use the active budget (RM 3,500 in Demo) instead of the real preference.
- **Balance calibration is auditable**: calibrating books a *Balance Adjustment* entry (`ADJUST`) in the ledger instead of silently rewriting the opening balance. It affects the account balance and Total Balance only — never income, expense, budget or stats. Delete the entry to undo. Included in the widget total, CSV and PDF exports.
- **Negative amounts**: fixed the duplicated sign (`-RM -100.00` → `-RM 100.00`) in account chips and every `FinoraAmountText`.

---

# Finora v7.0.0 — Release Notes / 更新日志

> Honest summary of all verified changes in v7.0.0 compared to v6.x.

---

## English

### UI & Brand Overhaul
- Replaced the purple-tinted Material palette with a dark-first carbon (`#09090B`), graphite (`#121215`), brushed platinum, muted steel, and champagne titanium theme (`FinoraCard`, `FinoraAmountText`, `FinoraSectionHeader`), unified across home tabs, sub-screens, and widgets.
- Redesigned the Finora brand monogram (adaptive vector foreground/background/monochrome + mipmap PNG densities) and applied the emblem to the About card, Biometric Lock screen, and Home Widget.
- Moved the balance privacy toggle (eye icon) from the top bar directly into the Total Balance card.
- Replaced the Language switch in Settings with a segmented `中文 | EN` selector, grouped AI Key/Model configuration into a clean dialog, upgraded AI Tone selection to a descriptive chooser, and hid the event-specific `Donutties` module from general users (still unlockable via About backdoor codes `DONUT_ON` / `LABS_ON`).
- Added a dismissible on-screen setup card on Home when Notification Listener access is not yet granted.

### AI & Notification Engine
- Switched the default Gemini model to `gemini-3.5-flash-lite` (with automatic fallback to `gemini-2.5-flash-lite`) for faster responses, and reduced receipt OCR image upload scaling to `896px` max dimension.
- Removed personal roleplay naming/phrases across AI prompts and bilingual UI strings; updated Finora AI to address users naturally across Analyst, Supportive, and Direct tones.
- Added **Smart Inbox** (`pending_notifications` table, DB v10) so notifications skipped during offline/timeout/quota limits are queued for retry or one-tap confirmation instead of lost or saved as `Unknown`.
- Fixed word-boundary OTP filtering, `EXTRA_BIG_TEXT` / `EXTRA_TEXT_LINES` preference, key-based deduplication, foreground service transparent icon, and `Pause → Resume` listener reliability using `requestRebind()` + `startForegroundService()`.
- Upgraded **Finora AI Chat**: persisted chat history in Room (`chat_messages`), added multi-turn conversation context + live financial snapshot awareness, multi-item logging in one message, `UPDATE_LAST` / `DELETE_LAST` voice/text corrections, live-updating attached expense cards, and a one-tap jump-to-month action.

### Accounting Logic, Exports & Quality of Life
- **Cumulative Total Balance**: Home Balance carries over all historical account balances, incomes, and expenses instead of calculating `monthIncome - monthExpense` alone; calibrating an account balance now books a visible *Balance Adjustment* ledger entry (type `ADJUST`) — see v7.0.1 notes below.
- **Multi-Currency Support & Claim Tracking (DB v11)**: Added `MYR`, `SGD`, `USD`, `CNY`, `THB`, `EUR`, `GBP`, `JPY`, `AUD`, `IDR` support in manual entry, AI parsing, chat, and regex templates with 24h cached conversion rates; added `Pending Claim` / `Settled` tracking and filter chips.
- **Transaction Attribution & Drafts (DB v12)**: Added subtle `recordSource` labels (`AI Extraction`, `Instant Rule`, `Receipt OCR`, `AI Chat`, `Manual Entry`, etc.) + expandable raw notification text in transaction details, duplicate detection within ±5 minutes, and **Save as Draft** prompts on closing unsaved manual entries.
- **Month Swipe & MoM Badge**: Added horizontal swipe gestures across Transactions, Stats, and Budget tabs to switch months, plus Month-over-Month spending delta badges.
- **Month-Range CSV & PDF Statement Export**: Added selectable `From Month → To Month` (or All Time) exports for structured Excel-ready CSV reports and multi-page A4 `PdfDocument` Financial Statements.
- **Demo Mode**: Added `DEMO_ON` / `DEMO_OFF` via the About version tap-x5 dialog so promotional screenshots can be captured using isolated in-memory sample data without touching real ledger data or Drive backups.
- **Security & Stability**: Upgraded `EncryptionHelper` with random-IV v2 AES encryption (backward compatible with legacy backups), added biometric app lock toggle, fixed cross-year `"yyyy-MM"` collision in `MonthlyTrend`, added Android home-screen widget, and auto-pruned old ignored logs.

---

## 中文

### 界面与品牌重做
- 彻底移除旧版紫色主题，全面切换为深色碳墨（`#09090B`）/ 石墨灰（`#121215`）/ 铂金 / 低饱和钢蓝 / 香槟金配色体系，并抽取统一组件库重构主界面、统计、预算、设置、子页面与组件。
- 重绘 Finora 品牌几何单字母徽标（支持自适应矢量图标、Android 13+ 单色主题图标与全密度 PNG 回退），并同步应用到关于页、应用锁屏和桌面小组件。
- 将右上角的“隐私隐藏眼睛”移至总资产（Total Balance）卡片标题旁，操作与上下文更直观。
- 设置页改版：语言设置从开关改为 `中文 | EN` 分段选择器；API Key 与模型改为弹窗配置并显示当前状态；AI 风格改为带说明卡片的选择弹窗；默认隐藏活动专用的 `Donutties` 入口（仍可通过关于页隐藏入口按需启用）。
- 当系统尚未授予通知读取权限时，首页自动展示可关闭的一键授权引导卡片。

### AI 与自动监听引擎升级
- 将默认 Gemini 模型调整为响应更快、性价比更高的 `gemini-3.5-flash-lite`（内置 `gemini-2.5-flash-lite` 自动回退），并将 OCR 小票上传缩略图尺寸压缩上限优化至 `896px` 以加快识别速度。
- 移除了所有硬编码的个人化称呼（“云糯 / 哥哥”），将 Finora AI 对话与月度报告提示词及双语界面文案全面标准化为自然、面向所有用户的专业财务助手。
- 新增 **Smart Inbox 待确认队列**（Room v10）：离线、超时或超额时不再丢单或写入 `Unknown`，支持保留后一键重试或补全。
- 修复敏感词边界误杀、优先读取 `EXTRA_BIG_TEXT` 防止通知被截断、按通知 Key 去重、修复前台通知透明图标，并通过 `requestRebind()` + `startForegroundService()` 加固了主界面“暂停后再恢复监听”的稳定性。
- **Finora AI 对话全面升级**：Room 持久化聊天记录（退出不再丢失）；结合多轮上下文与实时预算/账户快照进行追问；支持一句话记多笔、修改或删除最近一笔；对话中的交易卡片与数据库实时联动同步，支持点击修改或一键跳回对应月份账本。

### 记账逻辑、报表导出与实用细节
- **累计资产结余**：顶部总资产改由账户初始余额与全量历史收支累计得出，当月收支独立统计；校准余额改为直接调整账户 `initialBalance`，不再写入虚假调节流水。
- **多币种与报销追踪（Room v11）**：支持 `MYR`、`SGD`、`USD`、`CNY`、`THB` 等多币种手动录入、本地规则/AI/对话识别及 24 小时汇率缓存折算，并加入 **待报销 / 已结算** 标记与筛选。
- **来源标注、防重与草稿箱（Room v12）**：账单详情新增低调的记录来源标签（AI 解析 / 规则模板 / OCR / 对话 / 手动等）与原始通知文本折叠查看；5 分钟内同商户同金额触发防重复确认；未保存的新建手动账单关闭时会询问**是否存为草稿**并在下次自动恢复。
- **滑动切月与月环比**：流水、统计、预算页面支持左右滑动切换月份，并新增较上月支出的月环比（MoM）徽章。
- **自定义月份区间 Excel/CSV 与财报级 PDF 导出**：导出前可自选起始至结束月份（或全部历史），生成包含汇总 KPI 与分类明细的 CSV 表格及 A4 多页排版财务报表 PDF。
- **截图专用演示模式（Demo Mode）**：在关于页连续点击版本号 5 次并输入 `DEMO_ON`（或 `DEMO`）即可切换到内存级虚拟演示数据方便宣传与截图，完全不读写、不覆盖真实本地库与云端备份，输入 `DEMO_OFF` 或点击顶栏 `DEMO` 标签即可随时恢复真实账本。
- **安全与稳定性**：升级加密备份为随机 IV v2 格式（兼容旧版备份），新增生物识别应用锁开关，修复趋势图跨年同月碰撞，新增桌面快捷小组件，并自动清理 30 天 / 150 条以前的忽略日志。
