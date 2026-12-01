# 验收-复核-Q821 人物 Sheet 五段（切片-11 §5.2，排布 V / 装配 F 分层）

锚点卡：docs/锚点/Q-821-人物Sheet五段.md（只读）
规格原文：docs/落文-规格切片/切片-11-半屏Sheet.md §5.2（L18-L26，逐字对照）

## ANCHOR-ACK

1. 任务首行逐字：开工必读 `docs/机制-验收代理必读.md` → `docs/规范-工作模范样板.md` → `docs/锚点/Q-821-人物Sheet五段.md` → `docs/落文-规格切片/切片-11-半屏Sheet.md` §5.2；只判不改，预算 ≤60。被验仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，任务书称被验提交 `6c1502d9`（父 `9f82bb30`）；被验三文件：新增 `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`、改 `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`、改 `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`。
2. 绝对路径：
   - /home/user/Doubao/chats/38454122521460994/legado/docs/验收-复核-Q821-人物Sheet五段.md（本报告）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/锚点/Q-821-人物Sheet五段.md（规格锚点卡，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/docs/落文-规格切片/切片-11-半屏Sheet.md（规格原文，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt（被验，只读）
   - /home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt（被验，只读）
3. 边界声明：实测 `6c1502d9` 父提交为 `b36acada`（非任务书所述 `9f82bb30`）；三文件代码改动落在 `b36acada`（父 `9f82bb30`），`6c1502d9` 本身仅含 docs。本判定集 = `9f82bb30..6c1502d9` 区间内三文件；行号全部按 `git show b36acada:<path>` 快照复核，不采工作区漂移版本。
4. 第一步命令：`git status --short`、`git log --oneline -3`、`git diff --numstat 9f82bb30 6c1502d9 -- app/src/main` 取 HEAD 与改动面；再按七项必判逐项自取数（新文件全文、两处 diff 全量、指定 grep、证据包脚本、接口签名静态比对）。全程只读：不改任何 Kotlin、不做 git add/commit/push/revert/checkout、不跑 gradlew/gradle/javac/kotlinc/单测。
5. 范围外披露：取数后工作区继续推进，`6c1502d9..HEAD` 另有 `3107cf17`（docs 分线登记）、`76022416`（fix Q-821 删 internal import / 修 weight 编译红）、`44484326`（lint 工具），工作区尚有在途改动 `ReaderSheetState.kt`、`PersonDetailActivity.kt` 与两份新测试 `PersonSheetLinkTest.kt`、`PersonSheetSectionsTest.kt`；均不在本单判定集，未复核、不归因本单。

## 守则回执

- 指纹（验收方实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「不采信写码方的自评：它说"已验证"不算证据；它给的计数要你自己重算。」（docs/机制-验收代理必读.md:10）
- 逐字引用 2：「每条销项须给证据：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 逐字引用 3：「硬规：凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」（docs/机制-验收代理必读.md:89）
- 逐字引用 4：「不许跑 `gradle` / `gradlew` / `javac` / `kotlinc` / `assemble` / 单测。编译与单测真值只由云端 CI 给。」（docs/规范-工作模范样板.md:17）
- 逐字引用 5：「功能项目与视觉项目分开的」（docs/分线登记-功能与视觉-2026-12-01.md:3 登记口径；Q-821 排布按 V 冻结、装配逻辑按 F 验收，结论不互相替代，见该文件 :42/:50）。
- 适用条款：验收必读 §1 独立性（计数与结论自己重算，不采信自评）；§2 逐字对照（规格/契约/判据三类禁压缩）；§3 自己取数（命令 + 真实输出）；§9 编译面（本单新增文件 + 25 条 import + 3 个请求字段，结论最高「有条件通过（编译面待 CI）」）；§10 证据包（先跑 acceptance-evidence.py，报告贴原样输出）；§11 提交验收走 `--rev` 快照；样板 §9 每处改动 grep -n 贴真实输出；样板 §10 计数现场实测；本单红线：只读、禁 git 写、禁本地编译、禁改被验文件。

## 机器头

- 被验 commit：代码提交 `b36acada`（父 `9f82bb30`）；docs 提交 `6c1502d9`（父 `b36acada`）；分支 `wip/q549-q553-20261129`。改动面 `git diff --numstat 9f82bb30 6c1502d9 -- app/src/main`：PersonSheetSections.kt 403/0、ReaderSheetOverlay.kt 17/2、ReaderDetailRequest.kt 7/0。
- 总结论：**有条件通过（编译面待 CI）**——分层结论见下两行；七项静态判据 7/7 成立（其中 2 项带观察口径，非阻断）；编译、单测运行期、真机渲染以云端 CI 为准，本单不替 CI 背书。
- 判据 n/m：7/7 静态成立（项 1 PASS、项 2 分层成立带 2 条观察、项 3 PASS、项 4 PASS、项 5 PASS、项 6 PASS、项 7 PASS）。
- 新缺陷数：7（[F] 6 条、[V] 1 条；均为登记/待裁，无阻断 FAIL 项）。

线=视觉(V)：**有条件通过（编译面待 CI）**。§5.2 画面排布（段序①②③④⑤、云灰分隔线、档案表格左右对齐、①一句加粗）静态逐条与规格一致；冻结期内外观问题只登记不返工；真机间距/字号/线条渲染真值待 CI 与后续真机复核。
线=功能(F)：**有条件通过（编译面待 CI）**。装配逻辑（resolver 取数、空段省略、五段全空落 MISSING_TEXT、六路 runCatching 兜底、request 三可选字段默认值与旧调用方兼容、纯函数可 JVM 调）静态成立；1/2/4 项不成立即 FAIL 的红线未触发；编译面待云端 clean 编译 + 单测全绿。

## 一、销项（七项，逐条给行号与自取证据）

### 项 1 · 顺序铁律（F 装配序 / V 排布序）—— PASS

- 枚举声明 `PersonSheetSections.kt:37-41`：`ACTION, CAST, TIMELINE, ARCHIVE, DOUBLETS`，与规格 §5.2 ①→⑤ 逐字一致。
- 装配顺序（纯函数 `buildPersonSheetSections` L123）：① ACTION L134-139 → ② CAST L143 → ③ TIMELINE L147-148 → ④ ARCHIVE L151 → ⑤ DOUBLETS L154；行号单调递增，无跨越。
- 无按数据可用性重排的分支：五段各自 `let { if (it.lines.isNotEmpty()) sections += it }`，空段跳过但相对次序固定；渲染层 `PersonSheetSectionList` L307/L314 `forEachIndexed` 按列表原序输出，不做二次排序。
- grep 证据：`grep -n "ACTION\|CAST\|TIMELINE\|ARCHIVE\|DOUBLETS" PersonSheetSections.kt` 命中 L37/38/39/40/41（枚举）、L136（ACTION 装配）、L185（CAST）、L205/L221（TIMELINE）、L248/L254（ARCHIVE）、L286/L292（DOUBLETS），五段各有装配分支，无缺段。

### 项 2 · 规格符合（逐条对照 §5.2 原文）—— 分层成立，带 2 条观察

§5.2 原文（切片-11 L18-L26）：① 本段行为（一句加粗）／② 本段同场人物（纯文本列表，每人一行，点一下切过去）／③ 本书时间轴（竖排时间线：首次出场→关键事迹→末次）／④ 档案（本名/字/号/封号/生卒/谱系 表格对齐）／⑤ 同名的其他 N 人 ›。

- ①（V 排布 + F 文案）：标题 L137 `"本段行为"`；单行 L138；`boldFirst = true` L139；渲染加粗 L341 `section.boldFirst && lineIndex == 0` → `FontWeight.SemiBold`。与「一句加粗」一致。PASS。
- ②（V 排布 + F 交互）：标题 L186 `"本段同场人物"`；`lines` 每人一行 L187；`links = lines` L188 行行可点；点击 L332 `rememberInkGesture` 回传名字交宿主切换。与「纯文本列表，每人一行，点一下切过去」一致。PASS。
- ③（V 排布 + F 信息）：标题 L205/L221 `"本书时间轴"`；首行 `首次` L210；事迹 `关键` L213（仅 notableEvent 非空时入列）；末行 `末次` L219（首末同条不重复 L217-219）。与「首次出场→关键事迹→末次」一致。PASS。
- ④（V 对齐 + F 字段）：六标签 L240-245 本名/字/号/封号/生卒/谱系，逐行对齐；`ArchiveRow` L363 标签列固定宽 56dp L377，右值 `weight(1f)` L387 占满剩余行宽。与「表格对齐」一致。PASS。
- ⑤（F 文案 + V 排布）：标题 L293 `"同名的其他 ${others.size} 人 ›"`，与规格「同名的其他 N 人 ›」逐字一致（含 › 符号）。PASS。
- 缺字段兜底（F）：档案缺值 L251 `?: HalfSheetFallback.MISSING_TEXT`；生卒单边 L267 `?: MISSING_TEXT`。缺字段显兜底文案而非空白。观察 a：`MISSING_TEXT` 实值为「无载」（`HalfSheetModel.kt:179`），非任务书/锚点自述的「—」；§5.2 原文未规定占位字形，仓内既有 `HalfSheetModel` 同口径「无载」。登记待裁，不阻断。
- 观察 b：生卒双边无载时 `lifeSpanText` 返回 null；若其余五行有值，L251 仍保留「生卒 | 无载」行，未按锚点 §四「双边无载则生卒字段省略」省略。登记待裁。

### 项 3 · 空态与容错（F）—— PASS

- 单段无数据省略、顺序不变：① `actionLine` 返 null → L134 `?.let` 不入列；② 零共现 L143 `if (it.lines.isNotEmpty())`；③ 无出场返空段 L205、L147-148 跳过；④ 六字段全空返空段 L248、L151 跳过；⑤ 剔除本人后为 0 返空段 L286、L154 跳过。省略任一段不影响其余段相对次序。
- 五段全空落既有兜底：`ReaderSheetOverlay.kt:91-99` `if (sections.isEmpty())` 渲染 `HalfSheetFallback.MISSING_TEXT`（L93，色 L95 `textTertiary`），不留空白态。
- runCatching 位置（六路，逐一点名）：
  1. L128 `resolver.profileOf(name, request.personId)` → `getOrNull()`
  2. L178 `resolver.coAppeared(key, CAST_LIMIT)` → `getOrElse { emptyList() }`
  3. L181 `resolver.displayNameOf(pid)` → `getOrElse { "人物#${pid.takeLast(6)}" }`
  4. L199 `resolver.appearancesOf(name)` → `getOrElse { emptyList() }`
  5. L201 `resolver.currentBookId()` → `getOrNull().orEmpty()`
  6. L282 `resolver.candidatesOf(name)` → `getOrElse { emptyList() }`
  六路失败均收敛为空段 / 兜底名，不抛进渲染层。

### 项 4 · 契约安全（F）—— PASS

- 新字段全部带默认值：`ReaderDetailRequest.kt:54` `personId: String? = null`、`:55` `bookId: String? = null`、`:56` `chapterId: String? = null`；追加在构造参数末尾，既有位置参数顺序未变。
- main 侧 4 处调用未改动（`git diff --name-only 9f82bb30 6c1502d9` 不含 ContentTextView.kt），全部命名传参：
  - `ContentTextView.kt:585` YEAR：`kind=/token=/year=/detail=`
  - `ContentTextView.kt:619` PERSON：`kind=/token=/year=/excerpt=/detail=`
  - `ContentTextView.kt:632` PLACE：`kind=/token=/detail=/placeOthers=`
  - `ContentTextView.kt:1361` CHAR：`kind=/token=/detail=`
- 测试侧 5 处构造（实测，非锚点所述 4 处）：`ReaderSheetExitGateTest.kt:24`、`ReaderSheetStateRestoreTest.kt:36`、`ReaderSheetStateTest.kt:40`、`SheetExitPhaseGateRejectTest.kt:24`、`SheetExitPhaseGateTest.kt:27`，均命名传参；无任何地方以位置参数传入三个新字段。
- 静态比对：resolver 接口 L64 六方法与既有门面签名咬合——`PersonProfile.profileOf(name, personId)`（PersonProfile.kt:92）、`PersonDirectory.appearancesOf(raw)`（PersonDirectory.kt:137）、`PersonDirectory.coAppearedPersonIds(personId, limit)` 返 `List<Pair<String, Int>>`（PersonDirectory.kt:146）、`PersonProfile.candidatesOf(name)`（PersonProfile.kt:99）。

### 项 5 · 可测性（F）—— PASS

- 纯函数入口 L123 `internal fun buildPersonSheetSections(request: ReaderDetailRequest, resolver: PersonSheetResolver): List<PersonSheetSection>`；函数体及私有助手（actionLine / castSection / timelineSection / appearLabel / archiveSection / lifeSpanText / fmtYear / doubletSection）无 `@Composable`、无 Compose 类型、无 Android 类型引用。
- 数据模型 `PersonSheetSection` L51-58 为纯 data class；`PersonProfile.kt`、`AppearanceRecord.kt` 全文零 `import`（纯 JVM），不拖 Android 依赖。
- resolver 可注入桩：接口 `PersonSheetResolver` L64-82，生产实现 `DefaultPersonSheetResolver` L86-106 薄委托；测试可注入桩覆盖空表 / 坏数据 / 断网查不到。
- 边界披露：纯函数在被验快照内尚无 JVM 单测（锚点 §五 已声明测试单另派；工作区在途的 `PersonSheetSectionsTest.kt` 属范围外，未复核）。本项只证入口可在 JVM 调，不证测试已写。

### 项 6 · 观感与令牌（V）—— PASS

- 分隔线：`PersonSheetDivider` L394-402，色 L397 `ComponentTokens.colorDivider`；宽 `1.dp` L395。
- 文字色全部走令牌：标题 `stoneBlue` L320；链接 `colorLink` L345；正文 `textPrimary` L346/L382；档案标签 `textSecondary` L372；兜底 `textTertiary`（Overlay L95）。
- 零内联 8 位 hex：`grep -n "0x[0-9A-Fa-f]" 三文件` 退出码 1（零命中）。
- 无新增第三方 import：新文件 25 条 import 全为 `androidx.compose.*` 框架 + `io.legado.app.*` 内部包；无 kotlinx/外部库新增。

### 项 7 · 回归（F/O）—— PASS

- `git diff --name-only 9f82bb30 6c1502d9 | grep -E "InkHalfSheet|ExitGate|ReadActivity|DetailActivity"` 退出码 1（零命中）。
- 受保护文件现存且零改动：`ui/components/InkHalfSheet.kt`、`ui/components/InkHalfSheetBare.kt`、`ui/book/read/ink/ReaderSheetExitGate.kt`、`ui/book/read/ink/InkReadActivity.kt`、`ui/main/PersonDetailActivity.kt`。
- 测试目录 `git diff --name-only 9f82bb30 6c1502d9 -- app/src/test` 为空。

## 二、编译面风险清单（验收必读 §9）

- [新增文件] `PersonSheetSections.kt:1`（b36acada^ 中不存在同名路径）。
- [import 改动] 新文件 25 条 import：androidx.compose.foundation.Canvas / layout.Column / Row / fillMaxWidth / height / padding / weight / width / text.BasicText / runtime.Composable / ui.Modifier / geometry.Offset / text.TextStyle / text.font.FontFamily / FontWeight / unit.dp / sp；内部 AppearanceRecord / PersonDirectory / PersonProfile / ReadBook / ReaderDetailRequest / ComponentTokens / HalfSheetFallback / rememberInkGesture。
- [跨文件调用] 同包 `ReaderSheetOverlay.kt:82` 调 `buildPersonSheetSections(request, DefaultPersonSheetResolver)`、`:101` 调 `PersonSheetSectionList(sections, onLinkSelected)`；新符号均为 `internal`，同模块可见。
- [契约新增] `ReaderDetailRequest` 追加三个可选字段；无主造构造器、无可见性收紧。
- [疑似漏 import 启发式] 证据包对 ReaderDetailRequest.kt 报 CHAR/PERSON/PLACE「未导入」——经核为误报：三者是同文件 L9-21 `ReaderDetailKind` 枚举条目，非 `io.legado.app.help.bubble` 常量。
- CI 红推演（若这里错了会怎么红）：① `rememberInkGesture` 若签名与 L332 调用不符 → `Unresolved reference` / 参数不匹配，红在 PersonSheetSections.kt:332；② `ComponentTokens.stoneBlue/colorLink/textPrimary/textSecondary/textTertiary/colorDivider` 若令牌缺字段 → `Unresolved reference`，红在对应行；③ `PersonProfile` 字段 `courtesyName/styleName/titles/birthYear/deathYear/lineage/notableEvent` 若与档案模型漂移 → 编译期类型不匹配；④ `DefaultPersonSheetResolver` 未实现接口某方法 → `Class 'DefaultPersonSheetResolver' is not abstract`；⑤ 新字段在 data class 末尾追加但有调用方按位置传参 → 形参不匹配（静态已核全部命名传参）。

## 三、未验证项

- 云端 clean 编译 + `testAppDebugUnitTest` 全绿：本机禁跑 gradle/单测，编译面以 CI 为准（验收必读 §9/§10）。被验快照之后的 `76022416`（修 weight/internal import 编译红）未在本单复核。
- 运行期渲染：五段排布、分隔线 1px、档案 56dp 标签列对齐、①加粗在真机/Compose 实组合下的真值，本单只做静态比对。
- 点击切换真值：②/⑤ 行点击回传名字后宿主重查、切人链路是否成立，需运行期验证。
- 纯函数 JVM 单测缺失：桩 resolver 注入路径已留；工作区在途测试文件属范围外，未复核其断言真伪。
- `request.personId / bookId / chapterId` 暂无 main 调用方填值（`ContentTextView` 不在本单文件域）；现走称呼与 `ReadBook.book?.bookUrl` 回退口径；`chapterId` 预留未消费。
- 时间线跨书保留、共现前 8 人、兜底「人物#尾 6 位」等口径的真实数据表现，未接真资产复核。

## 四、脚本与真实输出（可复跑）

### 4.1 `git diff --numstat 9f82bb30 6c1502d9 -- app/src/main`

```
403	0	app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt
17	2	app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt
7	0	app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt
```

### 4.2 指定 grep（三文件，b36acada 快照）

命令：`git show b36acada:<file> | grep -n "ACTION\|CAST\|TIMELINE\|ARCHIVE\|DOUBLETS\|buildPersonSheetSections\|colorDivider\|0x"`

```
=== PersonSheetSections.kt ===
32: * ① [ACTION] 本段行为（一句加粗）；② [CAST] 本段同场人物；③ [TIMELINE] 本书时间轴；
33: * ④ [ARCHIVE] 档案；⑤ [DOUBLETS] 同名的其他 N 人。任一段无数据即省略，顺序不变；
37:    ACTION,
38:    CAST,
39:    TIMELINE,
40:    ARCHIVE,
41:    DOUBLETS,
109:private const val CAST_LIMIT = 8
123:internal fun buildPersonSheetSections(
136:            kind = PersonSectionKind.ACTION,
178:    val co = runCatching { resolver.coAppeared(key, CAST_LIMIT) }
185:        kind = PersonSectionKind.CAST,
205:        return PersonSheetSection(PersonSectionKind.TIMELINE, "本书时间轴", emptyList())
221:    return PersonSheetSection(PersonSectionKind.TIMELINE, "本书时间轴", lines)
248:        return PersonSheetSection(PersonSectionKind.ARCHIVE, "档案", emptyList())
254:        kind = PersonSectionKind.ARCHIVE,
286:        return PersonSheetSection(PersonSectionKind.DOUBLETS, "", emptyList())
292:        kind = PersonSectionKind.DOUBLETS,
303: * [ComponentPalette.COLOR_DIVIDER]（经 [ComponentTokens.colorDivider] 令牌透出，不内联 hex）。
397:            color = ComponentTokens.colorDivider,
=== ReaderSheetOverlay.kt ===
73:/** 人物 Sheet 调用点（切片-11 §5.2 五段固定顺序；装配走纯函数 [buildPersonSheetSections]，渲染层只列表）。 */
82:    val sections = buildPersonSheetSections(request, DefaultPersonSheetResolver)
=== ReaderDetailRequest.kt ===
（零命中，grep 退出码 1）
```

### 4.3 证据包（提交快照模式，验收必读 §11）

命令：`python3 data_scripts/acceptance-evidence.py --rev b36acada --paths app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`

```
## 验收证据包（acceptance-evidence.py --rev b36acada）

### 1. 改动面
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`（状态 A，403 行，本轮新增）
- `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`（状态 M，218 行）
- `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`（状态 M，57 行）

### 2. 机检汇总
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt`
- **kotlin-syntax-lint.py**：PASS（rc=0）`app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`
- **check-anchor-card.py / check-onboarding.py**：SKIP（rc=0）`(rev 快照模式，报告门禁跳过)`

### 3. 编译面风险清单
- [新增文件] `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:1`：本文件为本轮新增（b36acada^ 中不存在同名路径）
- [import 改动] `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:3`：新增 import：androidx.compose.foundation.Canvas；androidx.compose.foundation.layout.Column；androidx.compose.foundation.layout.Row；androidx.compose.foundation.layout.fillMaxWidth；androidx.compose.foundation.layout.height；androidx.compose.foundation.layout.padding；androidx.compose.foundation.layout.weight；androidx.compose.foundation.layout.width；androidx.compose.foundation.text.BasicText；androidx.compose.runtime.Composable；androidx.compose.ui.Modifier；androidx.compose.ui.geometry.Offset；androidx.compose.ui.text.TextStyle；androidx.compose.ui.text.font.FontFamily；androidx.compose.ui.text.font.FontWeight；androidx.compose.ui.unit.dp；androidx.compose.ui.unit.sp；io.legado.app.help.person.AppearanceRecord；io.legado.app.help.person.PersonDirectory；io.legado.app.help.person.PersonProfile；io.legado.app.model.ReadBook；io.legado.app.ui.book.read.page.ReaderDetailRequest；io.legado.app.ui.components.ComponentTokens；io.legado.app.ui.components.HalfSheetFallback；io.legado.app.ui.components.rememberInkGesture
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:-`：跨包 import 25 条：androidx.compose.foundation.Canvas；androidx.compose.foundation.layout.Column；androidx.compose.foundation.layout.Row；androidx.compose.foundation.layout.fillMaxWidth；androidx.compose.foundation.layout.height；androidx.compose.foundation.layout.padding；androidx.compose.foundation.layout.weight；androidx.compose.foundation.layout.width；androidx.compose.foundation.text.BasicText；androidx.compose.runtime.Composable；androidx.compose.ui.Modifier；androidx.compose.ui.geometry.Offset……
- [跨包引用] `app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt:-`：跨包 import 18 条：androidx.compose.foundation.layout.Arrangement；androidx.compose.foundation.layout.Column；androidx.compose.foundation.layout.padding；androidx.compose.foundation.text.BasicText；androidx.compose.runtime.Composable；androidx.compose.runtime.LaunchedEffect；androidx.compose.ui.Modifier；androidx.compose.ui.text.TextStyle；androidx.compose.ui.text.font.FontFamily；androidx.compose.ui.unit.dp；androidx.compose.ui.unit.sp；io.legado.app.ui.book.read.page.ReaderDetailKind……
- [疑似漏 import] `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt:-`：仓库内有出处但本文件未导入：CHAR（定义于 io.legado.app.help.bubble）；PERSON（定义于 io.legado.app.help.bubble）；PLACE（定义于 io.legado.app.help.bubble）

### 4. 三值建议
- **结论：有条件通过（编译面待 CI）**
- 依据：存在编译面敏感改动：import 改动、新增文件、疑似漏 import
- 依据：验收结论不得写成 PASS；编译面以云端 clean 编译 + 单测全绿为准
- 边界：真类型推断、重载解析、泛型约束、协程契约只有编译器能判；本包不替代 clean 编译。
```

### 4.4 工作区模式（任务书指定 `--paths` 原样跑，仅供静态参考）

命令：`python3 data_scripts/acceptance-evidence.py --paths <三文件>`

- 改动面机检：三文件 kotlin-syntax-lint.py 均 PASS（rc=0）。
- 该模式 `check-onboarding.py` 报 FAIL（rc=1），9 处全部落在历史存量 `docs/验收-*.md`（D20 / GlobePick / U1 / core端口 / Q799 等）的逐字引用与指纹问题，与本单三文件无关；按验收必读 §11，提交验收以 `--rev` 快照为准，工作区 FAIL 不转嫁本单。
- 该模式计数受工作区在途改动干扰（Sections.kt 行数 / 状态与快照不一致）；提交快照模式（403 行 / 状态 A）为准。

### 4.5 `--rev 6c1502d9` 首次取数（记录偏差，不复刷）

命令：`python3 data_scripts/acceptance-evidence.py --rev 6c1502d9 --paths <三文件>` → `REV-PATHS: FAIL 以下路径不在 6c1502d9 的改动集合内（幻影路径，证据无效）`，退出码 2。原因：6c1502d9 自身 diff 仅 docs，代码集合在父提交 b36acada；按 §11 属「sha 指向代码归属偏差」，换 --rev b36acada 取数（见 4.3），未把红刷绿。

### 4.6 其余报告门禁实跑

- `python3 data_scripts/check-report-fields.py docs/验收-复核-Q821-人物Sheet五段.md` → `PASS`（1 份，0 份不合格）。
- `python3 data_scripts/check-problem-finding.py docs/验收-复核-Q821-人物Sheet五段.md` → `PROBLEM-FINDING: PASS（现行通过 1 份 / 历史豁免 0 份 / 基线豁免 0 份 / 判红 0 份）`。
- `python3 data_scripts/check-combo-coverage.py docs/验收-复核-Q821-人物Sheet五段.md` → `COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）`。
- `python3 data_scripts/cross-module-guard.py` → `GUARD: PASS（含 WARN，需人工核）`；WARN 全部指向 `PersonDetailActivity.kt` 在 screenshot/modules 的局部变量名核对，属他单在途面，本单三文件未触及。
- `python3 data_scripts/debt-ratchet.py` → `FAIL 债务增长：wip 由 2 增到 3`，`RATCHET: FAIL`。归因：该指标正则（debt-ratchet.py:34）扫 `[5] 半成品 wip 分支: N 分支`，是 git 分支计数；本地分支实测 `main`、`wip/engine-terrain-pack`、`wip/q549-q553-20261129`、`wip/继承半成品-1124` 共 3 条 wip，基线记 2。本单只新增一份验收报告、未登记任何债务键，增长不归因于本单；同口径见 docs/验收-复核-Q772-出场表容量与兜底.md:83、docs/验收-复核-Q791-同章同现.md:178。

## 新发现问题

1. [F] 提交归属记账偏差：任务书与锚点称被验 commit `6c1502d9`（父 `9f82bb30`），实测 `6c1502d9` 父为 `b36acada`，三文件代码改动在 `b36acada`（父 `9f82bb30`），`6c1502d9` 仅含 docs；证据包 `--rev 6c1502d9` 报幻影路径 FAIL。锚点/台账提交号需对齐到代码提交 `b36acada`。状态：待裁。
2. [F] ⑤ 本人剔除边界缺口：`selfId` 为 null（档案未命中且 `request.personId` 为空）时，L284 按 `personId != selfId` 剔除本人失效，默认命中的本人可能作为「其他 N 人」上屏；建议 resolver 增按称呼匹配剔除或在锚点口径注明该边界。状态：待裁。
3. [F] 生卒双边无载未按锚点省略：锚点 §四「双边无载则生卒字段省略」，实现 L244/L251 在其余字段有值时保留生卒行显兜底文案，未省略；需对齐是「省略行」还是「保留行显兜底」。状态：待裁。
4. [F] 缺字段兜底字形与自述不一致：实显「无载」（HalfSheetModel.kt:179），锚点 L23/L29 与任务书口径作「—」；§5.2 原文未规定字形，仓内既有惯例为「无载」。需锚点改述或规格补字形约定。状态：待裁。
5. [F] 锚点测试调用计数漂移：锚点 L21 称「4 处测试调用」，实测 app/src/test 共 5 处 ReaderDetailRequest 构造（ExitGate / StateRestore / State / PhaseGateReject / PhaseGate）。锚点文本待文档单回填更正。状态：待裁。
6. [V] 时间线无竖排节点图形：规格「竖排时间线：首次→关键→末次」，实现仅以文字前缀「首次/关键/末次」排版，未绘节点圆点 / 连线；切片原文未规定节点图形。冻结期只登记，不派视觉返工。状态：待裁。
7. [F] `chapterId` 预留未消费：`ReaderDetailRequest.chapterId` L56 装配层无读取点（锚点 §五 已声明预留定位用）；后续接线单需消费或在下一轮台账标注挂账。状态：已入队。
