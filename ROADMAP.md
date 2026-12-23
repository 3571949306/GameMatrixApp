# GameMatrixApp 工程审计与分阶段演进路线图（Roadmap）

> 审计基准：`main` 分支 `157ce73`（2026-09-26），当前 `version.properties` 为 `versionCode=713` / `versionName=1.4.2-optimized`；审计日期：2026-12-23。

---

## 北极星双目标（2026-12-23 确立）

1. **UI 极致瘦身与高可定制化**：移除/默认关闭非必要冗余 UI（首当其冲为**个人中心**与**每日精选**及周边统计/横幅挂件），把首页还原为干净、可自由开关与排序的「游戏与工具启动器」。
2. **逐款重做全部非保留游戏（一次一款、精品标准）**：保留 **五子棋（`gomoku`）**、**中国象棋（`chinesechess`）**、**围棋（`go`）** 不动；其余 **24 款游戏**按队列逐个重构，拒绝敷衍绘图与弱智 AI，追求高完成度视觉、手感反馈与真正有挑战性的玩法/AI。

---

## 一、UI 瘦身与可定制化实测清单

仓库目前已将大量首页与个人中心挂件纳入 `BuildConfig` 开关和布局区块，**非常利于通过小 PR 安全做减法**：

| 待精简模块 | 精确位置与现状 | 首轮瘦身动作（PR 1.x） |
| :--- | :--- | :--- |
| **个人中心（`ProfileFragment`）** | `app/src/main/kotlin/com/gamecenter/app/ProfileFragment.kt`（282 行）<br>`app/src/main/res/layout/fragment_profile.xml`<br>`app/src/main/kotlin/com/gamecenter/app/navigation/BottomNavigationCatalog.kt:146`<br>`app/build.gradle:455`（`PROFILE_FRAGMENT = true`） | 默认关闭底部导航「个人中心」Tab（`PROFILE_FRAGMENT = false`），将其中的「设置」「模块商店」「备份」收口至首页右上角精简菜单，不再占用独立主 Tab |
| **今日精选（L2 Featured）** | `app/src/main/java/com/gamecenter/app/GamesFragment.java:535-585`<br>`app/src/main/res/layout/fragment_games.xml:357-364`（`card_today_featured_include`） | 从首页默认布局移除/隐藏，停止无意义的每日随机算法推荐 |
| **每日挑战 + 连胜概览卡片** | `app/src/main/java/com/gamecenter/app/GamesFragment.java:406-409, 977-1056`<br>`app/src/main/res/layout/fragment_games.xml:332-378`（`daily_cards_section`）<br>`app/build.gradle:453, 456`（`DAILY_CHECKIN`、`HOME_DAILY_CARDS` 均为 `true`） | 默认设为 `false` 并隐藏卡片容器，去掉首页强打扰的签到/连胜压力 |
| **首页其他高频膨胀挂件** | `fragment_games.xml`：<br>• `quick_stats_section`（`HOME_QUICK_STATS_BAR`, `app/build.gradle:492`）<br>• `playtime_reminder_section`（`HOME_PLAYTIME_REMINDER`, `:503`）<br>• `resume_game_section`（`HOME_RESUME_GAME_CARD`, `:508`）<br>• `hero_banner_section`（`HOME_HERO_BANNER`, `:480`）<br>• `recent_achievement_section`（`ACHIEVEMENT_RECENT_UNLOCKED_BANNER`, `:510`） | 首页默认仅保留：**精简顶栏（搜索 + 设置）+ 分类筛选 + 游戏网格 + 最近游玩（可选）**；其余区块默认隐藏，并在设置中提供轻量「首页模块开关」供用户自主勾选 |
| **底部导航自定义能力升级** | `app/src/main/kotlin/com/gamecenter/app/navigation/BottomNavigationPreferences.kt`<br>`app/src/main/java/com/gamecenter/app/settings/BottomNavigationSettingsActivity.kt` | 基于现有排序/隐藏能力，补齐「首页布局密度（2/3/4 列）」「是否显示工具箱/最近游玩/随机按钮（`fab_random_game`）」偏好开关 |

---

## 二、全量游戏重做队列（共 24 款，排除五子棋 / 中国象棋 / 围棋）

`module-store/feature/games/games/` 下共有 **28 个模块**（含大厅 `hall`）：
- **保留不动（3 款）**：`gomoku`（五子棋，3,222 行）、`chinesechess`（中国象棋，6,999 行）、`go`（围棋，2,588 行）。
- **辅助入口（1 个）**：`hall`（游戏大厅模块，1,088 行）。
- **待逐款重做（24 款）**，按代码规模与现状分 4 批：

### 第 1 批：首选标杆 & 棋牌/经典核心（优先重做）
| 顺位 | 模块 | 代码规模 / 测试 | 现状与重做方向 |
| :---: | :--- | :---: | :--- |
| **#1** | **`checkers`（西洋跳棋）** | 4 文件 / 1,079 行 / 0 单测 | **推荐首款重做**：`CheckersGame.java` 与 `app/` 内旧副本双轨分叉、AI `depth=4` 受 20,000 节点硬上限限制；适合快速完成单模块收敛、质感棋盘动画与真正有深度的 α-β + 置换表强 AI + 完整单测 |
| **#2** | `minesweeper`（扫雷） | 4 文件 / 877 行 / 2 单测 | 升级无猜可解局面生成器、丝滑双击和弦、触觉反馈与多主题质感 |
| **#3** | `tetris`（俄罗斯方块） | 5 文件 / 2,375 行 / 8 单测 | 强化 SRS 踢墙、DAS/ARR 操控手感、鬼影落点、特效与音效打击感 |
| **#4** | `game2048`（2048） | 4 文件 / 650 行 / 1 单测 | 重构丝滑合并动画、撤销、挑战模式与现代视觉皮肤 |
| **#5** | `snake`（贪吃蛇） | 4 文件 / 729 行 / 2 单测 | 升级平滑插值蛇身、连吃/障碍关卡、手势+方向盘双控手感 |

### 第 2 批：高潜益智与策略（单机耐玩度担当）
- `sudoku`（数独，3,297 行 / 1 单测）：分级难度生成、候选数智能提示、错误高亮与每日挑战重构。
- `sokoban`（推箱子，3,213 行 / 2 单测）：打磨视觉主题、路径寻路点击直达、撤销与关卡精选。
- `klotski`（华容道，2,121 行 / 4 单测）：重做木纹/玉石触感滑块、步数提示器与经典关卡包。
- `pipeline`（接水管，661 行 / 2 单测）：升级水流动效、随机可解关卡与倒计时挑战。
- `doudizhu`（斗地主，10,487 行 / 25 单测）：已有较强规则引擎，后续重点重构牌桌视觉、出牌动效与残局/记牌器博弈深度。
- `td`（保卫蛋蛋塔防，8,760 行 / 25 单测）：提升美术辨识度、炮塔打击反馈与后期波次策略性。
- `brotato`（土豆兄弟风割草，3,330 行 / 3 单测）：提升帧率稳定性、弹幕反馈、道具构筑与敌人 AI 丰富度。

### 第 3 批：轻度动作与休闲（中低规模，快速翻新）
- `plane`（飞机大战，752 行 / 0 单测）
- `flappy`（飞鸟，712 行 / 5 单测）
- `tic`（井字棋，858 行 / 0 单测 — 增加更大棋盘/无限井字棋变体与不可战胜 AI）
- `blackjack`（21 点，536 行 / 0 单测 — 增加筹码策略、牌桌动画与真实庄家规则）
- `match`（翻牌/消消乐，568 行 / 1 单测）
- `memory`（记忆翻牌，508 行 / 1 单测）

### 第 4 批：极简小游戏（397–494 行，0 单测，评估后决定深度重做或合并）
- `whack`（打地鼠，494 行）、`guess`（猜数字，432 行）、`tiles`（钢琴块/踩方块，427 行）、`reaction`（反应测试，425 行）、`dice`（骰子，409 行）、`rock`（石头剪刀布，397 行）。

---

## 三、架构快照与已发现的代码级技术债

- **多模块底座（42 个 Gradle 子项目）**：`:app`、`:macrobenchmark`、8 个 `:core:*`、32 个 `:module-store:feature:*`（28 游戏 + 4 工具）、`flutter_module`；596 个 Java（158,439 行）、316 个 Kotlin（58,312 行）、148 个 JVM 单测与 33 个仪器测试。
- **关键技术债**：
  1. `app/src/main/kotlin/com/gamecenter/app/database/AppDatabase.kt:48-49` 仍保留 `.allowMainThreadQueries()`（附 `TODO(性能)`）。
  2. `scripts/verify_ratchet.py` 实测：`empty_catch_count = 98`、`silent_return_in_catch_count = 38`、`buildconfig_boolean_flag_count = 84`、`isolation_soft_count = 7`、`bug_ledger_guardless_count = 3`（含 `BL-002` 首启并发竞态）。
  3. `app/src/main/java/com/gamecenter/app/browser/core/security/DownloadSecurityValidator.java:16` 的 Phase B 私有目录隔离与二次确认仍为 `TODO`；`PlayerEnhancementContracts.java:9` 仅含占位接口。
  4. `settings.gradle:112` 在 Flutter 未初始化时抛出硬编码 Windows 路径（含拼写错误 `D:\Developmment\flutter\bin\flutter.bat`）。
  5. 10 个积压 Dependabot PR（#67–#76），以及 `ci.yml` / `android_ci.yml` / `cloud-build.yml` 三个工作流重复构建 `app-debug.apk`。

---

## 四、CI/CD 与 GitHub Releases 手机自动更新规范（仅针对 GitHub 源）

- **现有 APK 流水线已完备**：`ci.yml`、`android_ci.yml`、`cloud-build.yml` 在 PR/Push 时产出 `app-debug.apk` Artifact；`signed-release.yml` 在 `main` 的 `Cloud Build` 通过后，基于签名 Secret 与 `v*` Tag 自动发布签名 APK + `version.json` 到 GitHub Releases（不涉及自建 HK 服务器）。
- **客户端更新契约**（实测 `core/update/src/main/java/com/gamecenter/app/update/UpdateChecker.java`）：
  - 固定请求 `https://github.com/3571949306/GameMatrixApp/releases/latest/download/version.json`；
  - 必须为**非 Draft、非 Pre-release** 的正式 Release（目前唯一的 `v1.4.1-vc599` 为 Draft，导致 `/releases/latest` 返回 404）；
  - `remote.versionCode > local.versionCode`（当前 `version.properties` 为 `713`），且附带 `app-release.apk` 与 `version.json`。

---

## 五、分阶段执行顺序（小 PR 粒度）

### Phase 1：UI 瘦身 + 首个可更新 Release + CI 减重
1. **PR 1.1 — 首页与底部导航瘦身**：默认关闭 `PROFILE_FRAGMENT`、`HOME_DAILY_CARDS`、`DAILY_CHECKIN`、`HOME_HERO_BANNER`、`HOME_QUICK_STATS_BAR`、`HOME_PLAYTIME_REMINDER`、`ACHIEVEMENT_RECENT_UNLOCKED_BANNER`，隐藏 `card_today_featured_include`，保留设置/模块商店快捷入口，并新增基础首页显隐偏好项。
2. **PR 1.2 — 打通首个正式 GitHub Release**：在 `main` 核对签名 Secret 后打 `v1.4.2-vc713` Tag，触发 `signed-release.yml` 发布非 Draft Release，供手机端验证更新闭环。
3. **PR 1.3 — 合并重复 Debug CI & 处理 Dependabot（#67–#76）**：减少冗余 CI 构建并分批升级安全依赖。
4. **PR 1.4 — 修复 `settings.gradle:112` 硬编码路径提示**。

### Phase 2：启动「一次一款」游戏精品重做（首站：`checkers` → `minesweeper` → `tetris`）
- 每款游戏独立一个 PR（或「引擎/AI + 视觉/手感」两个小 PR），统一达到：**视觉精良、触控/动效反馈丝滑、玩法/AI 有真实挑战、零双轨冗余副本、补齐 JVM 单测、真机 APK 验证通过**。

### Phase 3：底座加固与长尾收尾
- 移除 `AppDatabase.kt` 的 `allowMainThreadQueries()`、落地 `DownloadSecurityValidator.java` Phase B、持续压低棘轮基线（`empty_catch` / `silent_return`）并收尾剩余游戏模块。
