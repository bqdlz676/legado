# 写码报告 W-388 · 批单一单三包（书摘架 / 批注列表 / 人物面板）

## 1. 范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{quoteshelf,annotlist,personpanel}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`；Model 与 Mark 各自声明（siblingFree）。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/quoteshelf/`：`QuoteShelfModel.kt`、`QuoteShelfHost.kt`、`QuoteShelfStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/quoteshelf/QuoteShelfHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/annotlist/`：`AnnotListModel.kt`、`AnnotListHost.kt`、`AnnotListStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/annotlist/AnnotListHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/personpanel/`：`PersonPanelModel.kt`、`PersonPanelHost.kt`、`PersonPanelStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/personpanel/PersonPanelHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`。
- 本单只写状态机：不写渲染、不写数据库查询；未读 `docs/机制-*.md`、总纲、派单队列、任何 `验收-*.md`、其他 `docs/派单-W38*.md`；未碰避让清单目录与工作区其他未提交改动；未执行任何 git 写操作。
- 规模：12 文件合计 1617 物理行；`@Test` 合计 48 条（A 17 / B 15 / C 16）。

## 2. 三包契约

### 2.1 包 A · 书摘架

公开签名：
- `data class Quote(id: String, bookId: String, chapterIndex: Int, offset: Int, text: String, tag: String?)`（QuoteShelfModel.kt:19）
- `data class QuoteState(quotes: List<Quote>, filterBook: String?, filterTag: String?)`（QuoteShelfModel.kt:29）
- `sealed interface QuoteEvent`：`DataReady(list)` / `DataMissing(reason)` / `Add(quote)` / `Remove(id)` / `FilterBook(bookId)` / `FilterTag(tag)` / `ClearFilter` / `Reset`（QuoteShelfModel.kt:37-58）
- `enum class QuoteMark { PLAIN, REJECTED, INVALID, DEGRADED }`（QuoteShelfModel.kt:62）
- `enum class QuoteStage { Ready, Degraded, Empty, Failed }`（QuoteShelfModel.kt:72）
- `class QuoteShelfHost`：`dispatch(event): QuoteState`；可读字段 `state / stage / reason / lastMark / stats`；常量 `REASON_NO_MATCH="NO_MATCH"`（QuoteShelfHost.kt:57、232）
- `data class QuoteShelfStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（QuoteShelfStats.kt:11）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（去重按 `(bookId, chapterIndex, offset)` 三键，重复添加只保留首条并计 deduped；同一段落两次摘录视为同一条）：QuoteShelfHost.kt:79 `seen.add(threeKey(q))` 装载去重留首；QuoteShelfHost.kt:107-113 `onAdd` 三键命中分支保留旧条；QuoteShelfHost.kt:224 `threeKey` 拼键。
- 判据 2（空文本 `text.isBlank()` 拒收，记 REJECTED，计 rejected）：QuoteShelfHost.kt:75-78 装载拒收；QuoteShelfHost.kt:100-105 `onAdd` 拒收分支，`lastMark=REJECTED`、`rejectedCount+1`，列表不增长。
- 判据 3（筛选：filterBook 与 filterTag 可叠加交集；filterTag 大小写不敏感；null 表示不过滤）：QuoteShelfHost.kt:194-198 `matches` 书籍等值 + 标签 `equals(ignoreCase = true)`；QuoteShelfHost.kt:135-156 两个过滤入口；null 键直接放行。
- 判据 4（排序按 `(bookId, chapterIndex, offset)` 升序，全等按 id 字典序，确定序）：QuoteShelfHost.kt:227-230 `sortQuotes` 四级 `compareBy`。
- 判据 5（Remove 不存在 id → INVALID，列表不变；筛选生效时删除后仍保持筛选与顺序）：QuoteShelfHost.kt:120-133 `onRemove` 空命中分支只记 invalidCount；删除后 `publish` 复用现有 filterBook / filterTag 并按确定序重排。
- 判据 6（筛选后零结果 → Empty，原因码 `NO_MATCH`；原始列表不丢，清筛选即恢复）：QuoteShelfHost.kt:201-212 `publish` 可见空落 Empty 并置 `REASON_NO_MATCH`；原始全量存私有 `raw`，QuoteShelfHost.kt:157-167 `onClearFilter` 双 null 后从 `raw` 恢复。
- 判据 7（三态 Ready / Degraded（有重复已合并或空文本已拒）/ Empty / Failed）：QuoteShelfHost.kt:203-218 分态优先级 Failed > Empty > Degraded > Ready；QuoteShelfHost.kt:179-186 `onDataMissing` 落 Failed 带 reason。

### 2.2 包 B · 批注列表

公开签名：
- `enum class AnnotKind { HIGHLIGHT, UNDERLINE, NOTE, MARK }`（AnnotListModel.kt:12，四种，第五种由上层扩展）
- `data class Annotation(id: String, bookId: String, chapterIndex: Int, offset: Int, kind: AnnotKind, note: String?)`（AnnotListModel.kt:27）
- `data class AnnotState(items: List<Annotation>, kindFilter: Set<AnnotKind>, pendingDelete: String?)`（AnnotListModel.kt:40）
- `sealed interface AnnotEvent`：`DataReady(list)` / `DataMissing(reason)` / `FilterKind(set)` / `AskDelete(id)` / `ConfirmDelete` / `CancelDelete` / `Reset`（AnnotListModel.kt:47-62）
- `enum class AnnotMark { PLAIN, INVALID, DEGRADED }`（AnnotListModel.kt:64）
- `enum class AnnotStage { Ready, Degraded, Empty, Failed }`（AnnotListModel.kt:74）
- `class AnnotListHost`：`dispatch(event): AnnotState`；可读字段 `state / stage / reason / lastMark / stats`；常量 `REASON_NO_MATCH="NO_MATCH"`（AnnotListHost.kt:55、201）
- `data class AnnotListStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（AnnotListStats.kt:11）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（类型筛选：kindFilter 空集 = 全部显示；非空只显示命中类型）：AnnotListHost.kt:163 `kindFilter.isEmpty() || ann.kind in kindFilter`；AnnotListHost.kt:88-96 `onFilterKind`。
- 判据 2（删除两步：AskDelete 只置 pendingDelete，ConfirmDelete 才真删；CancelDelete 清空且不删；不许一步直删）：AnnotListHost.kt:99-112 `onAskDelete` 只写 `pendingDelete`，列表条数不变；AnnotListHost.kt:114-129 `onConfirmDelete` 命中才 `filterNot` 删除；AnnotListHost.kt:131-134 `onCancelDelete` 只清待删。
- 判据 3（ConfirmDelete 时 pendingDelete 为 null → INVALID，不删任何项）：AnnotListHost.kt:117-122 空待删分支记 invalidCount，raw 不动。
- 判据 4（AskDelete 不存在的 id → INVALID，pendingDelete 保持原值不清空）：AnnotListHost.kt:102-107 空命中分支只记 invalidCount，不写 `pendingDelete`。
- 判据 5（同位置多条不同 kind 允许并存，不视为重复；完全同 id 只保留首条并计 deduped）：AnnotListHost.kt:70-86 装载按 id `seen.add` 去重；位置键不参与去重，同位置异 kind 全部保留。
- 判据 6（排序按 `(bookId, chapterIndex, offset, kind.ordinal)` 升序）：AnnotListHost.kt:189-196 `sortAnnotations` 四级 `compareBy`，末级 `kind.ordinal`。
- 判据 7（三态 Ready / Degraded（有去重或非法 id 被拒）/ Empty / Failed）：AnnotListHost.kt:167-185 分态；AnnotListHost.kt:147-152 `onDataMissing` 落 Failed 带 reason。

### 2.3 包 C · 人物面板

公开签名：
- `data class PersonRef(id: String, name: String, aliases: List<String>, firstChapter: Int?, lastChapter: Int?, relations: List<String>)`（PersonPanelModel.kt:18）
- `data class PanelState(persons: List<PersonRef>, sameNameGroups: Map<String, List<String>>, selectedId: String?, relationFilter: String?)`（PersonPanelModel.kt:33）
- `sealed interface PanelEvent`：`DataReady(list)` / `DataMissing(reason)` / `Select(id)` / `FilterRelation(personId)` / `ClearFilter` / `Reset`（PersonPanelModel.kt:43-56）
- `enum class PanelMark { PLAIN, INVALID, DEGRADED }`（PersonPanelModel.kt:59）
- `enum class PanelStage { Ready, Degraded, Empty, Failed }`（PersonPanelModel.kt:69）
- `class PersonPanelHost`：`dispatch(event): PanelState`；可读字段 `state / stage / reason / lastMark / stats`；常量 `REASON_NO_RELATION="NO_RELATION"`（PersonPanelHost.kt:59、220）
- `data class PersonPanelStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（PersonPanelStats.kt:11）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（同名分组：name 完全相同归一组，`sameNameGroups` 给 name → [id…]；组内按 firstChapter 升序，null 排末，再按 id）：PersonPanelHost.kt:202-218 `buildGroups` 按 `it.name` 分组，仅收 ≥2 人组；组内 `compareBy({ firstChapter ?: MAX_VALUE }, { id })`，null 落末。
- 判据 2（同名组内被选中必须能区分，selectedId 唯一；选不存在 id → INVALID）：PersonPanelHost.kt:102-114 `onSelect` 空命中只记 invalidCount，`selectedId` 不变；命中才写唯一 id。
- 判据 3（关系过滤：只显示与之有直接关系的人，relations 含该 id 或反向包含；零结果进 Empty，原因 `NO_RELATION`）：PersonPanelHost.kt:169-177 `visiblePersons` 双向包含判定；PersonPanelHost.kt:186-190 可见空落 Empty 置 `REASON_NO_RELATION`。锚点本人不计入「与之有关系的人」，否则零关系永远进不了 Empty 兜底。
- 判据 4（首末次出场缺失不参与排序计算，但保留在列表并计 missingChapter）：PersonPanelHost.kt:87-88 任一为 null 即 `missing+1`，条目仍 `kept.add`；分组排序用 `?: MAX_VALUE` 兜底，不拿 null 参与比较。
- 判据 5（`lastChapter < firstChapter` 视为数据错，钳成相等并计 clamped，不丢人）：PersonPanelHost.kt:82-86 错序时 `last = first`，`clamped+1`，条目保留。
- 判据 6（别名解析：aliases 里的名字不得进同名分组，分组只看 name；别名重复只记一次并计 deduped）：PersonPanelHost.kt:78-79 `aliases.distinct()` 去重留首，差额计 `aliasDup`；PersonPanelHost.kt:205 分组键固定 `it.name`，别名不参与。
- 判据 7（三态 Ready / Degraded（有缺章或钳制）/ Empty / Failed）：PersonPanelHost.kt:179-196 分态；PersonPanelHost.kt:153-159 `onDataMissing` 落 Failed 带 reason。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'quoteshelf|annotlist|personpanel'
```
输出：
```
core/src/main/java/io/legado/app/core/host/annotlist
core/src/main/java/io/legado/app/core/host/personpanel
core/src/main/java/io/legado/app/core/host/quoteshelf
core/src/test/java/io/legado/app/core/host/annotlist
core/src/test/java/io/legado/app/core/host/personpanel
core/src/test/java/io/legado/app/core/host/quoteshelf
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
git grep -n 'class QuoteShelfHost\|class AnnotListHost\|class PersonPanelHost' -- core/src app/src
```
输出：0 行（exit=1）。三个 Host 类名在已跟踪源码中无既有定义；本单新文件尚未 git add，故 git grep 不收录自身。

### 3.3 符号层

命令（21 个新公开符号逐名 `git grep -n '<符号>' -- core/src app/src`；声明级复核用正则排除本单三包目录）：
```
git grep -nE '(data class|sealed interface|enum class|class|object)\s+(Quote|QuoteState|QuoteEvent|QuoteMark|QuoteStage|QuoteShelfHost|QuoteShelfStats|Annotation|AnnotKind|AnnotState|AnnotEvent|AnnotMark|AnnotStage|AnnotListHost|AnnotListStats|PersonRef|PanelState|PanelEvent|PanelMark|PanelStage|PersonPanelHost|PersonPanelStats)\b' -- core/src app/src | grep -vE 'host/(quoteshelf|annotlist|personpanel)'
```
声明级命中仅 2 条，逐条口径：
- `core/src/main/java/io/legado/app/core/search/QueryNormalizer.kt:79: private sealed interface QuoteState`：该件为文件私有嵌套接口（`Outside / InsideDouble / InsideCorner`），包名 `core.search`，与本单 `core.host.quoteshelf.QuoteState(quotes, filterBook, filterTag)` 全限定名不同；本单未 import 该件，无解析冲突。
- `core/src/main/java/io/legado/app/core/text/layout/annotate/Annotation.kt:82: data class Annotation(...)`：既有排版几何批注（字段 `startOrdinal / endOrdinal / style / color / noteId`），包名 `core.text.layout.annotate`；本单 `core.host.annotlist.Annotation(id, bookId, chapterIndex, offset, kind, note)` 字段与语义均不同；本单未 import 该件。
- 其余符号：`QuoteEvent / QuoteMark / QuoteStage / QuoteShelfHost / QuoteShelfStats / AnnotKind / AnnotState / AnnotEvent / AnnotMark / AnnotStage / AnnotListHost / AnnotListStats / PersonRef / PanelState / PanelEvent / PanelMark / PanelStage / PersonPanelHost / PersonPanelStats` 全仓声明级零撞名。子串扫描中 `Quote`、`Annotation` 的普通词命中（如 `QuoteMark2`、`keepQuoteMarks`）均为子串或后缀 2 命名，不是同名类型。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'quoteshelf|annotlist|personpanel'
```
输出 0 行（exit=1）：本单三包路径在 HEAD 中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'quoteshelf|annotlist|personpanel'
```
输出 0 行（exit=1）：本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import；`AnnotKind` 枚举条目各占一行；未为过闸拆类或复制类。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3569 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根为 astro/ 与 host/Sky*，不含本单三个新子目录；本单公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件有效行均落 IN-BAND：Model 36/40/34，Host 187/156/174，Stats 21/21/21，Test 191/168/164。

## 5. 二阶三阶影响 + 反例边界 + 认知成本

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`QuoteState` / `AnnotState` / `PanelState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把交互翻译成事件，不能就地改状态。
- 谁将来消费：书摘面板接包 A，批注划线 / 便签列表接包 B，人物关系与同名消歧接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类；命名前缀（Quote* / Annot* / Panel*）需在接线单里与既有 `core.search.QuoteState`（私有嵌套）、`core.text.layout.annotate.Annotation` 按全限定名显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 书摘三键重复但正文不同：只保留首条，后续同键条目丢弃计 deduped，不覆盖首条正文；测试锁定「首条 text 不被后录改写」。
2. 书摘空白文本：null 不算，空串 / 纯空白（空格、制表符）一律拒收计 rejected，不进 `raw`；拒收后不抛异常，状态保持可继续采集。
3. 筛选叠加后零结果：进 Empty 带 `NO_MATCH`，但 `raw` 全量保留；`ClearFilter` 或单维置 null 即可恢复，不发生原始列表丢失。删除发生在筛选态时，筛选条件与确定序在删除后仍然保留。
4. 批注两步删除中途岔路：AskDelete 后直接 ConfirmDelete 才删；AskDelete 后 CancelDelete 清待删不删项；无待删却 ConfirmDelete 记 INVALID 不删；AskDelete 一个不存在的 id，原有 pendingDelete 不被清空（防误删上一步待删项）。
5. 批注同位置异类型并存：位置键不参与去重，HIGHLIGHT / NOTE / MARK 可落在同一 `(bookId, chapterIndex, offset)`；只有完全同 id 才合并留首。
6. 人物首末章缺失：null 不进排序比较（分组排序列用 `MAX_VALUE` 兜底落末），条目保留并计 missingChapter；不拿 null 做算术比较。
7. 人物章节错序：`lastChapter < firstChapter` 不丢条目，钳成相等并计 clamped；钳制后末次出场等于首次出场，下游不会出现「末次早于首次」的倒挂。
8. 别名撞名两个人名：分组键只取 `name`，别名表内容不进同名组；同一人别名重复只记一次计 deduped，不污染分组键。
9. 关系过滤锚点不存在：FilterRelation 空命中记 INVALID，现有 `relationFilter` 不变；关系双向判定覆盖「A 记了 B」与「B 记了 A」两种落库方向。
10. 数据缺失 / 终端态：DataMissing 清空快照落 Failed 带 reason；Failed 态下变更类事件（增删改、过滤、选中）一律驳回记 INVALID，不崩；Reset 清空当前快照，累计统计不清零（只读累计口径）。

### 5.3 认知成本

- 本单延续既有 Host 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中部分字段在本包语义下恒为 0（包 A `clampedCount / missingChapterCount`，包 B `rejectedCount / clampedCount / missingChapterCount`），是对齐三包统计契约的保留字段位，不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：48 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据与 `@Test` 数。
- 壳层接线：三包公开状态机暂无生产调用方，书摘架 / 批注列表 / 人物面板尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`QuoteShelfHost` / `AnnotListHost` / `PersonPanelHost` 及各自 State/Stats 公开符号暂无外部引用；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈「编译单测三绿但零调用」事故。
- 同名类型口径：既有 `core.search.QueryNormalizer.QuoteState`（私有嵌套）、`core.text.layout.annotate.Annotation`（排版几何件）与本单简单类型同名；后续两路口径若需合并，应按全限定名核对；本单未改既有件。
- 观察项（非本单缺陷）：包 B 的 `AnnotKind` 只落古籍四标记，第五种标记按派单口径由上层扩展；若后续要在状态机内增类型，需同步 `sortAnnotations` 的 `kind.ordinal` 次序与 `AnnotState.kindFilter` 口径。包 C 关系表只存直接关系 id 列表，不做传递闭包；若产品要「关系网第二层」，需另立展开件，本单不内置。
- 观察项：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{quoteshelf,annotlist,personpanel}
未验证: 编译+单测，待云端 CI
state: 待验
RECEIPT: W388 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
