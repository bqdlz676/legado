# 锚点卡 · Q-832 ink 壳接 Sheet（点字详情半屏宿主接到新阅读壳）

> 前置：B1 接线（`ReaderSheetState` / `ReaderSheetOverlay` / 四类 body）、Q-821 人物 Sheet 五段、Q-826 Sheet 切人已落盘。实证缺口：`InkReadActivity.openReaderSheet` 原为 `= Unit` 空实现，`ContentTextView` 打包的四类 `ReaderDetailRequest` 在 ink 壳不弹半屏。本单只接宿主挂载 / 开合收口 / 只读快照；不改任何外观参数，不动 `ContentTextView` 请求打包逻辑。
> 文件域：`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt`（新增）；本单 docs。红线：不碰老壳 `ReadBookActivity.kt`；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:534`：`override fun openReaderSheet(request: ReaderDetailRequest) {`；回调只转发 `readerSheetHost.open(request)`（:537）。
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:48`：`fun open(request: ReaderDetailRequest) {`；入口闸 :49 `if (state.isOpen || state.isExiting) return`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:58`：`fun attachReaderSheetOverlay() {`；幂等早退 :59 `if (sheetHost != null) return`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:116`：`private fun captureReaderSnapshot(): ReaderSnapshot {`；五字段取值 :119-123。
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:84`：`fun release() {`；摘层 :85 `activity.window.removeView(it)`，状态收口 :87 `state.releaseOnHostDestroy()`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:347`：`override fun onDestroy() {`；:350 `readerSheetHost.release()`。
- 老壳参考（只借结构，不照抄 binding）：`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1615` `openReaderSheet`；:1624 `attachReaderSheetOverlay`；:1649 `captureReaderSnapshot`。

## 二、机械判据（≥6，全部可被 grep / lint 命中）

1. **入口闸可 grep**：`ReaderSheetHost.kt:49` `if (state.isOpen || state.isExiting) return`；过闸后 :50 `state.open(request, captureReaderSnapshot())`。`grep -n "isOpen || state.isExiting" ReaderSheetHost.kt` 命中 :49。
2. **覆盖层挂载可 grep**：`ReaderSheetHost.kt:58` `fun attachReaderSheetOverlay()`；:60 `ComposeView(activity)`；:62 `ReaderSheetOverlay(`；:69 `activity.window.addContentView(`；:71-74 `MATCH_PARENT` 宽高。`grep -n "attachReaderSheetOverlay\|ComposeView(activity)\|addContentView" ReaderSheetHost.kt` 命中 :58 / :60 / :69。
3. **onDismiss 回采快照可 grep**：`ReaderSheetHost.kt:64` `onDismiss = { state.dismiss(captureReaderSnapshot()) }`；`grep -n "dismiss(captureReaderSnapshot" ReaderSheetHost.kt` 命中 :64。
4. **快照五字段来源可 grep**：`ReaderSheetHost.kt:119` `chapterIndex = ReadBook.durChapterIndex`；:120 `segmentOffset = ReadBook.durChapterPos`；:121 `scrollPosition = ReadBook.durPageIndex`；:122 `underlineVisible = ReadBook.highlights.any { it.bookUrl == bookUrl }`；:123 `selectedSegments = emptySet()`。`grep -n "durChapterIndex\|durChapterPos\|durPageIndex\|highlights.any\|emptySet" ReaderSheetHost.kt` 逐行命中。
5. **摘层收口可 grep**：`ReaderSheetHost.kt:85` `sheetHost?.let { activity.window.removeView(it) }`；:86 `sheetHost = null`；:87 `state.releaseOnHostDestroy()`；Activity 侧 `InkReadActivity.kt:350` `readerSheetHost.release()`。`grep -n "removeView\|releaseOnHostDestroy\|readerSheetHost.release()"` 两文件命中。
6. **幂等保护可 grep**：`ReaderSheetHost.kt:59` `if (sheetHost != null) return`；字段 :32 `private var sheetHost: ComposeView? = null`。`grep -n "sheetHost" ReaderSheetHost.kt` 命中 :32 / :59 / :76 / :85 / :86。
7. **非人物 query 占位留空可 grep**：`ReaderSheetHost.kt:100` `private fun handleLink(link: String) {`；:101 注释占位；:65 `onLinkSelected = ::handleLink`。`grep -n "handleLink" ReaderSheetHost.kt` 命中 :65 / :100。
8. **行数与 lint 门禁**：`InkReadActivity.kt` 547 行（≤600），`ReaderSheetHost.kt` 126 行（≤600）；`python3 data_scripts/kotlin-syntax-lint.py` 双文件 PASS；`check-problem-finding.py` PASS；`check-ext-imports.py` 输出「✓ 扩展函数 import 齐全」；无 internal 符号 import、无内联 8 位 hex。

## 三、口径与取舍

- **为什么 Activity 只留转发**：状态 / 窗口 / 快照逻辑下沉同目录 `ReaderSheetHost`，控 `InkReadActivity` ≤600 行；Host 是唯一持有 Activity 接线引用的件，`release()` 后断 View 闭包，`ReaderSheetState` 纯层不持宿主。
- **为什么 scrollPosition 取页序号**：竖排壳整页翻页，`VerticalPageView` 无连续滚动容器 / `scrollY`；`ReadBook.durPageIndex` 是最近真值（页序号口径，非像素），开合前后同口径即可逐字段相等。
- **为什么 underlineVisible 沿用存储口径**：竖排渲染层尚未绘制高亮（B4-08~B4-10 剥桩批次）；按当前书高亮记录判定，前后一致即可比对，不编造渲染可见性。
- **为什么 handleLink 留空**：ink 壳无 query → 正文定位通道；壳内搜索只搜编辑面板草稿（`InkContentEditState.kt:50` `searchQuery`）；老壳定位链路绑定旧 ViewModel / ReadView，不在本单移植域。留空 + 注释写明，不静默丢弃、不假装接上。
- **竞态口径**：多次 open / 双击连点由入口闸 + 状态层 B20 / exitGate 双闸拒收；旋转重建新实例全新 state，旧实例摘层收口；基线跨重建恢复槽位未桥接（同老壳口径）。

## 四、兜底边界表

| 边界情形 | 实现兜法 | 备注 |
| --- | --- | --- |
| Sheet 在场再点字 | 入口闸 `isOpen` 早退，不重采快照、不叠层 | B20 守卫状态层双保险 |
| 离场动画中点字 | 入口闸 `isExiting` 早退，不叠新半屏 | exitGate 状态层兜底 |
| 双击连点同帧到达 | `open` 同步置位 request，第二击读到 `isOpen=true` 早退 | 首份基线不被冲掉 |
| 旋转重建 | 新实例全新 Host/State，旧实例 release 摘层收口 | 基线恢复槽位待裁 |
| 书 / 章未加载 | 快照取 ReadBook 兜底值，bookUrl 空串下划线空集 | 采集不抛异常 |
| 重复 attach | `sheetHost != null` 幂等早退 | 不叠第二层 ComposeView |
| 非人物 query 点击 | `handleLink` 留空不外跳 | 待定位通道接线单回填 |
