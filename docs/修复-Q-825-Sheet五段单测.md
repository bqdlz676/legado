锚点卡：docs/锚点/Q-825-Sheet五段单测.md

- 任务号：Q-825
- 线：功能 F（只加测试文件，禁止改任何生产代码）
- 改动文件：`app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt`（新增，363 行）；本单 docs（本回执 / 锚点 / 队列台账追加行）
- 未验证项：未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测运行期真值、CI 编译与断言全绿以云端 CI 为准，本回执不替 CI 背书；未真机渲染。

# 修复回执 · Q-825 人物 Sheet 五段装配纯函数 JVM 单测

> 基线：任务书签分支 `wip/q549-q553-20261129`；开工实测 `git rev-parse --short HEAD` = `44484326`。
> 范围：仅新建上述测试件 + 本单 docs；`app/src/main` 零改动；未 commit / push；禁本地编译。工作区中 `PersonSheetSections.kt` / `ReaderSheetOverlay.kt` / `ReaderSheetState.kt` / `PersonDetailActivity.kt` 的既有改动属其他在飞单子，本单不删、不改、不提交。

## 守则回执

- 指纹（实跑 `python3 data_scripts/check-onboarding.py --emit` 现取）：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 3：「**编数字**：不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）
- 适用条款：子代理必读 §0 一条缺陷一单（只补五段装配单测，他单问题进「新发现问题」节不动手）；子代理必读 §1 证据链（grep 真实输出 + 未验证项显式声明）；子代理必读 §7-1 Kotlin 语法预检必跑；子代理必读 §7-4 测试反引号名禁 JVM 非法字符、断言须「改坏会红」；样板 §1 禁本地编译；样板 §9 每处改动 grep -n 贴真实输出；样板 §17 单项自检 + 整体自检。

## 总结论

**有条件通过（编译 / 运行期真值待云端单测分片）**：新增 1 个纯 JVM 测试件、9 个 `@Test`，覆盖五段齐全定序、ACTION 空段省略、同场上限 8、时间轴按当前书分桶、出场空兜底、档案全空兜底、仅本人无同名段、三路取值抛异常容错、personId 为 null 称呼兜底九条路径；`kotlin-syntax-lint.py` PASS，363 行 ≤600；`app/src/main` diff 为空；编译与单测运行期以云端 CI 为准。

## 一、任务与范围

被测对象（只读参考，未修改）：

- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt`：`buildPersonSheetSections(request, resolver)`（L132-167）、`PersonSheetResolver` 接口（L63-82，六方法）、`PersonSheetSection` 数据类（L50-57）、`PersonSectionKind` 枚举 ACTION/CAST/TIMELINE/ARCHIVE/DOUBLETS（L35-41）、`CAST_LIMIT = 8`（L108）、`LINE_TRIM = 45`（L111）。
- `app/src/main/java/io/legado/app/ui/book/read/page/ReaderDetailRequest.kt`：token / year / excerpt / detail / source / placeOthers / personId / bookId / chapterId（L46-57）。
- 数据模型：`AppearanceRecord`（AppearanceRecord.kt:14-21）、`PersonProfile`（PersonProfile.kt:38-61）、`PersonSource`（PersonSource.kt:13-19）。

测试不触 Android 类 / ReadBook / 协程；`PersonSheetResolver` 由私有桩 `StubResolver` 实现，六路出口全部注入；JUnit4（`org.junit.Test` + `org.junit.Assert.*`）。

## 二、用例清单（逐条对应源码依据）

### 1. `五段齐全 段序严格为 ACTION CAST TIMELINE ARCHIVE DOUBLETS`

- 桩数据：完整档案（本名刘邦 / 字季 / 号沛公 / 封号汉王 / 生-256 / 卒-195 / 谱系刘太公之子 / 事迹约法三章）+ excerpt「沛公拔剑斩蛇起义。」+ 同场 3 人 + 同书 3 条出场（order 0/1/2，不同章）+ 同名候选本人 + 2 人。
- 断言依据：
  - 段序枚举 [ACTION, CAST, TIMELINE, ARCHIVE, DOUBLETS]：装配顺序 L143-164 依次 `+=`；枚举名 L35-41。
  - ACTION 标题「本段行为」L146；lines 取 excerpt 首句，句读标点截句 L170-178；`boldFirst = true` L148。
  - CAST 标题「本段同场人物」L197；展示名经 `displayNameOf` L189-191。
  - TIMELINE 标题「本书时间轴」L232；行前缀「首次　」L221、「关键　」L224、「末次　」L230；行格式 `$title　$trimmed` L236-242。
  - ARCHIVE 标题「档案」L266；标签列「本名 / 字 / 号 / 封号 / 生卒 / 谱系」L250-257；生卒 `前256 · 前195`：负数公元前 `前${-year}` L281-285，连接串 `${birth} · ${death}` L278。
  - DOUBLETS 标题「同名的其他 2 人 ›」L306；本人按 `personId` 剔除 L295。

### 2. `excerpt 与 detail 皆空 无 ACTION 段 其余段按序`

- 依据：`actionLine` excerpt 与 detail 首行皆空返 null（L171-173）；null 不 `+=`（L143）；剩余段相对次序不变（L153/156/161/164 依次入列）。
- 断言：结果无 ACTION kind；kind 序列 [CAST, TIMELINE, ARCHIVE, DOUBLETS]。

### 3. `同场上限 桩返回 12 人 CAST 段恰好 8 行`

- 依据：`CAST_LIMIT = 8`（L108）；`coAppeared(key, CAST_LIMIT)` L187；桩按 `limit` 截断，对齐生产出口 `PersonDirectory.coAppearedPersonIds(personId, limit)` 的限流口径；CAST lines / links 逐行对齐 L189/L194。
- 断言：CAST `lines.size == 8`、`links.size == 8`。

### 4. `时间轴只按当前书分桶 他书章节不入列`

- 依据：`bookId` 取 `request.bookId` 回退 `currentBookId()`（L211-212）；过滤 `it.bookId == bookId`（L213）；`sortedBy { it.order }`（L214）。
- 桩数据：当前书 book-1 三条（沛县起事 / 彭城兵败 / 垓下合围），他书 book-2 两条（异书章节甲 / 异书章节乙）。
- 断言：时间轴行含「沛县起事」「垓下合围」，不含「异书章节甲」「异书章节乙」（断具体文案，非仅非空）。

### 5. `appearancesOf 返回空 TIMELINE 段按源码口径省略`

- 依据（工程现实口径）：`sorted.isEmpty()` 返空段（L215-217）；装配层 `if (it.lines.isNotEmpty())` 空段不入列（L156-158）。
- 断言：结果中无 TIMELINE kind。
- 口径偏差说明：任务书第 5 例表述为「TIMELINE 段按源码现有兜底文案出现」；当前源码该路径不产兜底行（无出场即整段省略），仓内时间轴路径亦无「暂无出场」类文案（已 grep 全仓 help/person 与 ink 目录，零命中）。本单按实际源码断言省略，任务书预期登记进「新发现问题」待裁，不自行编兜底文案。

### 6. `档案各字段全空 缺值显无载 本名回退称呼`

- 依据：档案六行 L250-257；本名回退 `request.token.trim()` L249/L251；缺值 `HalfSheetFallback.MISSING_TEXT` L262；`MISSING_TEXT = "无载"`（HalfSheetModel.kt:179）；生卒双无载 `lifeSpanText` 返 null L277，再落「无载」L262。
- 桩档案：name 空串、字 / 号 null、封号空表、生卒 null、谱系空表、事迹空串。
- 断言：labels = [本名, 字, 号, 封号, 生卒, 谱系]；lines = [刘邦, 无载, 无载, 无载, 无载, 无载]。

### 7. `candidatesOf 仅返回本人一条 无 DOUBLETS 段`

- 依据：`others = candidates.filter { it.personId != selfId }`（L295）；`others.isEmpty()` 返空段（L296-297）；空段不入列（L164）。
- 断言：结果无 DOUBLETS kind。

### 8. `共现候选出场三路抛异常 装配不抛 对应段按空处理`

- 依据：共现 `runCatching { … }.getOrElse { emptyList() }` L187-188；出场 L210；候选 L293-294；失败按空段处理，不把异常抛进渲染层（KDoc L126-127）。
- 桩在 `coAppeared` / `candidatesOf` / `appearancesOf` 各抛 `IllegalStateException`。
- 断言：返回列表非空且 `size >= 1`；CAST / TIMELINE / DOUBLETS 三段均不出现。

### 9. `personId 为 null profileOf 收到 null 且不崩溃`

- 依据：`resolver.profileOf(name, request.personId)`（L137）；`selfId = profile?.personId ?: request.personId`（L138）；`request.personId` 可空（ReaderDetailRequest.kt:54）。
- 桩记录 `profileOf` 第二参；断言记录值为 null，结果非空、不崩溃。

## 三、改动清单（文件 + before/after）

### 3.1 新增测试件（363 行，lint PASS）

- 绝对路径：`/home/user/Doubao/chats/38454122521460994/legado/app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt`
- 相对路径：`app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt`
- 行数：363（`wc -l` 实测，≤600）；`git status --porcelain` 该文件一行：`?? app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt`

- 包路径 `io.legado.app.ui.book.read.ink`，与被测纯函数 / 接口 / 枚举同包，访问 internal 符号不需提可见性。
- 私有桩 `StubResolver`：`profile / appearances / co / candidates / names / currentBook` 可注入；`profilePersonIdArg` 记录 `profileOf` 收到的 personId；`onCo / onCandidates / onAppearances` 三个异常回调；`coAppeared` 按 `limit` 截断对齐生产限流口径。
- 辅助：`prof(…)` 构造 `PersonProfile`（必填 nationality / identity / biography / notableEvent / source 按既有测试口径填占位）；`appear(…)` 构造 `AppearanceRecord`；`req(…)` 构造 `ReaderDetailRequest`。
- 9 个 `@Test`，方法名反引号中文，无 `/` 等 JVM 非法字符；无 Compose / Android / ReadBook / 协程 import；无内联 8 位十六进制色值。

### 3.2 其余文件

零生产改动。`app/src/main` 下本单未新增 / 未修改任何文件。

## 四、grep 证据（真实输出）

```
$ grep -n "@Test" app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt
128:    @Test
202:    @Test
232:    @Test
249:    @Test
277:    @Test
296:    @Test
316:    @Test
331:    @Test
351:    @Test

$ grep -n "buildPersonSheetSections\|PersonSheetResolver\|无载\|PersonSectionKind\." app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt
17: * 被测：[buildPersonSheetSections]（PersonSheetSections.kt:132）；桩实现 [StubResolver]
21: * 「同名的其他 N 人 ›」；缺值占位「无载」（HalfSheetModel.kt:179 MISSING_TEXT）；
41:    ) : PersonSheetResolver {
150:        val sections = buildPersonSheetSections(
158:                PersonSectionKind.ACTION,
159:                PersonSectionKind.CAST,
160:                PersonSectionKind.TIMELINE,
161:                PersonSectionKind.ARCHIVE,
162:                PersonSectionKind.DOUBLETS,
202:    @Test
213:        val sections = buildPersonSheetSections(
218:        assertFalse(sections.any { it.kind == PersonSectionKind.ACTION })
221:                PersonSectionKind.CAST,
222:                PersonSectionKind.TIMELINE,
223:                PersonSectionKind.ARCHIVE,
224:                PersonSectionKind.DOUBLETS,
232:    @Test
237:        val sections = buildPersonSheetSections(
242:        val cast = sections.first { it.kind == PersonSectionKind.CAST }
249:    @Test
263:        val sections = buildPersonSheetSections(
268:        val timeline = sections.first { it.kind == PersonSectionKind.TIMELINE }
277:    @Test
284:        val sections = buildPersonSheetSections(
291:        assertFalse(sections.any { it.kind == PersonSectionKind.TIMELINE })
296:    @Test
297:    fun `档案各字段全空 缺值显无载 本名回退称呼`() {
301:        val sections = buildPersonSheetSections(
306:        val archive = sections.first { it.kind == PersonSectionKind.ARCHIVE }
309:            listOf("刘邦", "无载", "无载", "无载", "无载", "无载"),
316:    @Test
321:        val sections = buildPersonSheetSections(
326:        assertFalse(sections.any { it.kind == PersonSectionKind.DOUBLETS })
331:    @Test
340:        val sections = buildPersonSheetSections(req("刘邦", excerpt = "行为。"), resolver)
344:        assertFalse(sections.any { it.kind == PersonSectionKind.CAST })
345:        assertFalse(sections.any { it.kind == PersonSectionKind.TIMELINE })
346:        assertFalse(sections.any { it.kind == PersonSectionKind.DOUBLETS })
351:    @Test
355:        val sections = buildPersonSheetSections(
```

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt
KOTLIN-LINT: PASS（1 个文件）
```

```
$ git status --porcelain app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt
?? app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt
```

## 五、二阶三阶影响 / 反例边界 / 认知成本

- **二阶影响**：测试件只依赖被测纯函数与数据模型公开面，不反射、不改生产可见性；装配层后续若调整段序 / 标题 / 兜底文案，本单断言会直接打红（改坏会红）。同目录 `PersonSheetLinkTest.kt`（另一在飞单）覆盖 links 编码口径，本单不重复断言链接前缀，避免两单互相绑死。
- **三阶影响**：纯函数签名零变化；生产 `DefaultPersonSheetResolver`、覆盖层 `ReaderSheetOverlay`、出场表 / 档案层均不受测试件影响；测试不注册单例、不写内存表，跨用例无残留状态。
- **反例与边界**：
  1. 空数据：excerpt/detail 双空（例 2）、出场空（例 5）、档案全空（例 6）、候选仅本人（例 7）四类空态均有兜底断言；
  2. 坏数据 / 断网：三路 `runCatching` 抛异常不炸装配（例 8）；
  3. 跨书串味：他书出场记录被当前书过滤（例 4）；
  4. 主键缺失：personId null 透传 profileOf 不崩（例 9）。
- **认知成本**：新增概念仅一个测试内私有桩 `StubResolver`，不出测试件；被测符号名与生产 KDoc 一致，接手人按九条例子即可逐段对照源码。

## 六、未验证项

- 未本地编译、未跑单测（禁 gradlew / gradle / javac / kotlinc）；断言是否全绿、测试分片是否在 JVM 环境跑通，以云端 CI 为准。
- Compose 渲染层（`PersonSheetSectionList` / `ArchiveRow` / 分隔线）不在本单测试面；真机显示与点击切换真值未验。
- `LINE_TRIM = 45` 截断分支（L239-240）本单未构造 >45 字摘录用例；属既有出场表归一口径，留待后续单补。

## 新发现问题

1. 任务书第 5 例预期「appearancesOf 返回空 → TIMELINE 段按源码现有兜底文案出现」，与当前源码不符：`timelineSection` 空列表返空段（PersonSheetSections.kt:215-217），装配层空段不入列（:156-158），时间轴路径无兜底文案；仓内 grep「暂无出场 / 暂无时间轴」零命中。待裁：是装配层补一条时间轴兜底行（对齐档案段「无载」口径），还是修订任务书预期为「空段省略」。—— 待裁
2. 同目录 `PersonSheetLinkTest.kt` 引用 `PERSON_LINK_PREFIX`（生产 PersonSheetSections.kt:117）与 links `person:<主键>` 编码口径，属另一在飞单产物；本单未改动其断言，两单合流时需确认 links 口径一致。—— 已入队
