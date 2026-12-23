# GameMatrixApp 演进路线图（Roadmap）

> 更新日期：2026-12-23 · 基于 15 款精品游戏精简方案与 UI 瘦身目标。

---

## 北极星双目标

1. **UI 极致瘦身与可定制化**：默认关闭个人中心、今日精选、每日挑战/连胜、英雄横幅、快速统计栏、游玩时长提醒、继续游玩卡片与最近解锁成就横幅；新增 `HomeLayoutPreferences` 支持用户自定义首页网格列数（自动 / 2 / 3 / 4 列）与分区标题显隐，保持设置、模块商店与备份入口一键可达。
2. **精简至 15 款精品阵容，逐款高标准重做**：已移除 12 款低价值/同质/偏小众模块（`rock`、`dice`、`reaction`、`tiles`、`guess`、`whack`、`memory`、`pipeline`、`flappy`、`plane`、`tic`、`klotski`）；保留 3 款东方棋类不动，其余按队列一次一款打磨至高完成度。

---

## 一、15 款精品游戏阵容与重做队列

### 1. 直接保留（6 款）
- **锁定不动（3 款）**：`chinesechess`（中国象棋）、`gomoku`（五子棋）、`go`（围棋）。
- **已有重度工程底座，直接打磨（3 款）**：`doudizhu`（斗地主，25 单测）、`td`（保卫蛋蛋塔防，25 单测）、`brotato`（类幸存者割草）。

### 2. 逐款精品重做队列（9 款全球经典）
1. **`tetris`（俄罗斯方块）** — 7-bag、SRS 踢墙、Hold、4 预览、鬼影落点、Lock Delay、DAS/ARR、Combo/B2B/T-Spin 与消除特效（**本阶段已完成首版重做**）。
2. **`minesweeper`（扫雷）** — 无猜可解局面生成、丝滑和弦展开、插旗震动反馈与多主题。
3. **`checkers`（西洋跳棋）** — 移除 20,000 节点上限升级置换表强 AI、连跳动画与单测。
4. **`sudoku`（数独）** — 分级难度生成、候选数智能提示与现代排版手感。
5. **`game2048`（2048）** — 弹性合并动画、多步撤销与 4×4 / 5×5 模式。
6. **`snake`（贪吃蛇）** — 平滑插值蛇身、障碍关卡与手势/方向盘双控。
7. **`sokoban`（推箱子）** — 点击寻路直达、精致视觉与防死锁提示。
8. **`blackjack`（21 点）** — 分牌/加倍/保险完整规则、筹码策略与牌桌动效。
9. **`match`（经典三消）** — 道具合成、连消特效与关卡目标。

> 注：`app/src/main/java/com/gamecenter/app/games/breakout/` 仍被 `AndroidManifest.xml` 与 `ShippedBreakoutGameTest.kt` 引用，当前保留不动，待后续统一评估。

---

## 二、CI/CD 与 GitHub Releases 手机自动更新规范（仅针对 GitHub 源）

- **日常 PR 调试包**：`ci.yml`、`android_ci.yml`、`cloud-build.yml` 在 PR/Push 时自动编译并上传可下载的 `app-debug.apk` Artifact。
- **正式签名发布**：`.github/workflows/signed-release.yml` 在 `main` 的 `Cloud Build` 通过且存在 `KEYSTORE_BASE64` Secret 与 `v*` Tag 时，自动发布签名 `app-release.apk` 与 `version.json` 到 GitHub Releases。
- **客户端更新契约**（`core/update/.../UpdateChecker.java`）：固定请求 `https://github.com/3571949306/GameMatrixApp/releases/latest/download/version.json`，要求**非 Draft、非 Pre-release** 且 `remote.versionCode > local.versionCode`。

---

## 三、后续分阶段任务

- **Phase 1（进行中）**：合并 UI 瘦身 + 15 款阵容精简 + `tetris` 重做 PR；发布首个非 Draft GitHub Release 验证手机端自动更新；清理积压 Dependabot PR（#67–#76）与重复 Debug CI 触发。
- **Phase 2**：按队列逐款推进 `minesweeper` → `checkers` → `sudoku` → `game2048` → `snake` → `sokoban` → `blackjack` → `match`。
- **Phase 3**：移除 `AppDatabase.kt` 的 `allowMainThreadQueries()`、落地 `DownloadSecurityValidator.java` Phase B，并持续压低 `verify_ratchet.py` 基线。
