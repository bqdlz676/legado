锚点卡：docs/锚点/Q-843-补bookId注入.md

# 验收-复核-Q843 补 bookId 注入（独立验收，只读静态取证）

## 机器头

- 任务号：Q-843（独立验收代理 `s_000vdPK3DEn`；被验写码单 Q-843，写码方 `s_000vdV4TRCF`）。
- 线＝功能 F：只在新壳 `openReaderSheet` 唯一收口回调补 bookId 兜底注入；配色 / 间距 / 动效 / 文案 / 排版引擎 / 公开签名零改动。
- 被验 commit：`dbb3bb8b`（父提交 `6a9a2054`）；判定集 `git diff dbb3bb8b^ dbb3bb8b -- app/src`，name-only 仅 2 文件：`InkReadActivity.kt` +27/−1（552→578 行）、`ReaderSheetBookIdTest.kt` 新增 55 行；工作树两文件与该提交零偏差（`git diff dbb3bb8b -- <两文件>` 输出 0 行）。
- 未验证项：未本地编译、未跑 JVM 单测、未真机渲染；真类型推断 / 重载解析 / 泛型约束 / 协程契约、旋转重建后 Sheet 实际回灌、时间轴本书过滤的运行期表现均未实测；编译 / 运行期 / 组合期真值以云端 CI 为准。本单含新增测试文件 + 新增 import + 运行期行为改动，按验收硬规最高只能判「有条件通过（编译面待 CI）」，禁止判 PASS。

## 判定结论

**有条件通过（编译面待 CI）**。L1 静态八项销项全部成立；无生产文件新增、无签名 / 可见性改动；编译面与运行期真值留待云端 clean 编译 + `testAppDebugUnitTest` 全绿背书。

## 验收证据包（acceptance-evidence.py --rev dbb3bb8b 原样贴入）

```
## 验收证据包（acceptance-evidence.py --rev dbb3bb8b）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`（状态 M，578 行）
- `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`（状态 A，55 行，本轮新增）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:-`：跨包 import 41 条：android.content.BroadcastReceiver；android.content.Context；android.content.Intent；android.content.IntentFilter；android.net.Uri；android.os.Bundle；android.view.KeyEvent；android.view.MotionEvent；android.widget.Toast；androidx.activity.addCallback；androidx.activity.compose.setContent；androidx.activity.viewModels……
- [新增文件] `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt:1`：本文件为本轮新增（dbb3bb8b^ 中不存在同名路径）
- [import 改动] `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt:3`：新增 import：io.legado.app.ui.book.read.page.ReaderDetailKind；io.legado.app.ui.book.read.page.ReaderDetailRequest；org.junit.Assert.assertEquals；org.junit.Assert.assertNull；org.junit.Test
- [跨包引用] `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt:-`：跨包 import 5 条：io.legado.app.ui.book.read.page.ReaderDetailKind；io.legado.app.ui.book.read.page.ReaderDetailRequest；org.junit.Assert.assertEquals；org.junit.Assert.assertNull；org.junit.Test

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：import 改动、新增文件
- 依据：验收结论不得写成 PASS；编译面以云端 clean 编译 + 单测全绿为准
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

## 八项销项

### 销项 1：注入点唯一且正确 —— PASS（静态成立）

**判据原句**：注入点唯一且正确；`currentUrl` 取自 `ReadBook.book?.bookUrl`（而非 `bookId` 或 `name`），比较 / 写入用同一变量；无第二处生产调用点。

**落点原文**（`app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:539-547`）：

```kotlin
override fun openReaderSheet(request: ReaderDetailRequest) {
    // 入口闸 / 快照采集 / 覆盖层挂载全部收口在 [ReaderSheetHost]；本回调只做转发，
    // 不在 Activity 内复制状态与窗口逻辑。
    // bookId 兜底注入（Q-843）：四个点字入口分散在页面渲染域 ContentTextView，本回调是
    // 全仓唯一收口点；在收口点按当前书 bookUrl 补注入，避免逐个改入口四处重复、也不越界
    // 触碰页面渲染域。注入纯规则在文件内 [withBookIdFallback]，纯 JVM 可测、不持宿主。
    val bookUrl = ReadBook.book?.bookUrl
    readerSheetHost.open(withBookIdFallback(request, bookUrl))
}
```

**纯规则函数原文**（`InkReadActivity.kt:571-577`）：

```kotlin
internal fun withBookIdFallback(
    request: ReaderDetailRequest,
    bookUrl: String?,
): ReaderDetailRequest {
    val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request
    if (!request.bookId.isNullOrBlank()) return request
    return request.copy(bookId = currentUrl)
}
```

**取数核对**：
- 取数字段：`ReadBook.book` 类型为 `Book?`（`app/src/main/java/io/legado/app/model/ReadBook.kt:167` `var book: Book? = null`）；`Book.bookUrl` 为主键字符串（`app/src/main/java/io/legado/app/data/entities/Book.kt:43` `override var bookUrl: String = ""`），`Book.name` 在 `Book.kt:55`，本单未取 `name`；`Book` 实体无 `bookId` 字段，请求侧 `bookId` 契约口径即 bookUrl（`app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt:43`「当前阅读书标识（bookUrl）」）。
- 同一变量链：局部 `bookUrl`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 545 行）→ 形参 `bookUrl`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 573 行）→ `currentUrl`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 575 行，`takeIf` 判空后唯一派生）→ `copy(bookId = currentUrl)`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行），比较与写入均用 `currentUrl`，无第二来源。
- 调用点 grep（`grep -rn "withBookIdFallback" app/src/main --include=*.kt`）：

```
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:544:        // 触碰页面渲染域。注入纯规则在文件内 [withBookIdFallback]，纯 JVM 可测、不持宿主。
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:546:        readerSheetHost.open(withBookIdFallback(request, bookUrl))
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:571:internal fun withBookIdFallback(
```

生产代码调用点仅 :546 一处；:544 为 KDoc 方括号散文引用，非调用；测试件内 4 处调用为 JVM 用例直达，不构成生产第二入口。全仓 `readerSheetHost.open` / `readerSheetState.open` 生产调用点仅 `InkReadActivity.kt:546` 与旧壳 `ReadBookActivity.kt:1617`（旧壳未注入，见新发现 N3）。

### 销项 2：四分支测试真值 —— PASS（附小缺口 N1）

**判据原句**：逐条读 5 个 `@Test`，覆盖「null+url 非空→覆盖」「空白+url 非空→覆盖」「已有值→不覆盖」「url null/空白→保持原值不写空串」；断言须为具体字符串值，禁止恒真。

**测试件**（`app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`，55 行，5 个 `@Test`，:23 / :29 / :35 / :44 / :50）逐条核对：

| # | 行 | 输入 bookId | 输入 url | 断言原文 | 分支 | 判定 |
|---|---|---|---|---|---|---|
| 1 | :25-26 | `null` | `https://legado.local/book/lugu` | `assertEquals("https://legado.local/book/lugu", result.bookId)` | null + 非空 url → 覆盖 | 成立，具体值断言 |
| 2 | :31-32 | `"  "` | `https://legado.local/book/lugu` | `assertEquals("https://legado.local/book/lugu", result.bookId)` | 空白 + 非空 url → 覆盖 | 成立，具体值断言 |
| 3 | :37-41 | `https://legado.local/book/other` | `https://legado.local/book/lugu` | `assertEquals("https://legado.local/book/other", result.bookId)` | 已有非空值 → 不覆盖 | 成立，锁定保留原值 |
| 4 | :46-47 | `null` | `null` | `assertNull(result.bookId)` | url null → 保持 null | 成立，非恒真 |
| 5 | :52-53 | `null` | `"   "` | `assertNull(result.bookId)` | url 纯空白 → 保持 null | 成立，非恒真 |

- 无 `assertTrue(true)` / 无反射 `::class.members` / 无 `readText()` 整文件断言；`check-test-assert-truth.py` 输出 `PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）`。
- 缺口（N1 待裁）：分支 4 / 5 只锁了「bookId=null 在空白 url 下保持 null」；「bookId 为非空原值 + url null / 空白 → 原值保留」一例未写用例。生产规则 :575 早退不触 copy，逻辑上原值保留，但缺断言锁定，属测试覆盖小缺口，不构成本单判低。

### 销项 3：空串风险 —— PASS（无空白串写入路径）

**判据原句**：`request.copy(bookId = currentUrl)` 在 `currentUrl` 空白时是否会被执行；若会写空白串判 FAIL。

**落点原文**：`InkReadActivity.kt:575` `val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request`。

**结论**：`currentUrl` 经 `takeIf { it.isNotBlank() }` 过滤，null / 纯空白时直接 `return request` 早退，**不会执行到 :577 的 copy**；copy 仅在 `currentUrl` 非空白且 `request.bookId` 为 null / 纯空白（:576）时发生。请求 `bookId` 不会从本路径得到空白串。

下游口径一致性：换书闸 `ReaderSheetHost.kt:150` 用 `isNullOrBlank()` 判（空白串与 null 等价）；时间轴 `PersonSheetSections.kt:219` 同样 `takeIf { it.isNotBlank() }` 后落 `==` 等值比对。本路径既不写 null 也不写空白串，两种下游口径均不会出现「null 与空串不一致」的错位。

### 销项 4：禁止域零改动 —— PASS

**判据原句**：`ContentTextView.kt`、`ReaderSheetHost.kt`、`ReaderSheetState.kt`、`page/ReaderDetailRequest.kt` 必须 diff 0 行；四处构造点仍在 `ContentTextView.kt:585/619/632/1361` 且未新增 `bookId =` 入参。

**命令 + 输出**（`git diff dbb3bb8b^ dbb3bb8b -- <file> | wc -l`）：

```
--- app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
0
--- app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt
0
--- app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetState.kt
0
--- app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
0
```

提交全量 name-only 仅 6 项：上述 2 个 app/src 文件 + 修复报告 + 锚点卡 + 队列 + 台账（`git diff --name-only dbb3bb8b^ dbb3bb8b`），禁止域四文件不在其中。

**四处构造点回证**（`app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt`）：

```
585:                                                ReaderDetailRequest(   // YEAR
619:                                                        ReaderDetailRequest( // PERSON
632:                                                        ReaderDetailRequest( // PLACE
1361:                    ReaderDetailRequest(                       // CHAR
```

逐点参数核对（:585-589 / :619-624 / :632-636 / :1361-1364）：四处均无 `bookId =` 入参；`grep -n "bookId" ContentTextView.kt` 零命中（退出码 1），构造参数未增删。

### 销项 5：二阶影响消费者核对 —— PASS（时间轴为规格收口，非回退）

**判据原句**：`grep -rn "request.bookId" app/src/main/java/io/legado/app/ui/book/read/ink/`，除 `PersonSheetSections.kt` 时间轴一处外核对其余命中性质；对照切片-11 §5.2 ③ 原文判断收口还是回退。

**grep 全输出**（`.bookId` 含规则自身与透传 / 落盘）：

```
InkBubble.kt:188:                val n = records.count { it.bookId == bookUrl }
InkReadActivity.kt:576:    if (!request.bookId.isNullOrBlank()) return request
PersonSheetSections.kt:130: * @param request ...[request.personId] / [request.bookId] 可为 null 回退称呼与当前书。
PersonSheetSections.kt:219:    val bookId = request.bookId?.takeIf { it.isNotBlank() }
PersonSheetSections.kt:221:    val inBook = records.filter { bookId.isEmpty() || it.bookId == bookId }
ReaderSheetHost.kt:112:        outState.putString("$STATE_PREFIX.bookId", request.bookId)
ReaderSheetHost.kt:147:        val savedBookId = bundle.getString("$STATE_PREFIX.bookId")
ReaderSheetHost.kt:167:            bookId = savedBookId,
ReaderSheetOverlay.kt:116:        bookId = request.bookId,
```

**消费者分类**：
- 业务消费仅一处：`PersonSheetSections.kt:219-221` 时间轴过滤。
- 持久化搬运：`ReaderSheetHost.kt:112`（落盘）/ `:147`（回读）/ `:167`（重建装配），状态序列化透传，非业务判定。
- 链路透传：`ReaderSheetOverlay.kt:116` 就地切人时 `bookId = request.bookId` 随新请求延续同一本书。
- 规则自身：`InkReadActivity.kt:576`；`InkBubble.kt:188` 用的是本地 `bookUrl` 计数（气泡层出场计数），不读 `request.bookId`。

**时间轴上下文**（`PersonSheetSections.kt:216-222`）：

```kotlin
val records = runCatching { resolver.appearancesOf(name) }.getOrElse { emptyList() }
val bookId = request.bookId?.takeIf { it.isNotBlank() }
    ?: runCatching { resolver.currentBookId() }.getOrNull().orEmpty()
val inBook = records.filter { bookId.isEmpty() || it.bookId == bookId }
```

兜底源 `resolver.currentBookId()` 实现于 `PersonSheetSections.kt:105` `= ReadBook.book?.bookUrl`。注入前 `request.bookId` 恒 null，时间轴靠渲染瞬间再读 `ReadBook` 兜底；注入后优先用打开瞬间锚定的 bookUrl，兜底源仍保留为第二道。

**规格对照**：`docs/落文-规格切片/切片-11-半屏Sheet.md:22` 逐字原文「③ 本书时间轴（竖排时间线：首次出场→关键事迹→末次）」。段名即「本书时间轴」，按当前书过滤是规格目标口径；契约 `ReaderDetailRequest.kt:43`「空则跨书保留」与 app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt 第 221 行 `bookId.isEmpty()` 跨书分支只是当前书不可定位时的退化兜底。**判定：收口，不是回退**——稳态下请求锚点与 `resolver.currentBookId()` 同源同口径，过滤结果与既有兜底路径一致；跨书混排只在锚点与兜底皆空时出现，与既有契约一致。

其余分段核对：① 本段行为（`actionLine`）、② 本段同场（`castSection`）、④ 档案（`archiveSection`）、⑤ 同名候选（`doubletSection`）均不读 `request.bookId`（写码报告 §4.2 主张经 grep 复核成立）。

### 销项 6：链路可达性同源口径 —— PASS（配置变更重建可达；冷启动除外）

**判据原句**：`ReaderSheetHost.kt:150` 两侧取值原文与本单注入是否同源同口径；同源则判「Q-838 恢复链路现在真的可达（除冷启动）」，不同源判 FAIL。

**闸体原文**（`ReaderSheetHost.kt:147-151`）：

```kotlin
val savedBookId = bundle.getString("$STATE_PREFIX.bookId")
val currentBookUrl = ReadBook.book?.bookUrl
// 换书闸：当前书锚点缺失 / 落盘 bookId 缺失 / 两侧不一致，任一命中放弃恢复并清态。
if (currentBookUrl.isNullOrBlank() || savedBookId.isNullOrBlank() || savedBookId != currentBookUrl) {
    state.releaseOnHostDestroy()
    return
}
```

**同源核对**：
- 落盘来源：`ReaderSheetHost.kt:112` `outState.putString("$STATE_PREFIX.bookId", request.bookId)`；注入后 `request.bookId` = 打开瞬间 `ReadBook.book?.bookUrl`（`InkReadActivity.kt:545`）。
- 恢复侧当前书：`ReaderSheetHost.kt:148` `ReadBook.book?.bookUrl`，与注入取数同一对象、同一字段、同一字符串口径；比对为 `savedBookId != currentBookUrl` 严格字符串相等。
- 注入前链路（断）：四入口不填 bookId → `state.request.bookId = null` → :112 落盘 null → :147 取回 null → :150 `isNullOrBlank()` 命中清态 return，永不 open。注入后链路（通）：bookUrl 非空时 `request.bookId` 非空落盘 → 恢复侧两侧相等放行 → :172 `state.open(request, captureReaderSnapshot())` 回灌。

**判定：同源同口径，Q-838 配置变更（旋转）重建链路现在真的可达。** 残留边界：冷启动 / 进程死亡重建时 `ReadBook` 单例尚未加载，`currentBookUrl` 为空仍被闸拦截（设计如此，属 Q-838 N-2 在册项，见 N2）。

### 销项 7：规模与门禁机检 —— PASS（含一条仓库级备注）

**规模**（`wc -l`）：

```
578 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
 55 app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt
```

生产件 578 ≤ 600 行门禁；改前 552、改后 578，净增 26（numstat `27 1`），与报告预算一致。

**机检原文输出**：

```
### kotlin-syntax-lint.py（两文件）
KOTLIN-LINT: PASS（2 个文件）   exit=0

### acceptance-evidence.py --rev dbb3bb8b --paths <两文件>
结论：有条件通过（编译面待 CI）   exit=0（证据块见上节原样贴入）

### check-ext-imports.py
✓ 扩展函数 import 齐全   exit=0

### check-problem-finding.py docs/修复-Q-843-补bookId注入.md
PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）   exit=0

### check-test-assert-truth.py <测试件>
TEST-ASSERT-TRUTH: PASS（扫描 1 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）   exit=0

### check-report-fields.py docs/修复-Q-843-补bookId注入.md
PASS docs/修复-Q-843-补bookId注入.md
REPORT-FIELDS: PASS（1 份，0 份不合格）   exit=0

### check-anchor-card.py docs/锚点/Q-843-补bookId注入.md
── docs/锚点/Q-843-补bookId注入.md  → 豁免
汇总: PASS=1 FAIL=0（共 1 份）   exit=0
```

**四机检补跑**（验收必读 §8）：`cross-module-guard.py` `GUARD: PASS（含 WARN，需人工核）`；`check-combo-coverage.py` `COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）`；`debt-ratchet.py` 输出 `FAIL 债务增长：wip 由 2 增到 3`——经 `check-frankenstein.py` 复核，wip 计数为 git 分支名清单（`wip/engine-terrain-pack`、`wip/q549-q553-20261129`、`wip/继承半成品-1124`，三分支均标 [在册]），与本单两文件零命中（`InkReadActivity` / `ReaderSheetBookIdTest` 无 frankenstein 命中），属仓库级基线漂移，非本单引入；处置见 N6。

### 销项 8：隐藏副作用与热路径评估 —— 可接受，无需优化

**判据原句**：新增 26 行是否引入对象分配 / 每次点字都 copy；`ReaderDetailRequest` 是 data class，copy 新建实例；评估「点字 → Sheet 弹出」热路径影响；说明链路中是否已有等价拷贝。

**逐语句开销**：
- `val bookUrl = ReadBook.book?.bookUrl`（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt 旧记第 545 行）：单例属性读 + 可空取值，无对象分配。
- `withBookIdFallback` 早退路径：`currentUrl` 为空 或 `request.bookId` 已有非空值时 `return request` 原引用返回，**不 copy、不新建实例**。
- copy 路径（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行）：`ReaderDetailRequest` 为 `data class`（`ReaderDetailRequest.kt:55` 起），copy 做一次浅拷贝，新建 1 个 10 字段实例 + 引用复制；仅在 bookId 缺失 / 空白且 bookUrl 非空时发生一次。

**热路径定性**：本回调在「点字 → Sheet 弹出」离散动作上触发一次，不在滚动 / 翻页 / 帧绘制循环内；一次浅拷贝相对同路径既有开销（`captureReaderSnapshot()` 快照采集、`resolver.appearancesOf` 出场查询、Compose 覆盖层组合）可忽略，无每帧分配。

**既有等价拷贝核对**：链路中本就存在请求实例构造——就地切人 `ReaderSheetOverlay.kt:110-123` 新建 `ReaderDetailRequest`（:112）；恢复路径 `ReaderSheetHost.kt:154-169` 重建装配请求；`state.open` 仅存引用不拷贝（`ReaderSheetState.kt:127-146`，`this.request = request`）。本单新增的浅拷贝与既有分配形态一致，未引入新的分配层。

**结论：可接受，无需优化。** 唯一理论优化点是「已有 bookId 时避免函数调用栈」，但 JVM 内联 + 早退路径下收益为零，不做。

## 改坏推演（如果这里错了，CI / 运行期会怎么红）

- **取数字段写错（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt 旧记第 545 行 误取 `name` 或别书 id）**：`Book.name` / `bookUrl` 同为 `String`，编译期不红；但恢复闸 `ReaderSheetHost.kt:150` 走 `savedBookId != currentBookUrl` 字符串相等，两侧字段不一致即恒不等，运行期重建后 Sheet 仍永不恢复（表现为 Q-838 旧病复发，非编译红）。本单销项 1 已回源字段链 `ReadBook.kt:167` → `Book.kt:43`。
- **判空 guard 漏接（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 575 行 早退分支被删）**：空白 / null `bookUrl` 会直落到 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行 把空白串写入 `bookId`；编译不红，时间轴 app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt 第 221 行 `it.bookId == bookId` 等值比对与闸 app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetHost.kt 第 150 行 `isNullOrBlank()` 口径错位。
- **纯规则签名拖入 Android 类型**：若形参 / 局部引用 `Activity` / `Context`，测试件纯 JVM classpath 加载顶层函数所属类时触发类加载缺失（`NoClassDefFoundError` / Android 桩不可用），单测期红；当前签名仅 `ReaderDetailRequest`（纯数据类）+ `String?`，证据包第 3 节已列测试件 5 条 import。
- **漏 import 或参数名拼错**：测试件 `ReaderDetailKind` / `ReaderDetailRequest` 漏引 → 编译 `Unresolved reference`；app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行 copy 实参名误写（如 `bookid`）→ 编译报无对应形参；现 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行 `bookId = currentUrl` 对齐契约字段名 `ReaderDetailRequest.kt:55`。
- **data class 假设不成立**：若 `ReaderDetailRequest` 日后被改为普通类（去 `data` 修饰），app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 577 行 `copy(...)` 编译直接红 `Unresolved reference 'copy'`；现定义为 `data class`（`ReaderDetailRequest.kt:55` 起）。

## 自查反例（方案可能错在哪 + 每条兜底复核）

1. **打开瞬间 `ReadBook.book` 恰为 null**（换书 / 退出中 / 章节未载完）：`bookUrl` 为 null，注入退化为原样转发，bookId 保持 null。复核兜底：时间轴有第二道 `resolver.currentBookId()`（`PersonSheetSections.kt:219-220`）；换书闸当前书为空时按既有口径清态，不显示别书 Sheet；全程不抛异常、不留半态。该退化窗口与 Q-838 N-2 同属「当前书不可定位」边界，本单不硬填假锚点。
2. **bookUrl 为纯空白串 / 损坏 URL**：app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 575 行 `takeIf { isNotBlank() }` 按 null 处理，不把空白锚点写进请求污染下游 `==` 等值判定；测试 app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt 旧记第 50-53 行 锁定此路径 bookId 仍为 null。
3. **请求自带 bookId 与当前书不一致**：规则第 2 条（app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 576 行）不覆盖，原样保留既有锚点。注入只兜底「缺失」，不纠「既有错锚」；若后续发现装配层错锚，另立单在装配层校验，不在收口点抢既有值。
4. **打开后、渲染前用户切到别书**（极端竞态）：请求锚点仍是打开瞬间旧书 bookUrl。复核兜底：重建恢复路径由换书闸 :150 拦截别书 Sheet；在场会话内 B21 / B20 入口闸拒收新请求（`ReaderSheetHost.kt:50-52`、`ReaderSheetState.kt:127-146`），不切换负载。
5. **纯函数落在 Activity 文件内，JVM 单测类加载拖入 Android 类型**：函数签名仅 `ReaderDetailRequest`（纯数据类，`ui.book.read.page` 包）与 `String?`，无 Context / Activity 引用；Kotlin 顶层声明编译为独立 `InkReadActivityKt` 类。低概率风险留待 CI classpath 实测；备选落点为 `ReaderSheetState.kt` 侧纯件，迁函数不动调用点。
6. **假设本单把 bookId 口径接错源（取了 name / 别书 id）**：反证已在销项 1 逐字段核对——取数 `ReadBook.book?.bookUrl`（`ReadBook.kt:167` → `Book.kt:43`），与落盘 / 恢复两侧同字段；若取错源，闸 :150 字符串相等必不成立，静态可回源。

## 守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：`docs/机制-总控必读.md=87ee0e769078`；`docs/机制-子代理必读.md=393f2d9f249f`；`docs/机制-验收代理必读.md=aed62135458c`；`docs/机制-文档子代理必读.md=1ff00f6633c3`；`docs/规范-工作模范样板.md=6ed1f64fac43`。
- 逐字引用 1（`docs/机制-验收代理必读.md:10`）：「**不采信写码方的自评**：它说"已验证"不算证据；它给的计数要你自己重算。」——本单行数 / 命中数 / 用例数均由验收代理重算，未采信报告自述。
- 逐字引用 2（`docs/机制-验收代理必读.md:66`）：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」——八条销项均附 `文件:行` 或真实命令输出。
- 逐字引用 3（`docs/机制-验收代理必读.md:89`）：「**硬规**：凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」——本单含新增测试文件 + 新增 import，总结论判有条件通过，未判 PASS。
- 逐字引用 4（`docs/机制-验收代理必读.md:95`）：「**开工第一步**：执行 `python3 data_scripts/acceptance-evidence.py --paths <本单改动文件...>`（历史单回归加 `--rev <sha>`），把脚本输出的 Markdown 证据块**原样**贴进验收报告；未贴证据块的验收单判低。」——证据块已在本报告「验收证据包」节原样贴入，`--rev dbb3bb8b` 指向被验提交。
- 适用条款：§1 独立性（写码方结论仅作待验主张，计数全部重算）；§2 逐字对照（切片-11 §5.2③、`ReaderDetailRequest` 契约字段、闸体判据逐字比对）；§3 自己取数（`wc -l` / grep / 脚本输出均自跑）；§4 判据分层（本单止于 L1 静态，L2 编译 + 单测留 CI）；§7 每条销项带证据；§8 四机检 + 五类陷阱（死装饰 / 测试假绿 / 语义漂移 / 双源 / 未验证造假）逐条过；§9 编译面风险清单已列（见证据包第 3 节）；§11 `--rev` 提交验收口径（rev 与任务书 commit 逐字一致，未跑工作区模式刷结论）。

## 新发现问题

1. **状态：待裁**。测试分支缺口：「bookId 为非空原值 + bookUrl 为 null / 纯空白 → 原值保留」一例未写 `@Test`；现行空白 url 两例（app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt 旧记第 44-48 行 / app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt 旧记第 50-54 行）只断言 null 保持 null。生产规则 app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt::withBookIdFallback 旧记第 575 行 早退不触 copy，逻辑成立但缺断言锁定，建议后续补一例 `assertEquals(原值, result.bookId)`。
2. **状态：已入队**。冷启动 / 进程死亡重建（非配置变更）时 `ReadBook` 单例尚未加载，在场 Sheet 请求无磁盘 / 数据库持久化回位槽位；Q-838 N-2 已在册，本单不重复派，待请求持久化链路单处置。
3. **状态：待裁**。旧壳 `ReadBookActivity.kt:1615-1618` 转发链路同样原样透传 request，未补同口径 bookId 注入（已静态复核：:1617 `readerSheetState.open(request, captureReaderSnapshot())`）。旧壳属待下线遗产（B4-31 批次）：随下线一并移除，还是先补注入保持两套宿主口径一致，请总控裁定。
4. **状态：已闭环**。本单门禁机检：`kotlin-syntax-lint` / `acceptance-evidence` / `check-ext-imports` / `check-problem-finding` / `check-test-assert-truth` / `check-report-fields` / `check-anchor-card` / `check-combo-coverage` / `cross-module-guard` 均 PASS；①②④⑤段与切人链路 bookId 消费面核对完毕，不读 / 透传关系明确。
5. **状态：待裁**。`debt-ratchet.py` 仓库级 FAIL：wip 半成品分支计数基线 2 → 3，三分支均在册留档；与本单两文件零命中，非本单引入。请总控裁定是 `--upgrade-baseline` 上调基线还是清理已清留档分支，避免棘轮长期假红。
