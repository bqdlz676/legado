# 写码 W335 · 批单三包：morph2 / radical2 / variant2

- 单号：W335（甲组纯计算写码代理）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体集合。
- 三包 main 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包之间互相 import 命中为 0。
- 纯函数 + 不可变 data class；实例内可变状态仅限登记表与累加器，不持线程、不做 IO、不读文件；三态用枚举表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删、不改、不跳过。

## §查重记录

### 1) 目录名层

命令：

```
find core app -type d | grep -iE 'morph|radical|variant|stroke|glyph'
```

原文输出（本单新建目录已标注）：

```
core/src/main/java/io/legado/app/core/a2/glyph2
core/src/main/java/io/legado/app/core/a2/morph2        ← 本单新建
core/src/main/java/io/legado/app/core/a2/radical2      ← 本单新建
core/src/main/java/io/legado/app/core/a2/strokes2
core/src/main/java/io/legado/app/core/a2/variant2      ← 本单新建
core/src/main/java/io/legado/app/core/lexicon/variant2
core/src/main/java/io/legado/app/core/render/glyph2
core/src/main/java/io/legado/app/core/text/layout/glyph
core/src/main/java/io/legado/app/core/text/layout/glyphrun
core/src/test/java/io/legado/app/core/a2/glyph2
core/src/test/java/io/legado/app/core/a2/morph2        ← 本单新建
core/src/test/java/io/legado/app/core/a2/radical2      ← 本单新建
core/src/test/java/io/legado/app/core/a2/strokes2
core/src/test/java/io/legado/app/core/a2/variant2       ← 本单新建
core/src/test/java/io/legado/app/core/lexicon/variant2
core/src/test/java/io/legado/app/core/render/glyph2
core/src/test/java/io/legado/app/core/text/layout/glyph
core/src/test/java/io/legado/app/core/text/layout/glyphrun
[exit=0]
```

### 2) 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Morph|Radical|Stroke|Variant|Glyph)' core app
```

同域语义命中摘记（完整输出留档于本单工作轨迹）：

```
core/src/main/java/io/legado/app/core/a2/brush2/Stroke.kt
core/src/main/java/io/legado/app/core/a2/edges2/Stroke.kt
core/src/main/java/io/legado/app/core/a2/glyph2/Cache.kt
core/src/main/java/io/legado/app/core/a2/glyph2/GlyphStats.kt
core/src/main/java/io/legado/app/core/a2/glyph2/Metric.kt
core/src/main/java/io/legado/app/core/a2/sortx2/Compare.kt
core/src/main/java/io/legado/app/core/a2/strokes2/Count.kt
core/src/main/java/io/legado/app/core/a2/strokes2/Sort.kt
core/src/main/java/io/legado/app/core/a2/strokes2/StrokeStats.kt
core/src/main/java/io/legado/app/core/lexicon/variant2/Group.kt
core/src/main/java/io/legado/app/core/lexicon/variant2/VariantPair.kt
core/src/main/java/io/legado/app/core/lexicon/variant2/VariantStats.kt
core/src/main/java/io/legado/app/core/reading/notes/VariantIndex.kt
core/src/main/java/io/legado/app/core/lang/ScriptVariantMapper.kt（测试面：ScriptVariantMapperTest.kt）
app/src/main/java/io/legado/app/help/artifact/GlyphVariantsNormalizer.kt
```

### 3) 已入库层 HEAD（不受工作区污染影响）

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|char|dict|lex)/' | grep -iE 'morph|radical|variant'
```

原文输出：

```
[exit=1]
```

HEAD 中无 `a2/morph`、`a2/radical`、`a2/variant` 路径。

### 4) 远支层 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(morph|radical|variant)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- L1 / L2 均命中同域语义符号（既有笔画计数排序、排序键、归一化、异体簇并查集、正异体登记、字形异体归一实现）。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**；新包符号与 `core/lexicon/variant2` 既有 `VariantGroup2` / `VariantPair` / `VariantStats` / `LinkResult` / `PairResult` 无重名。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/strokes2/`（笔画计数与笔画排序对照）
  2. `core/src/main/java/io/legado/app/core/a2/sortx2/`（排序比较键对照）
  3. `core/src/main/java/io/legado/app/core/a2/normalize2/`（全半角 / 假名归一对照）
  4. `core/src/main/java/io/legado/app/core/a2/textutil/Normalize.kt`（文本归一对照）
  5. `core/src/main/java/io/legado/app/core/lexicon/variant2/`（异体簇并查集与正异体登记对照）
  6. `core/src/main/java/io/legado/app/core/dict/char/`（字典字符 / 部首索引对照）
  7. `core/src/main/java/io/legado/app/core/lang/ScriptVariantMapper.kt`（文种异体映射对照）
  8. `app/src/main/java/io/legado/app/help/artifact/GlyphVariantsNormalizer.kt`（字形异体归一对照）
  9. `core/src/main/java/io/legado/app/core/reading/notes/VariantIndex.kt`（变体索引对照）
  10. `core/src/main/java/io/legado/app/core/a2/dedupe2/`（分组归并对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/morph2/`

辅助件 `Model.kt`：

- `enum class MorphMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class MorphOutcome(val lemma: String, val key: String, val mark: MorphMark2, val redupCollapsed: Boolean, val suffixStripped: Boolean, val converted: Boolean, val unmapped: List<Char>)`

核心件 `MorphNormalizer2.kt`：

- `object MorphNormalizer2`
- `fun normalize(text: String, maxKeyLen: Int = 32): MorphOutcome`
  - 流程：相邻叠字折叠 → 尾部语气词剥离 → 简繁 / 异体归一 → 词形键生成（小写、去空白标点）。
  - 空白输入或负长度上限返 `INVALID`；键超长截断标 `CLAMPED`；含表外符号标 `ASSUMED`。
- `fun lemmaKey(text: String, maxKeyLen: Int = 32): String`（只取词形键的直调入口）

统计画像件 `MorphStats2.kt`：

- `data class MorphStats2(val rounds: Long, val plainCount: Long, val assumedCount: Long, val clampedCount: Long, val invalidCount: Long, val redupCount: Long, val suffixCount: Long, val convertedCount: Long, val unmappedChars: Long, val avgKeyLen: Double)`
  - `companion object { val Empty: MorphStats2; fun snapshot(rounds, plain, assumed, clamped, invalid, redup, suffix, converted, unmapped, keyLenSum): MorphStats2 }`
- `class MorphStats2Recorder { fun record(outcome: MorphOutcome); fun snapshot(): MorphStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/radical2/`

辅助件 `Model.kt`：

- `enum class RadicalMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class RadicalEntry(val char: Char, val radical: String, val code: Int, val strokes: Int)`
- `data class RadicalOutcome(val entry: RadicalEntry?, val mark: RadicalMark2, val reason: String?)`
- `data class RadicalRangeResult(val entries: List<RadicalEntry>, val outOfRange: Int, val clamped: Boolean, val invalid: Boolean)`

核心件 `RadicalIndex2.kt`：

- `object RadicalIndex2`
- `fun lookup(char: Char): RadicalOutcome`（表内 PLAIN；表外汉字 ASSUMED；非汉字 INVALID）
- `fun sort(entries: List<RadicalEntry>): SortOutcome`（部首码 → 笔画 → 码点三级稳定排序）
- `fun range(minStrokes: Int, maxStrokes: Int): RadicalRangeResult`（闭区间；负下界钳 0 标 CLAMPED；上下界倒置 INVALID）
- `fun byCode(code: Int): List<RadicalEntry>`（按部首码取同部条目）
- `fun allEntries(): List<RadicalEntry>`（全表条目快照，已排序）
- `data class SortOutcome(val entries: List<RadicalEntry>, val inputCount: Int)`

统计画像件 `RadicalStats2.kt`：

- `data class RadicalStats2(val lookups: Long, val plainCount: Long, val assumedCount: Long, val clampedCount: Long, val invalidCount: Long, val rangeQueries: Long, val unmatched: Long, val avgStrokes: Double)`
  - `companion object { val Empty: RadicalStats2; fun snapshot(lookups, plain, assumed, clamped, invalid, rangeQueries, unmatched, strokeSum): RadicalStats2 }`
- `class RadicalStats2Recorder { fun recordLookup(outcome: RadicalOutcome); fun recordRange(result: RadicalRangeResult); fun snapshot(): RadicalStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/variant2/`

辅助件 `Model.kt`：

- `enum class MapVerdict2 { OK, CONFLICT, INVALID }`
- `enum class ClosureKind2 { SELF, DIRECT, TRANSITIVE, CONFLICT, INVALID }`
- `data class VariantLink2(val standard: String, val variant: String, val verdict: MapVerdict2)`
- `data class ClosureNode(val token: String, val kind: ClosureKind2, val depth: Int)`
- `data class ClosureResult(val root: String, val nodes: List<ClosureNode>, val conflicts: List<String>, val invalid: Boolean)`

核心件 `VariantClosure2.kt`：

- `class VariantClosure2`
- `fun register(standard: String, variant: String): MapVerdict2`（一正体多异体；一异体二正体标 CONFLICT 不覆写；空白 / 自环 INVALID）
- `fun variantsOf(standard: String): List<String>`
- `fun standardOf(variant: String): String?`
- `fun closureOf(token: String): ClosureResult`（双向边 BFS；根 depth 0 SELF，直接邻接 depth 1 DIRECT，传递可达 depth ≥ 2 TRANSITIVE；访问集去环）
- `fun variantCount(): Int` / `fun standardCount(): Int`
- `var linkCount: Int` / `var conflictCount: Int`（private set）

统计画像件 `VariantStats2.kt`：

- `data class VariantStats2(val links: Long, val conflicts: Long, val standards: Long, val variants: Long, val maxClosure: Int, val avgClosure: Double)`
  - `companion object { val Empty: VariantStats2; fun snapshot(links, conflicts, standards, variants, closureSizes: List<Int>): VariantStats2 }`
- `class VariantStats2Recorder { fun recordLink(link: VariantLink2); fun recordClosure(result: ClosureResult); fun snapshot(): VariantStats2 }`

## §45 条测试清单

### morph2 · `Morph2Test.kt`（15 条）

1. `knownPlainWordKept` —— 无叠字无语气尾的表内字原样保留，标 PLAIN，三副信号位全假。
2. `redupAACCollapsed` —— AA 叠字「看看」折叠为「看」，标 redupCollapsed。
3. `redupAABBCollapsed` —— AABB「高高兴兴」两组分别折叠为「高兴」。
4. `trailingParticleStripped` —— 尾部单个语气词「好吗」剥离为「好」。
5. `multipleTrailingParticlesStripped` —— 尾部连续语气词「好吧啊」全部剥离为「好」。
6. `traditionalConverted` —— 繁体「說話」命中简繁表转为「说话」，标 converted。
7. `variantNormalized` —— 异体「羣」命中异体表归到「群」。
8. `keyLowercasesAndDropsPunctuation` —— 词形键小写化并剔除标点；`lemmaKey` 直调同口径。
9. `mixedPipeline` —— 「慢慢說吧」串联叠字折叠、语气尾剥离、繁体归一得「慢说」，三副信号位全真。
10. `singleCharUnchanged` —— 单字「山」不触发任何规则，标 PLAIN。
11. `unmappedSymbolListedAssumed` —— 表外符号「★」原样透传记入 unmapped，结果标 ASSUMED，键剔除符号。
12. `longKeyClamped` —— 键长超上限截断为 4 字，标 CLAMPED；词形整串不截。
13. `blankAndNegativeLimitInvalid` —— 空白输入与负长度上限均判 INVALID，键为空。
14. `middleParticlePreserved` —— 串中语气词「吗好」不是句尾，保留不动。
15. `statsSplitAndEmptyBaseline` —— PLAIN / INVALID / CLAMPED 三态分流计数；空基线等于 `Empty`，均值 0.0。

### radical2 · `Radical2Test.kt`（15 条）

1. `lookupKnownCharPlain` —— 表内字「木」查到部首木、码 6、画 4，标 PLAIN。
2. `lookupKnownRadicalCode` —— 口部部首码为 2。
3. `sortByCodeAsc` —— 排序按部首码升序：人 → 口 → 山。
4. `sameCodeTieByStrokes` —— 同部首按笔画升序：木（4 画）先于林（8 画）。
5. `sameCodeStrokeTieByCodepoint` —— 同部同画按码点升序兜底：日先于曰。
6. `rangeReturnsInBounds` —— 闭区间 [4,5] 只落 4 画与 5 画条目；全表 20 条。
7. `lowerBoundInclusive` —— 下界 3 含 3 画条目（口 / 山）。
8. `upperBoundInclusive` —— 上界 5 含 5 画条目（汉）。
9. `byCodeFiltersRadical` —— 按码 7 只取水部条目（水 / 海 / 汉）。
10. `compoundKeepsComponentRadical` —— 合体字「林」归木部、码 6。
11. `unknownCjkAssumed` —— 表外汉字「龘」条目为 null，标 ASSUMED 兜底。
12. `negativeMinClamped` —— 下界 -2 钳到 0 标 clamped，命中集合与从 0 起查一致。
13. `minGreaterThanMaxInvalid` —— 上下界倒置判 invalid，结果为空。
14. `emptySortInput` —— 空入参排序返回空序列，inputCount 为 0。
15. `statsSplitAndEmptyBaseline` —— PLAIN / ASSUMED / INVALID 分流，区间未命中累计；空基线归零。

### variant2 · `Variant2Test.kt`（15 条）

1. `registerOkAndVariantsOf` —— 登记成功，正体名下反查到异体。
2. `oneStandardManyVariants` —— 一个正体挂两个异体，按登记序返回；异体数 2、正体数 1。
3. `reverseStandardLookup` —— 异体反查所属正体。
4. `closureDirectMember` —— 闭包直接邻接节点为 DIRECT，深度 1。
5. `closureTransitiveMember` —— 经中间节点传递可达者为 TRANSITIVE，深度 2。
6. `selfNodeDepthZero` —— 闭包根节点自身为 SELF，深度 0。
7. `conflictKeepsFirstBinding` —— 异体再挂第二正体标 CONFLICT，先登关系保留不覆写。
8. `conflictTokenListedInClosure` —— 冲突异体在闭包结果 conflicts 中单列。
9. `duplicatePairIdempotent` —— 同一对重复登记幂等，不重复入账。
10. `closureExcludesUnrelated` —— 与本闭包无关的标识不进入展开结果。
11. `blankStandardInvalid` —— 空白正体判 INVALID，不入索引。
12. `blankVariantInvalid` —— 空白异体判 INVALID，正体名下为空。
13. `selfLoopInvalid` —— 正体与异体自环判 INVALID。
14. `cycleClosureTerminates` —— 双向成环时访问集去环，闭包终止且不重复入队。
15. `statsSplitAndEmptyBaseline` —— OK / CONFLICT 分流，闭包尺寸进最大 / 均值画像；空基线归零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明 20 个，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦）
```

孤儿闸口径说明：g68 `check-orphan-entries.py` 默认根为 `app/ui/map/globe` 下 astro / host / render，core/a2 不在其默认扫描面；本单补充反查以 `core/src` 全量（main + test）为消费方面，20 个顶层公开声明在定义文件之外均有引用，孤儿 0。

## §三态标记说明

三包各自声明本包三态枚举，不跨包引用：

- **morph2 · `MorphMark2`**
  - `PLAIN`：全流程强归一，无兜底、无钳制、无脏输入。
  - `ASSUMED`：结果含本表未覆盖的符号字符，归一只作兜底推定，上层可据此降权展示。
  - `CLAMPED`：词形键长度被上限截断，键不是完整词形。
  - `INVALID`：输入空白或长度上限非法，本轮未产出可用词形。

- **radical2 · `RadicalMark2`**
  - `PLAIN`：字在本部首笔画表内，条目可用。
  - `ASSUMED`：汉字在表外，部首与笔画为兜底推定，待上层数据包挂接后回表。
  - `CLAMPED`：区间查询下界为负被钳到 0，查询口径仍可用。
  - `INVALID`：非汉字输入，或区间上下界倒置，本轮不产出条目。

- **variant2 · `MapVerdict2` / `ClosureKind2`**
  - `OK`：新入账或同对幂等重复登记。
  - `CONFLICT`：异体已挂别的正体，本次不覆写，先登关系保留。
  - `INVALID`：空白标识或自环，不入索引、不计冲突。
  - 闭包层级 `SELF / DIRECT / TRANSITIVE` 表达距根深度；`CONFLICT` 标记登记阶段即冲突的异体；`INVALID` 用于空白根节点未展开。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯入口，入参不可变 data class、出参只读回执；上层后续接词形索引、部首字典页、异体归并页时，只调 `normalize` / `lookup` / `range` / `register` / `closureOf` 等对象或类方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本包包名、类名均带 `2` 后缀，与 `strokes2`、`normalize2`、`lexicon/variant2`、`dict/char` 等既有实现无符号重叠；后续若上层切换到新包，可逐包灰度对照词形、部首、异体口径，旧包不删不判废。
- 三阶（长期维护）：简繁 / 异体 / 部首 / 笔画内置表为精简演示集，全量表由上层数据包挂接，扩表不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空白串、负上限、表外汉字、非汉字、倒置区间、空入参、重复登记、自环、双向成环、无关标识均有显式口径，不留空白态与崩溃路径；快照均分与均值两处均做了归零保护，不除零。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 内置简繁 / 异体 / 部首 / 笔画表为精简演示集，表外字表外词的归一与归部口径仅由单测覆盖，未接真实语料校验命中率。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布与扇出。

---

域: core/a2/morph2,core/a2/radical2,core/a2/variant2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W335 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
