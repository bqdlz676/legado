锚点卡：docs/锚点/Q-843-补bookId注入.md
任务号: Q-843
线=功能 F（不改配色 / 间距 / 动效 / 文案；只在 `openReaderSheet` 唯一收口点补 bookId 兜底注入）
改动文件: 改 `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`；新增测试 `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`；本单 docs（锚点卡 + 队列 / 台账各一行）。
未验证项: 未本地编译、未跑 JVM 单测、未真机运行（禁本地编译红线）；编译 / 运行期 / 组合期真值以云端 CI 为准；开工基线 `git rev-parse --short HEAD` = `85f1a18b`，收工时 HEAD = `6a9a2054`（队列 / 台账追加行被环境自动提交扫入 HEAD；本单全程未手动 add / commit / push，生产件仍为工作区改动、测试件与本单 docs 未跟踪）；生产件改前 552 行、改后 578 行（净增 26，预算 ≤48），测试件 55 行。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：Q-838 N-1 收口——四个点字入口分散在页面渲染域 `ContentTextView.kt:585/619/632/1361`，构造 `ReaderDetailRequest` 时均未填 `bookId`，导致 `ReaderSheetHost.kt:150` 换书闸的 `savedBookId` 恒为 null、恒走清态 return，重建后 Sheet 永不恢复。本单不改渲染域四个入口，在新壳唯一收口回调 `InkReadActivity.openReaderSheet`（:539）按当前书 `ReadBook.book?.bookUrl` 补注入：bookUrl 非空且请求 bookId 为 null / 纯空白时 `copy(bookId = bookUrl)` 转发，已有非空值不覆盖，bookUrl 缺失 / 空白时原样转发不写空串。注入纯规则抽为同文件顶层 `internal fun withBookIdFallback(request, bookUrl)`，签名不持任何 Android 类型，JVM 单测可直接断言。kotlin-syntax-lint 两文件 PASS；check-test-assert-truth PASS；check-ext-imports 齐全；孤儿入口 0。

## 一、任务与范围

已实测背景（Q-838 独立验收判出的 N-1，已取证，不重新论证）：
- 上游四个点字入口 `ContentTextView.kt:585`（YEAR）/ `:619`（PERSON）/ `:632`（PLACE）/ `:1361`（CHAR）构造 `ReaderDetailRequest` 时都没填 `bookId`；`InkReadActivity.openReaderSheet`（原 :539-543）只做 `readerSheetHost.open(request)` 原样转发，`ReaderSheetOverlay` 只透传。
- 结果一：`savedBookId` 恒为 null → 换书闸 `ReaderSheetHost.kt:150` 恒走 `isNullOrBlank()` 清态 return → 重建后 Sheet 永远不恢复，Q-838 功能实际不可达。
- 结果二：`ReaderDetailRequest.kt:43` 契约写明「人物时间轴按当前书过滤出场，空则跨书保留」；空 bookId 时时间轴退化为跨书混排别书出场，属既有口径缺陷。

本单文件域（铁律：只碰 1 个生产件 + 1 个测试件 + 本单 docs）：
1. `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt`：收口点补注入 + 同文件纯规则函数。
2. `app/src/test/java/io/legado/app/ui/book/read/ink/ReaderSheetBookIdTest.kt`：JUnit4 纯 JVM，5 例具体值断言。

硬约束核对：不改 `ContentTextView.kt`（页面渲染域）；不改 `ReaderSheetHost.kt` / `ReaderDetailRequest.kt` 既有字段与注释口径；不改任何显示文案；不 import internal 符号；不内联 8 位十六进制色值；单文件 ≤600 行；禁本地编译；不 commit 不 push。

## 二、改前 / 改后对照（文件:行 + 原文）

### 2.1 `InkReadActivity.kt` 收口回调（原 :539-543 → 现 :539-547）

- **改前**（原 :539-543）：
  ```kotlin
  override fun openReaderSheet(request: ReaderDetailRequest) {
      // 入口闸 / 快照采集 / 覆盖层挂载全部收口在 [ReaderSheetHost]；本回调只做转发，
      // 不在 Activity 内复制状态与窗口逻辑。
      readerSheetHost.open(request)
  }
  ```
- **改后**（现 :539-547）：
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
- 口径说明：`ReadBook.book?.bookUrl` 取数与同文件 :299（`ReadBook.book?.bookUrl.orEmpty()`）、:368（`ReadBook.book ?: return`）同源，不引入第二份书状态镜像。

### 2.2 纯规则函数（新增，现 :558-578，文件顶层、companion 之后）

- **改前**：无此符号。
- **改后**（现 :558-578）：
  ```kotlin
  /**
   * bookId 兜底注入纯规则（Q-843；纯 JVM 可测，签名不持 Activity / Context / 任何 Android 类型）。
   *
   * 〔为什么收口在转发点而非四个入口〕
   * 点字请求由页面渲染域 `ContentTextView` 四处构造（YEAR / PERSON / PLACE / CHAR），
   * 逐个填 `bookId` 既扩面又会与页面渲染域冲突；`openReaderSheet` 是这些入口抛向宿主的
   * 唯一收口回调，在此一处补注入即覆盖全部入口，渲染域代码零改动。
   *
   * 〔规则〕
   * 1. 当前书 `bookUrl` 非空、请求 `bookId` 为 null 或纯空白 → 用 bookUrl 覆盖；
   * 2. 请求 `bookId` 已有非空值 → 原样保留，不覆盖；
   * 3. `bookUrl` 为 null 或纯空白 → 请求原样转发，`bookId` 保持原值（含 null），不写入空串。
   */
  internal fun withBookIdFallback(
      request: ReaderDetailRequest,
      bookUrl: String?,
  ): ReaderDetailRequest {
      val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request
      if (!request.bookId.isNullOrBlank()) return request
      return request.copy(bookId = currentUrl)
  }
  ```
- 三分支真值表：

  | 请求 bookId | bookUrl | 结果 bookId |
  |---|---|---|
  | null | 非空 | bookUrl（注入） |
  | `"  "` 纯空白 | 非空 | bookUrl（覆盖空白） |
  | 已有非空值 | 任意 | 原值（不覆盖） |
  | null | null / `"   "` | null（原样，不写空串） |

### 2.3 测试件（新增 `ReaderSheetBookIdTest.kt`，55 行，5 例）

- `:24-27` 夹具 `req(bookId)`：`ReaderDetailRequest(kind = PERSON, token = "孔子", bookId = bookId)`。
- 五例：null + 非空 url → 等于 url；空白串 + 非空 url → 覆盖为 url；已有值 → 保留原值；bookUrl null → bookId 保持 null；bookUrl 纯空白 → bookId 保持 null。全部 `assertEquals` / `assertNull` 具体值断言，无恒真断言。

## 三、grep 证据（真实输出）

任务指定回证：

```
$ grep -n "bookId" app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
542:        // bookId 兜底注入（Q-843）：四个点字入口分散在页面渲染域 ContentTextView，本回调是
559: * bookId 兜底注入纯规则（Q-843；纯 JVM 可测，签名不持 Activity / Context / 任何 Android 类型）。
563: * 逐个填 `bookId` 既扩面又会与页面渲染域冲突；`openReaderSheet` 是这些入口抛向宿主的
567: * 1. 当前书 `bookUrl` 非空、请求 `bookId` 为 null 或纯空白 → 用 bookUrl 覆盖；
568: * 2. 请求 `bookId` 已有非空值 → 原样保留，不覆盖；
569: * 3. `bookUrl` 为 null 或纯空白 → 请求原样转发，`bookId` 保持原值（含 null），不写入空串。
576:    if (!request.bookId.isNullOrBlank()) return request
577:    return request.copy(bookId = currentUrl)
```

页面渲染域零改动回证：

```
$ grep -n "bookId" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
（退出码 1，零命中）

$ grep -n "ReaderDetailRequest(" app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt
585:                                                ReaderDetailRequest(
619:                                                        ReaderDetailRequest(
632:                                                        ReaderDetailRequest(
1361:                    ReaderDetailRequest(
```

bookId 消费面回证（人物五段内仅 ③ 时间轴读 `request.bookId`）：

```
$ grep -n "request.bookId" app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
130: * @param request 点字详情请求；[request.personId] / [request.bookId] 可为 null 回退称呼与当前书。
219:    val bookId = request.bookId?.takeIf { it.isNotBlank() }
```

新符号接线自证：

```
$ grep -rn "withBookIdFallback" app/src/main --include=*.kt
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:546:        readerSheetHost.open(withBookIdFallback(request, bookUrl))
app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:571:internal fun withBookIdFallback(
```

`git diff --numstat`（生产件；测试件为未跟踪新文件）：

```
27	1	app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt
```

## 四、二阶影响（逐条结论）

### 4.1 ③ 时间轴：从「跨书保留」变为「只当前书」——是规格期望收口，不是回退

- 消费点：`PersonSheetSections.kt:219-221`
  ```kotlin
  val bookId = request.bookId?.takeIf { it.isNotBlank() }
      ?: runCatching { resolver.currentBookId() }.getOrNull().orEmpty()
  val inBook = records.filter { bookId.isEmpty() || it.bookId == bookId }
  ```
- 规格切片依据：`docs/落文-规格切片/切片-11-半屏Sheet.md:22` 原文「③ 本书时间轴（竖排时间线：首次出场→关键事迹→末次）」——段名即「本书时间轴」，按当前书过滤是规格目标口径；契约 `ReaderDetailRequest.kt:43`「空则跨书保留」与装配层 `PersonSheetSections.kt:211`「当前书不可定位时跨书保留」写明的跨书保留，只是当前书不可定位时的退化兜底，不是目标口径。
- 变化判定：注入后正常路径 `request.bookId` 非空，时间轴按请求锚点的当前书过滤；这是向规格「本书时间轴」口径收口。稳态下 `resolver.currentBookId()`（`DefaultPersonSheetResolver` :105 = `ReadBook.book?.bookUrl`）与请求锚点同源，过滤结果与既有兜底路径一致，不构成回退。
- 残留退化路径：`request.bookId` 为空时仍回退 `resolver.currentBookId()`；两者皆空才 `bookId.isEmpty()` 跨书保留（:221），与既有契约口径一致，未改下游过滤逻辑。
- 竞态口径：若打开瞬间与渲染瞬间 `ReadBook.book` 发生切换，过滤以请求锚点（打开瞬间的 bookUrl）为准，与 `ReaderSheetHost.kt:150` 换书闸两侧 bookUrl 比对口径一致；不靠实时单例读数纠锚。

### 4.2 ① 本段行为 / ② 本段同场 / ⑤ 同名候选：不受影响（不读 bookId，grep 证据）

- **① 本段行为** `actionLine`（`PersonSheetSections.kt:171-179`）：只读 `request.excerpt` / `request.detail` 截首句，函数体无 `bookId` 引用；grep `request.bookId` 全文件仅 :219 一处代码命中。不受影响。
- **② 本段同场人物** `castSection`（`PersonSheetSections.kt:189-209`）：入参为 `resolver / selfId / name`，走 `resolver.coAppeared(key, CAST_LIMIT)` 共现，不接收 `request`、不读 bookId。不受影响。
- **⑤ 同名的其他 N 人** `doubletSection`（`PersonSheetSections.kt:311-335`）：入参为 `resolver / name / selfId`，走 `resolver.candidatesOf(name)` 后按 `personId != selfId` 剔本人，不读 bookId。不受影响。
- 附带核对 **④ 档案** `archiveSection`（:253-284）：只读 `request.token` 与 `profile` 六字段，不读 bookId；不受影响。
- 切人链路顺带核对：`ReaderSheetOverlay.kt:116` 就地切人时 `bookId = request.bookId` 随新请求透传；注入后初始请求带当前书锚点，切人后锚点延续同一本书，时间轴继续按本书过滤，不出现切人后跨书混排。

### 4.3 换书闸恢复链路：本单后真正打通；冷启动 / 进程死亡仍不解（Q-838 N-2 已入队）

- 注入前链路（断）：四入口无 bookId → `state.request.bookId = null` → `saveRestoreState` `ReaderSheetHost.kt:112` 落盘 null → 恢复侧 :147 `savedBookId` 取回 null → :150 `savedBookId.isNullOrBlank()` 命中 → `releaseOnHostDestroy()` 清态 return，永不 open。
- 注入后链路（通）：`request.bookId = bookUrl` 非空 → :112 落盘非空 → :147 取回与 `currentBookUrl`（:148 `ReadBook.book?.bookUrl`）同口径 bookUrl → :150 两侧相等放行 → :172 `state.open(request, captureReaderSnapshot())` 回灌。两侧口径已由 Q-838 验收确认一致（均为 bookUrl），本单只补上游锚点，未改闸体。
- 仍不解的边界：冷启动 / 进程死亡重建时 `ReadBook` 单例尚未加载，在场请求无磁盘 / 数据库持久化槽位；此为 Q-838 N-2，已入队，本单不做、不扩面。

## 五、自查反例（方案可能错在哪 + 每条兜底）

1. **打开瞬间 `ReadBook.book` 恰为 null**（换书 / 退出中 / 章节尚未加载完成）：`bookUrl` 为 null，注入退化为原样转发，bookId 保持 null，恢复仍不可达。兜底：时间轴段还有第二层 `resolver.currentBookId()` 兜底（`PersonSheetSections.kt:219-220`）；换书闸在当前书为空时按既有口径清态，不显示别书 Sheet；全程不抛异常、不留半态。该退化窗口与 Q-838 N-2（冷启动无持久化）同属「当前书不可定位」边界，不靠本单硬填假锚点绕过。
2. **bookUrl 为纯空白串 / 损坏 URL**：`takeIf { it.isNotBlank() }` 判空，按 null 处理，不把空白锚点写进请求污染下游 `it.bookId == bookId` 等值判定；测试 :49-53 锁定此路径 bookId 仍为 null。
3. **请求自带 bookId 与当前书不一致**（外部链路显式指定了别书锚点）：规则第 2 条不覆盖，原样保留既有锚点。这是显式取舍——注入只兜底「缺失」，不纠「既有错锚」；若后续发现装配层错锚，另立单在装配层校验，不在收口点抢既有值。
4. **打开后、渲染前用户已切到别书**（极端竞态）：请求锚点仍是打开瞬间的旧书 bookUrl；兜底：重建恢复路径由换书闸 :150 拦截别书 Sheet；在场会话内 B20 入口闸拒收新请求（`ReaderSheetHost.kt:51`），不切换负载，与本注入无关。
5. **纯函数落在 Activity 文件内，JVM 单测类加载拖入 Android 类型**：函数签名仅 `ReaderDetailRequest`（纯数据类，`ui.book.read.page` 包）与 `String?`，无 Context / Activity 引用；Kotlin 顶层声明编译为独立 `InkReadActivityKt` 类，加载函数类不初始化 Activity 类。若 CI classpath 实测报同文件类加载问题（低概率），备选落点是 `ReaderSheetState.kt` 侧纯件（任务书许可的另一落点），迁函数不改动调用点。
6. **旧壳 `ReadBookActivity.kt:1615` 同口径未注入**：旧壳转发路径同样原样透传 request，未补 bookId。旧壳属待下线遗产（B4-31 批次），本单文件域不含它；是否先补注入见新发现问题待裁条目。

## 六、认知成本

- 接手者只需知道一条约定：点字请求进入宿主后，bookId 缺失一律在 `openReaderSheet` 收口点兜底补当前书 bookUrl；渲染域四个入口不感知 bookId 存在。
- 未新增抽象层 / 新状态源；纯规则函数与 `SheetGenerationPolicy` 同属「ink 包内纯规则」命名风格，可测性口径一致。
- 遗留认知债：旧壳 `ReadBookActivity` 转发链路未纳入本收口，下线前两套宿主并存，见新发现问题。

## 七、未验证项

- 未本地编译、未跑 JVM 单测（禁本地编译红线）；5 个新用例是否在 CI 绿、`ReaderDetailRequest.copy` 在测试 classpath 下是否如常，待云端 CI 组装级判定。
- 未真机运行；注入后旋转重建 Sheet 实际回灌、时间轴本书过滤的运行期表现未上设备复核。
- 旧壳路径未 sweep；其是否需要同口径注入登记在新发现问题待裁 / 入队。

## 八、守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 4：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:20）
- 逐字引用 5：「**Kotlin 语法预检必跑**：`python3 data_scripts/kotlin-syntax-lint.py <你的文件>` 必须 PASS。」（docs/机制-子代理必读.md:73）
- 适用条款：子代理必读 §0 R57 一条缺陷一单（只修 Q-843 这一条，跨模块问题记入第九节不动手）；§0 禁 git 写操作 / 禁本地编译；§0 文件域独占（只碰白名单 1 生产件 + 1 测试件 + 本单 docs，未删改工作区他人在途改动）；§1 证据链（改前改后对照 + grep 真实输出 + 未验证项显式声明）；§2 反例与边界（自查反例 6 条，每条带兜底）；§7.1 Kotlin 语法预检必跑；§7.2 单文件 ≤600 行（578 / 55 行）；§7.4 测试断言必须改坏会红（5 例均为具体字符串 / null 值断言，无恒真）；§7.5 新公开入口自证接线（`withBookIdFallback` 调用方 :546，孤儿清单 0）。

## 九、新发现问题

1. **状态：已入队**。冷启动 / 进程死亡重建（非配置变更）时 `ReadBook` 单例尚未加载，在场 Sheet 请求无磁盘 / 数据库持久化回位槽位；Q-838 N-2 已在册，本单不重复派，待后续请求持久化链路单处置。
2. **状态：待裁**。旧壳 `ReadBookActivity.kt:1615` 转发路径未补同口径 bookId 注入；旧壳下线批次（B4-31）是随下线一并移除，还是先补注入保持两套宿主口径一致，请总控裁定。
3. **状态：已闭环**。本单两文件门禁：`kotlin-syntax-lint` PASS（2 文件）；`check-test-assert-truth` PASS（REFLECT / RAWSOURCE / EMPTYASSERT 零命中）；`check-ext-imports` 齐全；`check-orphan-entries.py --list` 无孤儿入口。
4. **状态：已处置**。①②④⑤段经 grep 核对不读 `request.bookId`，既有 `PersonSheetSectionsTest` 夹具与断言零改动；`ReaderDetailRequest` 契约字段、`ReaderSheetHost` 闸体、`ReaderSheetState` 纯层签名零变化。
