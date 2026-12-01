# 锚点卡 · Q-843 补 bookId 注入（点字请求收口点按当前书 bookUrl 兜底补 bookId，打通 Q-838 重建恢复换书闸）

> 前置：Q-838（`ReaderSheetHost` Bundle 逐字段落盘 / 回灌 + 换书闸）。独立验收 Q-838 判出 N-1：上游四个点字入口（`ContentTextView.kt:585/619/632/1361`）构造 `ReaderDetailRequest` 时都没填 `bookId`，`savedBookId` 恒为 null，换书闸 `ReaderSheetHost.kt:150` 恒走 `isNullOrBlank()` 清态 return，重建后 Sheet 永远不恢复，Q-838 功能不可达；空 bookId 另致人物时间轴退化为跨书混排。本单在 `openReaderSheet` 唯一收口点补注入，不改页面渲染域。
> 文件域：改 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；新增测试 `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`。红线：不碰 `ContentTextView.kt`（页面渲染域）；不改 `ReaderSheetHost.kt` / `ReaderDetailRequest.kt` 既有字段与注释口径；不改任何显示文案 / 配色 / 间距 / 动效；不 import internal 符号；不内联 8 位十六进制色值；单文件 ≤600 行；禁本地编译；不 commit / push。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:539`：`override fun openReaderSheet(request: ReaderDetailRequest) {`；新壳点字详情唯一收口回调。
- `InkReadActivity.kt:545`：`val bookUrl = ReadBook.book?.bookUrl`；当前书锚点取数口径同文件 :299（`ReadBook.book?.bookUrl.orEmpty()`）、:368（`ReadBook.book ?: return`）同源。
- `InkReadActivity.kt:546`：`readerSheetHost.open(withBookIdFallback(request, bookUrl))`；收口点先补注入再转发 Host。
- `InkReadActivity.kt:571`：`internal fun withBookIdFallback(`；`:572`：`request: ReaderDetailRequest,`；`:573`：`bookUrl: String?,`；纯规则签名不持 Activity / Context / 任何 Android 类型，普通 JVM 可测。
- `InkReadActivity.kt:575`：`val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request`；bookUrl 空 / 纯空白原样转发。
- `InkReadActivity.kt:576`：`if (!request.bookId.isNullOrBlank()) return request`；已有非空 bookId 不覆盖。
- `InkReadActivity.kt:577`：`return request.copy(bookId = currentUrl)`；null / 纯空白 bookId 才用 bookUrl 覆盖，不写空串。
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt:150`：`if (currentBookUrl.isNullOrBlank() || savedBookId.isNullOrBlank() || savedBookId != currentBookUrl) {`；换书闸两侧均为 bookUrl 口径（Q-838 验收已确认一致），注入后落盘 bookId 非空，闸可放行。
- `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt:43`：`@param bookId 当前阅读书标识（bookUrl）；人物时间轴按当前书过滤出场，空则跨书保留。`；契约口径未改。
- `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt:18`：`class ReaderSheetBookIdTest`；纯 JVM，JUnit4，5 个 `@Test`。

## 二、机械判据（≥5，全部可被 grep / lint 命中）

1. **收口点注入可 grep**：`grep -n "withBookIdFallback" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 命中 :546（调用点）与 :571（定义）；`grep -n "bookId" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 命中 :542 / :559 / :563 / :567 / :568 / :569 / :576 / :577。
2. **纯规则三分支可 grep**：`grep -n "takeIf { it.isNotBlank() }\|isNullOrBlank()\|copy(bookId" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt` 命中 :575（bookUrl 空白早退）/ :576（已有值不覆盖）/ :577（空白 bookId 覆盖）；无空串写入分支。
3. **页面渲染域零改动**：`grep -n "bookId" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt` 零命中（退出码 1）；四处 `ReaderDetailRequest(` 仍在 :585 / :619 / :632 / :1361，构造参数未增删。
4. **测试具体断言可 grep**：`grep -n "@Test" app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt` 命中 5 行；`grep -n "assertEquals\|assertNull" app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt` 全部为具体字符串值 / null 断言，无 `assertTrue(true)`、无反射、无 readText 整文件断言。
5. **换书闸链路可回源**：`grep -n "savedBookId != currentBookUrl\|releaseOnHostDestroy" app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt` 命中 :150（bookUrl 比对）/ :151（不一致清态）；注入后 `request.bookId` 非空 → `saveRestoreState` :112 落盘非空 → 恢复侧 :147 取回非空 → :150 两侧相等放行。
6. **门禁实跑**：`python3 data_scripts/kotlin-syntax-lint.py <两文件>` PASS；`python3 data_scripts/check-test-assert-truth.py <测试件>` PASS（REFLECT / RAWSOURCE / EMPTYASSERT 零命中）；`python3 data_scripts/check-ext-imports.py <两文件>` 齐全；生产件 578 行（改前 552，新增 26 ≤48），测试件 ≤600；无 internal 符号 import、无内联 8 位 hex。
7. **新符号接线自证**：`grep -rn "withBookIdFallback" app/src/main --include=*.kt` 仅命中 `InkReadActivity.kt:546`（调用）与 `:571`（定义）；`check-orphan-entries.py --list` 无孤儿入口。

## 三、口径与取舍

- **收口点唯一，不逐个改入口**：四个点字入口分散在页面渲染域 `ContentTextView`，逐个填 bookId 既扩面又会与渲染域冲突；`openReaderSheet` 是这些入口抛向宿主的唯一收口回调，一处补注入覆盖全部入口。
- **已有值不覆盖**：请求自带非空 bookId（如后续链路显式指定）时原样保留；注入只兜底 null / 纯空白，不抢既有锚点。
- **不写空串**：bookUrl 为 null 或纯空白时请求原样转发，bookId 保持原值（含 null）；不向契约字段写空白串污染下游过滤判定。
- **冷启动 / 进程死亡不在本单**：配置变更（旋转）重建链路经本单打通；进程死亡 / 冷启动时 `ReadBook.book` 单例尚未加载，仍无持久化回位（Q-838 N-2 已入队，本单不解）。

## 四、兜底边界

- **打开瞬间 `ReadBook.book` 为 null**（换书 / 退出中 / 章节尚未加载）：`bookUrl` 为空，注入退化为原样转发，bookId 保持 null；时间轴段仍有 `resolver.currentBookId()` 兜底（`PersonSheetSections.kt:219-220`），恢复闸按既有口径清态不显示别书 Sheet，不崩、不留半态。
- **bookUrl 为纯空白串**：`takeIf { it.isNotBlank() }` 判空，同 null 处理，不写入空白锚点。
- **请求 bookId 为纯空白串**：`isNullOrBlank()` 判空，按缺失处理并用 bookUrl 覆盖。

## 五、不做

- 不改 `ReaderSheetHost.kt` 落盘 / 恢复 / 换书闸既有逻辑与字段口径；不改 `ReaderDetailRequest.kt` 契约注释；不改 `ReaderSheetState.kt` 纯层；不改旧壳 `ReadBookActivity.kt:1615` 转发路径（旧壳下线批次处置，见报告新发现问题）。
- 未本地编译、未跑 JVM 单测、未真机运行；编译 / 运行期 / 组合期真值以云端 CI 为准。
