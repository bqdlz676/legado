# 合并台账：ZERO-REFCLEAN 集成分支（12 条 wip + 依赖源修复）

- 基线工作树：`scratch/wt-restore`，分支 `restore/ZERO-REFCLEAN` @ `075828b3a`
- 集成分支：远端 `wip/integ-zr`（`git push origin HEAD:wip/integ-zr`，命中 `wip/**` 规则触发云端 CI）
- 日期：2026-12-15
- 范围：只做合并与冲突消解，未新增任何功能；本地未跑 `gradlew`/`gradle`/`javac`/`kotlinc`，编译与单测结论只认云端 CI。

## 一、合并顺序与每笔 SHA

基线：`075828b3a`（feat(restore): 恢复零引用误删的62枚图标与6件阅读落文件并接线）。

1. `wip/zr-icons2` 目标 `c3c88efd0` → 合并提交 `b3a70819d`，自动合并，无冲突。
2. `wip/zr-icons3` 目标 `bb73e1192` → 合并提交 `4f7206b03`，自动合并。
3. `wip/zr-globetest` 目标 `f8fea7a27` → 合并提交 `babca7503`，自动合并（仅地球仪单测）。
4. `wip/zr-night2` 目标 `24637ef70` → 合并提交 `51e75313e`，自动合并（夜纸派生色板）。
5. `wip/zr-budget2` 目标 `1453fc854` → 合并提交 `c6d1b717e`，自动合并（五档降级阶梯 + 预算单源）。本笔后第 1 次 push 留中间态。
6. `wip/zr-specaudit` 目标 `9483a9788` → 合并提交 `6034cf4b9`，1 处同义注释冲突（见下 3.1）。
7. `wip/zr-fb2` 目标 `dc2928d23` → 合并提交 `9f4e5621c`，自动合并（离线策略 + 横排空态三路互斥闸）。
8. `wip/zr-retry` 目标 `8ac98172e` → 合并提交 `9264e087b`，自动合并（空态重试闭环；表面层与 fb2 闸条件自动叠合）。
9. `wip/zr-a11y3` 目标 `ac787b244` → 合并提交 `eb0f29103`，2 处真冲突双侧保留（见下 3.2、3.3）。
10. `wip/zr-meta` 目标 `a959b9ad6` → 合并提交 `2c471ad12`，自动合并（空态 kind 借用收口 + 图标可达守门）。本笔后第 2 次 push 留中间态。
11. `wip/zr-layers` 目标 `cbc6acd37` → 合并提交 `d96ad0936`，自动合并（大气/云层可见性门 + 快照投影）。
12. `wip/zr-hosts` 目标 `0573a73e9` → 合并提交 `b4030af9d`，自动合并（宿主外壳拆出顶栏/chips/道相挂件）。
13. 追加修复提交 `4b41470a4`：`settings.gradle` 依赖源改官方优先、aliyun 降为兜底（见第四节）。

收尾 HEAD：`4b41470a4973edea80cc06c794265ce37cf1d064`。
12 个目标真头均已被 HEAD 包含（逐个 `git merge-base --is-ancestor` 核验通过）；被包含祖先 `zr-icons`/`zr-night`/`zr-budget`/`zr-fallback`/`zr-a11y`/`zr-a11y2` 未单独合并。

## 二、中间态推送记录

- 第 1 次：第 5 笔（budget2）后推 `c6d1b717e` → 新建远端 `wip/integ-zr`。
- 第 2 次：第 10 笔（meta）后推 `eb0f29103` 系 `2c471ad12`。
- 收尾：12 笔 + 依赖源修复后整体推 `HEAD:wip/integ-zr`。

## 三、冲突解法 diff 摘要

### 3.1 `OpenBudgetConvergeTest.kt`（specaudit 与 budget2，同义注释冲突，预检外）

- 文件：`app/src/test/java/io/legado/app/ui/book/read/ink/OpenBudgetConvergeTest.kt:106-115`
- 两侧唯一分歧是 `repeat(threshold)` 循环内一行注释；循环体代码两侧逐字一致（`val d = step(stage, streak, 20.0, InkTokens.FRAME_BUDGET_MS)` 后回写 `stage/streak`）。
- 解法：保留 specaudit 分支的两行注释口径（「必须喂当前档 / 当前 streak，不能每帧拿复位冻结值」），删 budget2 同义单行注释；测试代码零改动。不丢任何用例与断言。

### 3.2 `ReaderShellHost.kt`（retry 与 a11y3 同点插入，真冲突）

- 文件：`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderShellHost.kt:80-94`
- 冲突点：两分支都在 `textPageState()` 之后追加方法。
  - retry 侧追加 `fun retryTextPage()`（空态可重试边界回源一次，走既有进章/重排通道）。
  - a11y3 侧追加 `fun chapterTitle(): String?`（章标题回源只读，不存镜像）。
- 解法：双侧保留，两个方法都留——`retryTextPage()` 落 `:86`，`chapterTitle()` 落 `:93`；两段 KDoc 一并保留，接口不变式（不带 Context/Activity/View、不自存镜像）不变。

### 3.3 `InkReaderShell.kt`（fb2 空态块与 a11y3 播报块同锚点插入，真冲突）

- 文件：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReaderShell.kt`
- 冲突点：锚点在 `InkTextPageSurface(...)` 调用之后。
  - fb2 侧：`HorizontalBody` 居中两行文案 Column（`(emptySlot as? InkEmptySlot.HorizontalBody)?.let { ... }`）。
  - a11y3 侧：LiveRegion Polite 纯语义播报节点 Box（`1.dp`、TopStart、`semantics { contentDescription = announceLabel.value; liveRegion = Polite }`）。
- 解法：两块都留，互不压制——播报节点 Box 在 `:474-481`，横排空态 Column 在 `:485-503`；播报节点纯语义、不画视觉、不抢手势，与居中 Column 不重叠。
- 空态单一裁决源：壳层只接收 `emptySlot: InkEmptySlot`（`:146`，缺省 `Ready`）三路互斥裁决结果；Generic 通用块闸在表面层（`InkTextPageSurface` 的 `genericEmptyVisible`），HorizontalBody 块 `:485`、OfflineNoCache 块 `:657`、离线横幅 `:623` 各自 `as?` 定向到唯一变体，同屏只出一路，不存在两处文案叠放。
- 附带自动合并项：a11y3 的翻页短播报 `LaunchedEffect`（`:323-335`，`announceLabel` + `InkAnnounceDebouncer` 去抖/复位）随自动合并落位；两侧导入（fb2 的 `Arrangement/Row/padding/BasicText/TextStyle/sp/InkButton/InkButtonVariant` 与 a11y3 的 `size/mutableStateOf/LiveRegionMode/contentDescription/liveRegion/semantics/delay`）已核对齐全。

## 四、追加修复：settings.gradle 依赖源顺序

- 背景：`Verify (unit tests)` 多轮大面积假红，根因是 `settings.gradle` 模块依赖仓把 aliyun 置顶；aliyun 一 502 被 Gradle 判「仓库已禁用」，`:app:appDebugCompileClasspath` 整条连坐失败（`Could not resolve io.github.rosemoe:editor:0.24.6`），代码无错。
- 处置：12 条 wip 合完后追加一笔提交 `4b41470a4`，只改 `settings.gradle` 一个文件。
- 合并前核对：集成分支上 `settings.gradle` 仍为基线旧 blob `3965c643322e686a9a1d2bea6329e2bc83a1b0cf`，12 条 wip 均未改动该文件，无他人改动需保留，故直接取修复提交 `0f4ed3889b` 的新 blob `da2e05b1c36d0774a5731d5a4e5a56be042332cd` 落盘。
- 顺序变化（dependencyResolutionManagement 模块依赖仓）：旧序 aliyun public → google → jitpack → mavenCentral；新序 mavenCentral() → google → jitpack → aliyun public 兜底，并在注释写明 502 连坐根因与「别再置顶」口径。pluginManagement 段不动。
- 提交信息：`build(ci): 依赖源改官方优先、aliyun 降为兜底——aliyun 一 502 就连坐整条 compileClasspath`。

## 五、三项复核结论（合并后）

1. 图标守门仍是 WIRED=57 / NOT_WIRED=5。
   - `app/src/test/java/io/legado/app/ui/components/InkIconSetTest.kt:29` 手写 NOT_WIRED 五枚（PAINT / SYNC / STATE_EMPTY / GLOBE_ATMOS / GLOBE_CLOUD）。
   - `InkIconSetTest.kt:44` WIRED 由 `InkIconSet.ALL` 减去 NOT_WIRED 派生，不手写。
   - `InkIconSetTest.kt:92` `assertEquals(57, WIRED.size)`；`:93` `assertEquals(5, NOT_WIRED.size)`。
   - 登记表 `app/src/main/java/io/legado/app/ui/components/InkIconSet.kt:137` ALL = 17 名物 + 11 画板 + 3 地图 + 2 地球层 + 3 音频 + 4 弹窗 + 5 推演 + 3 类型 + 6 体系色 + 8 单件 = 62；62 − 5 = 57，对账成立。

2. `clearAndSetSemantics` 没有上提到外层 Box。
   - `app/src/main/java/io/legado/app/ui/book/read/ink/InkTextPageSurface.kt:72` 外层 `Box(modifier = modifier.fillMaxSize())` 未挂任何语义清空。
   - `:122` `Modifier.clearAndSetSemantics {}` 挂在 `AndroidView` 的 modifier 链上（`:107-125` 的 `.then(...)` 分支：就绪态 `.semantics { contentDescription = InkA11y.pageDescription(...) }`，非就绪态 `clearAndSetSemantics {}`）。
   - 重试入口 `RetryEntry`（`:186`）自带 `Role.Button` + 固定播报语义（`:196`），未被外层清空带出语义树。

3. 两个测试桩四个 override 齐全。
   - `app/src/test/java/io/legado/app/ui/book/read/ink/GestureRouterTest.kt:74` `override fun chapterTitle(): String? = null`；`:78` `override fun retryTextPage() {}`。
   - `app/src/test/java/io/legado/app/ui/book/read/ink/ViewGestureBridgeTest.kt:71` `override fun chapterTitle(): String? = null`；`:75` `override fun retryTextPage() {}`。
   - 宿主实现侧 `InkReadController.kt:281` `chapterTitle()`、`:985` `retryTextPage()` 均已接线；接口 13 个方法在控制器侧全部实现。

## 六、遗留问题与边界说明

- 编译 / 单测结论未在本地得出（禁令：禁本地编译）；本台账不替代云端 CI 判定。
- 已知假红两类：`Received status code 502`（依赖仓库拉不到，重跑即可）；`JDK21 三条路径都不可用 / sdkmanager failed`（老基线工作流）。本基线与 `8b9abf567` 的 `.github/workflows/compile-gate.yml` blob 一致（`8c91811e`），未在本单内改动工作流。
- `InkReaderShell.kt` 的离线横幅 / NoCache 块依赖装配层传入 `offlineOutcome` / `onOfflineRetry` / `emptySlot` 新形参；默认值保证旧调用方行为不崩，实际接线面由后续装配单确认。
- 未做全仓扫描；合并冲突与悬挂符号仅在稀疏范围（`app/src/main/java`、`app/src/main/res`、`app/src/test/java`、`docs`）内核验。

## 七、CI 首轮结果

（推送 `HEAD:wip/integ-zr` 后轮询回填：Compile gate · wip 与 Verify (unit tests) 的绿/红；红则贴前几条报错原文。）
