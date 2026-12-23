# GameMatrixApp 工程审计与分阶段演进路线图（Roadmap）

> 审计基准：`main` 分支 `157ce73`（2026-09-26），当前 `version.properties` 为 `versionCode=713` / `versionName=1.4.2-optimized`；审计日期：2026-12-23。

---

## 一、当前架构快照与核心优势

GameMatrixApp 是一个**本地优先、按需扩展的 Android 模块化平台**，代码规模与工程纪律已达到成熟中型客户端水准：

- **多模块 Gradle 架构（42 个子项目）**：
  - 宿主与性能：`:app`、`:macrobenchmark`（内置 Baseline Profile 预热）。
  - 8 个基础底座（`:core:*`）：`common`、`adb`、`network`、`update`、`security`（证书固定 + SHA-256 校验）、`module-host`、`moduleloader`（DexClassLoader 热加载）、`modulestore`。
  - 32 个功能模块（`:module-store:feature:*`）：28 个游戏模块（五子棋、围棋、象棋、斗地主、数独、俄罗斯方块、塔防等）+ 4 个工具模块（`ai`、`tools`、`vpn`、`wrongbook`），外加可选 `mimo-tts` 能力 SDK 与 `flutter_module`（Add-to-App）。
- **代码体量与测试基线**：596 个 Java 文件（158,439 行）、316 个 Kotlin 文件（58,312 行）、18 个 Dart 文件（3,862 行）、92 个 Python 工程脚本（14,800 行）；已具备 **148 个 JVM 单元测试文件**与 **33 个 Android 仪器测试文件**。
- **质量门禁完善**：已引入 `detekt`、`ktlint`、`JaCoCo`、CodeQL、`BUG_LEDGER.md` 缺陷账本，以及 `scripts/verify_ratchet.py`「只降不增」棘轮检查（本轮实测 `PASS`）。

---

## 二、代码级技术债与风险清单（基于真实文件实测）

### 1. 主线程数据库查询尚未清理（高优先）
- **位置**：`app/src/main/kotlin/com/gamecenter/app/database/AppDatabase.kt:48-49`
- **现状**：为避免旧 `*Sync` DAO 方法在 `GamesFragment` / `GameDetailBottomSheet` 等 UI 路径崩溃，Room 实例仍保留 `.allowMainThreadQueries()`（附 `TODO(性能)`）。随着本地历史记录与模块数据增长，存在主线程卡顿与 ANR 隐患。

### 2. 棘轮基线中的静默异常与全局开关债（中高优先）
- **位置**：`scripts/verify_ratchet.py` 实测结果
- **现状**：
  - `empty_catch_count = 98`（基线 98）
  - `silent_return_in_catch_count = 38`（基线 38）
  - `buildconfig_boolean_flag_count = 84`（基线 84）
  - `isolation_soft_count = 7`（基线 7）
  - `bug_ledger_guardless_count = 3`（基线 5，如 `BUG_LEDGER.md` 中 `BL-002` 首启并发竞态仍为 `PENDING` 守卫）
- **风险**：空 `catch` 与静默 `return` 会掩盖模块加载、磁盘写入与网络回退时的真实故障。

### 3. 浏览器安全与增强模块存在未落地占位（中优先）
- **下载安全落盘**：`app/src/main/java/com/gamecenter/app/browser/core/security/DownloadSecurityValidator.java:16` 仅有决策逻辑，`TODO(Phase B 实现)` 尚未接入 `BrowserDownloadDelegate` / `DownloadManager` 落地「危险扩展名私有目录隔离 + 二次确认」。
- **播放器增强占位**：`app/src/main/java/com/gamecenter/app/browser/core/player/enhancement/PlayerEnhancementContracts.java:9` 仅定义接口与占位实现。
- **废弃 API 抑制**：全仓存在 `14` 处 `@Deprecated` 与 `18` 处 `@SuppressWarnings("deprecation")` / `@Suppress("DEPRECATION")`（集中在 `BrowserSettingsManager.java`、`BrowserGestureHelper.java` 及多个 `Shipped*ModuleTest.kt`）。

### 4. 构建配置、依赖积压与根目录杂乱（中优先）
- **硬编码本机路径**：`settings.gradle:112` 在 Flutter 未初始化时抛出硬编码的 Windows 本机路径（且含拼写错误 `D:\Developmment\flutter\bin\flutter.bat`），不利于 Linux/macOS/新机器协作。
- **10 个积压 Dependabot PR（#67–#76）**：自 2026-09-27 起未处理，包含 `room`（2.6.1 → 2.8.5）、`core-ktx`（1.15.0 → 1.19.1）、`bcpkix-jdk18on`（1.84 → 1.86）、`codeql-action`（v3 → v4）等安全与构建更新。
- **CI 流水线重叠**：`.github/workflows/` 下 `ci.yml`、`android_ci.yml`、`cloud-build.yml` 三个工作流均在 `push` + `pull_request` 时重复构建 `app-debug.apk`，拉长 CI 排队与 Actions 分钟数消耗。
- **根目录临时脚本较多**：`build_temp.bat`、`build_debug.bat`、`build_and_run.bat`、`build_test.bat`、`parse_entry.py`、`e2e_tetris_verify.py` 等散落根目录，可归档至 `scripts/`。

---

## 三、CI/CD 与 GitHub Releases 手机自动更新规范（仅针对 GitHub 源）

> 说明：本节仅规范 **GitHub Releases 更新源**，不涉及自建 HK 服务器部署或同步。

### 1. 现有 APK 构建流水线状态
仓库已具备完整 APK 自动构建链路，**无需再新增重复 workflow**：
- **PR / 日常调试安装**：`ci.yml`、`android_ci.yml`、`cloud-build.yml` 均会在 `push` / `pull_request` 时编译并上传 `app-debug.apk`（可在 GitHub Actions 对应 Run 的 **Artifacts** 下载安装到手机测试）。
- **正式签名版与 GitHub Release 发布**：`.github/workflows/signed-release.yml` 在 `main` 分支的 `Cloud Build (云编译)` 成功后自动触发（`workflow_run`），当仓库配置了 `KEYSTORE_BASE64` 等签名 Secret 时，会执行：
  1. `./gradlew :app:bundlePreinstalledModules :app:generateVersionJson :app:validateReleaseApk`
  2. 上传 `app-release-signed` Artifact（含 `app/build/outputs/apk/release/*.apk` 与 `version.json`）
  3. 若当前 `main` 提交打有符合 `^v[0-9]+([.-][A-Za-z0-9._-]+)*$` 的 Git Tag，且通过 `python3 tools/validate_release_notes.py RELEASE_NOTES.md --version-file version.properties --tag <tag>` 校验，则通过 `softprops/action-gh-release` 自动发布到 GitHub Releases。

### 2. 应用内 GitHub 自动更新契约（实测 `core/update`）
依据 `core/update/src/main/java/com/gamecenter/app/update/UpdateChecker.java`（第 58–64、525–563、598–645 行）及 `OptimizedUpdateManager.java`（6 小时本地缓存）：
- **检查地址**：固定请求 `https://github.com/3571949306/GameMatrixApp/releases/latest/download/version.json`。
- **必须为正式已发布 Release**：`/releases/latest` 仅指向**非 Draft、非 Pre-release** 的最新 Release。目前仓库仅存在一个草稿 Release（`v1.4.1-vc599`，`draft: true`），导致手机端从 GitHub 源检测更新时 `/releases/latest/download/version.json` 会返回 404。
- **版本号判定**：客户端要求 `remote.versionCode > local.versionCode`（与 `version.properties` 中 `versionCode` 保持单调递增）。
- **APK 资产命名**：Release 必须同时附带 `version.json` 与签名 APK（正式版默认 `app-release.apk`，测试版默认 `app-beta.apk`，或在 `version.json` 中通过 `apkName`/`apkFile`/`downloadUrl` 显式指定）。

---

## 四、分阶段迭代计划（小 PR 粒度，适配 CI 门禁）

### Phase 1：发布闭环、CI 减重与依赖清债（预计 1–2 周）
1. **PR 1.1 — 打通首个正式 GitHub Release**：核对 `version.properties`（`versionCode=713`）与 `RELEASE_NOTES.md`，确认签名 Secret 就绪后在 `main` 打 `v1.4.2-vc713` Tag，触发 `signed-release.yml` 发布非 Draft Release，实机验证 GitHub 源一键检测与下载更新。
2. **PR 1.2 — 合并重复 Debug CI 流水线**：评估停用或合并 `android_ci.yml` 与 `cloud-build.yml` 中和 `ci.yml` 重叠的 `assembleDebug` 触发条件，保留单一清晰的 PR Debug APK Artifact 产出与 `main` → `signed-release.yml` 发布链路。
3. **PR 1.3 — 清理 Dependabot 积压 PR（#67–#76）**：按风险分两批合并——先合并 Actions 与补丁版本（`setup-java`、`setup-android`、`action-gh-release`、`codeql-action`、`constraintlayout`、`bcpkix`），再单独验证 `room 2.8.5` 与 `core-ktx 1.19.1` 的编译与单测。
4. **PR 1.4 — 修复跨平台构建提示与根目录整理**：移除 `settings.gradle:112` 硬编码 Windows 路径（改为通用 `flutter pub get` 提示），并将根目录临时 `.bat`/`.py` 脚本整理归档至 `scripts/`。

### Phase 2：核心质量加固与安全 TODO 闭环（预计 2–4 周）
1. **PR 2.1 — 分批移除 `allowMainThreadQueries()`**：盘点 `AppDatabase.kt` 关联 DAO 的 `*Sync` 调用点，优先迁移 `GamesFragment` / `GameDetailBottomSheet` 至 Kotlin 协程 `IO` 调度器，待零主线程调用后移除 `allowMainThreadQueries()` 并补测试守卫。
2. **PR 2.2 — 落地浏览器下载安全 Phase B**：将 `DownloadSecurityValidator.java` 接入 `BrowserDownloadDelegate` / `DownloadManager`，实现危险扩展名私有目录隔离与二次确认弹窗，并补齐单元测试。
3. **PR 2.3 — 推进棘轮基线下降**：按模块分批治理 `silent_return_in_catch_count`（38 → ≤20）与 `empty_catch_count`（98 → ≤60），优先处理 `core:modulestore`、`core:moduleloader` 与 `core:update` 关键链路，并补齐 `BUG_LEDGER.md` 剩余 3 项 `PENDING` 守卫。

### Phase 3：产品聚焦与增长验证（预计 1–2 个月）
1. **PR 3.1 — 精简主推体验与模块首启优化**：围绕高频经典棋牌/益智入口优化冷启动与预装提取体验（关闭 `BL-002` 真机首启并发竞态回归风险）。
2. **PR 3.2 — 清理废弃 API 与占位接口**：治理 `BrowserSettingsManager.java` 等 18 处 deprecation 抑制，明确 `PlayerEnhancementContracts.java` 的保留/裁剪边界，减少长期维护负担。
3. **PR 3.3 — 公开渠道分发准备**：基于已打通的 GitHub Releases 自动更新源，完善中英文发布说明、真机截图与 SHA-256 校验指引，推动首个面向外部用户的稳定版（`1.4.2+`）分发与反馈收集。
