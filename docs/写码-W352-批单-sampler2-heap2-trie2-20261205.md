# 写码 W352 · 批单三包：sampler2 / heap2 / trie2

- 单号：W352（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 `perf2`、`terrain`、`sandbox`、`spring2`、`person/events`、`search`、`lexicon/skeleton`、`tagtree2` 邻近实现不同目录、不重叠符号

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体固定值或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0。
- main 依赖面：仅 Kotlin 标准库（含 `kotlin.random.Random`，种子由入参注入）；无 IO、无线程、无可变全局；可变状态全部封装在实例 / 累加器内，同序列输入可复现；三态用包内自声明枚举表达，不散字符串。
- 判废 0；与既有同域邻近实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'sampl|shard|heap|priority|trie|prefix'
```

原文输出：

```
app/src/main/assets/map/modern/shards
app/src/main/assets/map/modern/world_shards
```

两条均为地图资源目录（非代码目录）；开写前不存在 `sampler2` / `heap2` / `trie2` 及任何 sampler / shard / heap / priority / trie / prefix 同域代码目录。（写后复扫仅命中本单新建的六个目录，属本单产物，不计对照。）

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Sampler|Shard|Heap|PriorityQueue|Trie|PrefixTree)' core app
```

开写前原文输出（同域邻近命中摘记；无 Heap / PriorityQueue / Trie / PrefixTree 命名类）：

```
core/src/main/java/io/legado/app/core/a2/field2/Sample.kt:14:data class SampleResult(
core/src/main/java/io/legado/app/core/a2/perf2/Frame.kt:21:class FrameSampler(val window: Int) {
core/src/main/java/io/legado/app/core/sandbox/TerrainHeightSampler.kt:57:    data class Ok(val height: Double, val clamped: Boolean) : SampleResult
core/src/main/java/io/legado/app/core/terrain/TerrainLod.kt:69:class TerrainLodSampler(
core/src/main/java/io/legado/app/core/terrain/TerrainSampler.kt:26:class TerrainSampler(
core/src/main/java/io/legado/app/core/text/layout/spring2/Sample.kt:24:class SpringSampler {
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|search|lexicon)/'
```

原文输出：HEAD 内无 `a2/sampler2`、`a2/heap2`、`a2/trie2` 路径；按 sampler / heap / priority / trie / prefix 二次过滤无同域包。邻近为 `a2/perf2/Frame.kt`（帧率采样）、`core/terrain/`（地形采样与 LOD 采样）、`core/sandbox/TerrainHeightSampler.kt`（地形高度采样）、`core/text/layout/spring2/Sample.kt`（弹簧采样）、`core/person/events/EventsQuery.kt`（优先队列 top-k）、`core/search/AhoCorasick2.kt`（多串匹配自动机）、`core/lexicon/skeleton/SkeletonTree.kt`（骨架树）、`a2/tagtree2/Node.kt`（标签树）。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(sampler|heap|trie)'
```

原文输出：无命中，`exit=1`。远支 `origin/green`（a9e6ef930c57a001b617018aa03ba7d9f11caf20）无同域路径。

### 查重判定

- ① 无新包目录命中（仅地图资源目录）；②③ 命中邻近语义（帧率 / 地形 / 弹簧采样、事件优先队列、多串自动机、骨架 / 标签树）；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/perf2/Frame.kt`（`FrameSampler` 帧率窗口采样对照，非通用下标采样）
  2. `core/src/main/java/io/legado/app/core/terrain/TerrainSampler.kt`（地形高度场采样对照，非序列分片抽样）
  3. `core/src/main/java/io/legado/app/core/terrain/TerrainLod.kt`（`TerrainLodSampler` 地形 LOD 采样对照，非等距 / 分层抽样）
  4. `core/src/main/java/io/legado/app/core/sandbox/TerrainHeightSampler.kt`（地形高度取样三态回执对照，非分片边界规划）
  5. `core/src/main/java/io/legado/app/core/text/layout/spring2/Sample.kt`（`SpringSampler` 弹簧动画位移采样对照，非种子可复现抽样）
  6. `core/src/main/java/io/legado/app/core/person/events/EventsQuery.kt`（`java.util.PriorityQueue` 事件 top-k 堆对照，非二叉堆保序内核）
  7. `app/src/main/java/io/legado/app/ui/map/crossing/engine/Pathfinder.kt`（`PriorityQueue` A* 开放集对照；本单未碰 ui，仅作语义对照）
  8. `core/src/main/java/io/legado/app/core/search/AhoCorasick2.kt`（多串匹配自动机对照，非前缀树查询）
  9. `core/src/main/java/io/legado/app/core/lexicon/skeleton/SkeletonTree.kt`（骨架层级树对照，非字符前缀树）
  10. `core/src/main/java/io/legado/app/core/a2/tagtree2/Node.kt`（标签分类树对照，非最长前缀匹配）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/sampler2/`

辅助件 `Model.kt`：

- `enum class SampleMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class SampleSlot2(val ordinal: Int, val sourceIndex: Int, val mark: SampleMark2)`
- `data class SampleReport2(val slots: List<SampleSlot2>, val mark: SampleMark2, val seed: Long)`
- `data class Shard2(val shardId: Int, val start: Int, val endExclusive: Int, val size: Int, val carriesRemainder: Boolean)`
- `data class ShardReport2(val shards: List<Shard2>, val total: Int, val mark: SampleMark2)`

核心件 `SamplerKernel2.kt`：

- `object SamplerKernel2`
  - `fun equispace(n: Int, k: Int): SampleReport2` —— 等距采样；k>n 钳制为 n 标 CLAMPED；间距不可整除标 ASSUMED；n/k 非正 INVALID。
  - `fun stratified(n: Int, k: Int, seed: Long): SampleReport2` —— 分层采样；层内偏移由注入种子的 `Random(seed + s)` 决定，同种子复现；k>n 钳制；非正 INVALID。
  - `fun shardPlan(n: Int, m: Int): ShardReport2` —— 分片规划；余数 1 前置分给前 rem 片；闭开区间 `[start, endExclusive)`；非正 INVALID。

统计画像件 `SamplerStats2.kt`：

- `data class SamplerStats2(rounds, equiCount, stratifiedCount, shardPlanCount, slotCount, shardCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: SamplerStats2 }`
- `class SamplerStats2Recorder { fun recordEqui(report: SampleReport2); fun recordStratified(report: SampleReport2); fun recordShard(plan: ShardReport2); fun snapshot(): SamplerStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/heap2/`

辅助件 `Model.kt`：

- `enum class HeapMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class HeapEntry2(val key: Int, val value: String, val insertSeq: Long)`
- `data class HeapState2(val size: Int, val peakSize: Int, val lastMark: HeapMark2)`

核心件 `BinaryHeap2.kt`：

- `class BinaryHeap2`
  - `val size: Int`、`val isEmpty: Boolean`、`var lastMark: HeapMark2`（私有写）
  - `fun push(key: Int, value: String)` —— 追加后上浮；空白载荷标 ASSUMED。
  - `fun peek(): HeapEntry2?` —— 查看堆顶；空堆越界回 null 标 INVALID。
  - `fun pop(): HeapEntry2?` —— 末条目补根后下沉；空堆越界回 null 标 INVALID。
  - `fun bulkBuild(entries: List<Pair<Int, String>>, capacity: Int = Int.MAX_VALUE)` —— 一次 heapify 建堆；超容量取前 capacity 标 CLAMPED；capacity ≤0 清堆标 INVALID。
  - `fun state(): HeapState2` —— 取只读状态快照。
  - 私有 `siftUp(index: Int)`、`siftDown(index: Int)`、`better(a, b)`（键小者优，同键按 `insertSeq` 保序）。

统计画像件 `HeapStats2.kt`：

- `data class HeapStats2(rounds, pushCount, popCount, peekCount, buildCount, assumedCount, clampedCount, invalidCount, peakSize)`；`companion object { val Empty: HeapStats2 }`
- `class HeapStats2Recorder { fun recordPush(entry: HeapEntry2); fun recordPop(entry: HeapEntry2?); fun recordPeek(entry: HeapEntry2?); fun recordBuild(state: HeapState2); fun snapshot(): HeapStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/trie2/`

辅助件 `Model.kt`：

- `enum class TrieMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class TrieQuery2(val prefix: String, val matched: List<String>, val longest: String?, val mark: TrieMark2)`

核心件 `PrefixTrie2.kt`：

- `class PrefixTrie2`
  - `var lastMark: TrieMark2`（私有写）、`var size: Int`（私有写）
  - `fun insert(word: String): TrieMark2` —— 终端置位；重复插入 ASSUMED；空白 INVALID。
  - `fun contains(word: String): Boolean`
  - `fun keysWithPrefix(prefix: String): TrieQuery2` —— 前缀下全部完整词字典序升序；路径不存在 PLAIN 空回执；空白 INVALID。
  - `fun longestPrefixOf(query: String): String?` —— 沿路径取末个终端词；无匹配回 null。
  - `fun delete(word: String): TrieMark2` —— 摘除终端并自叶向根回收空链路节点；路径不存在 INVALID；仅命中非终端前缀 CLAMPED。
  - 私有 `class Node`、`private fun collect(node: Node, out: MutableList<String>)`。

统计画像件 `TrieStats2.kt`：

- `data class TrieStats2(rounds, insertCount, queryCount, deleteCount, wordCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: TrieStats2 }`
- `class TrieStats2Recorder { fun recordInsert(mark: TrieMark2); fun recordQuery(query: TrieQuery2); fun recordDelete(mark: TrieMark2); fun snapshot(): TrieStats2 }`

## §45 条测试清单

### sampler2 · `Sampler2Test.kt`（15）

1. `equispaceEvenPlain` —— n=5、k=3 等距落点 [0,2,4]，PLAIN，种子留 0。
2. `equispaceSingleMiddle` —— k=1 取中点 n/2，n=5 落点 2，PLAIN。
3. `equispaceUnevenAssumed` —— n=4、k=3 间距不可整除，落点 [0,1,3]，ASSUMED。
4. `equispaceClampedKGreaterThanN` —— k=5 超 n=3，钳制为 3，落点 [0,1,2]，CLAMPED。
5. `equispaceEmptyInvalid` —— n=0 空源，空回执 INVALID。
6. `equispaceNonPositiveKInvalid` —— k=0 与 k=-2 均非正，空回执 INVALID。
7. `stratifiedReproducibleSameSeed` —— 同种子两次分层采样逐位复现；3 落点互不重复且在 [0,10)，PLAIN。
8. `stratifiedClampedKGreaterThanN` —— k=5 超 n=3，钳制为 3 层每层一名，落点 [0,1,2]，CLAMPED。
9. `stratifiedInvalidNonPositive` —— n=0、k=0、n=-2 三种非正组合 INVALID，种子 7 原样带回。
10. `stratifiedPartitionCoversRange` —— n=10、k=4 层大小 [3,3,2,2]，每层代表点落在各自层区间内，4 落点互不重复。
11. `stratifiedSeedDeterministicAndOrdered` —— 种子 1 两次复现；ordinal 按层号升序 0..4；种子 2 落点均在 [0,20)。
12. `shardPlanRemainderFrontLoaded` —— n=10、m=3 分片大小 [4,3,3]，边界 [0,4)、[4,7)、[7,10)，余数片仅首片。
13. `shardPlanEvenSplit` —— n=9、m=3 三等分 [0,3)、[3,6)、[6,9)，无余数片，PLAIN。
14. `shardPlanZeroSizeShardsAndInvalid` —— n=1、m=3 尾部两片空片；n=0、m=0、m=-1 均 INVALID。
15. `snapshotBuckets` —— 快照 equi 4、stratified 2、plan 2，落点 12、分片 6，assumed 1、clamped 1、invalid 2。

### heap2 · `Heap2Test.kt`（15）

1. `pushPeekMin` —— 入堆 5、3、4，堆顶键 3、值「三」。
2. `popAscending` —— 逐条弹出按键升序 1、2、3，排空后 isEmpty。
3. `sameKeyStableOrder` —— 同键三条按入堆先后 a、b、c 弹出，堆序不打乱。
4. `siftUpRestoresHeap` —— 逆序入堆 9、8、7、6、1，上浮后堆顶 1。
5. `siftDownAfterPop` —— 入堆 3、1、2，弹出 1 后末条目补根下沉，堆顶 2。
6. `emptyPeekInvalid` —— 空堆查看回 null，标 INVALID。
7. `emptyPopInvalid` —— 空堆弹出回 null，标 INVALID。
8. `bulkBuildHeapify` —— 批量建堆后逐条弹出升序 1、2、3、4、5。
9. `bulkBuildCapacityClamped` —— 5 条入容量 3 堆，取前 3，CLAMPED，弹出 1、3、5。
10. `bulkBuildCapacityZeroInvalid` —— 容量 ≤0 清堆，INVALID，size 0。
11. `sizeAndIsEmpty` —— 入出堆过程 size 与 isEmpty 同步：2 → 1 → 空。
12. `peakSizeTracking` —— 入堆 5 条弹出 2 条，当前 size 3，历史峰值 5。
13. `blankValuePushAssumed` —— 空白载荷入堆标 ASSUMED，键序仍正常。
14. `drainMixedSequenceSorted` —— 混合键 7、3、9、1、5 排空后严格升序 1、3、5、7、9。
15. `snapshotBuckets` —— 快照 push 3、pop 3、peek 1、build 2，峰值 3，assumed 1、clamped 0、invalid 2。

### trie2 · `Trie2Test.kt`（15）

1. `insertContainsPositive` —— 插入「山」命中，词数 1，PLAIN。
2. `containsMissingFalse` —— 空表查询任意词均不命中。
3. `blankInsertInvalid` —— 空串与纯空白插入 INVALID，表仍为空。
4. `duplicateInsertAssumed` —— 重复插入「山」第二次 ASSUMED，词数不重复计。
5. `keysWithPrefixAll` —— 前缀「山」下三词字典序 [山光, 山水, 山河]，longest 山光。
6. `keysWithPrefixMissing` —— 前缀路径不存在，空回执 PLAIN，longest null。
7. `blankPrefixQueryInvalid` —— 空前缀查询 INVALID，空回执。
8. `longestPrefixOf` —— 「春眠」命中「春」，「春秋笔法」命中「春秋」。
9. `longestPrefixNone` —— 查询串无任何前缀命中回 null，PLAIN。
10. `deleteExistingKeepsSibling` —— 删「abc」不影响兄弟分支「abd」，词数 1。
11. `deleteAbsentPathInvalid` —— 删除路径完全不存在，INVALID，不改表。
12. `deleteNonTerminalClamped` —— 删除仅命中非终端前缀「ab」，CLAMPED，子树「abc」保留。
13. `emptyNodeReclaimed` —— 删叶唯一词后空链路摘除，分叉节点保留；兄弟词仍可查。
14. `mixedLifecycle` —— 插入四词删一词，词数 3，被删词不命中，其余三词在表。
15. `snapshotBuckets` —— 快照 insert 4、query 2、delete 3，净词 1，assumed 1、clamped 1、invalid 3。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（main/test 符号互引闭合，三包互相 import 命中 0，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各声明一套四值枚举（`SampleMark2` / `HeapMark2` / `TrieMark2`，包内自声明，不跨包引用）：

- `PLAIN`：抽样 / 堆操作 / 树查询删除合法，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。sampler2 等距落点间距不可整除时相邻下标按最近邻口径推定；heap2 入堆值为纯空白占位，键序按占位条目推定留痕；trie2 重复插入已在表内的词，按已存在推定留痕、不重复计词。推定口径必须由状态位显式给出，不能拿运算结果反推。
- `CLAMPED`：越界钳制态。sampler2 抽样数 k 超过源长 n，钳制为 n（取全部源位置）；heap2 批量建堆超出容量上限，超出条目被钳制丢弃；trie2 删除只命中非终端前缀，钳制为仅留路径、不删子树。
- `INVALID`：非法输入态。sampler2 源长 / 抽样数 / 片数非正；heap2 空堆弹出 / 查看越界、建堆容量上限 ≤0；trie2 空串 / 纯空白入参、删除路径在表内完全不存在。非法回执留痕但不入正式抽样、堆序与词表统计。

另：heap2 的入堆次序 `insertSeq`、trie2 的终端标记与子字符表、sampler2 的注入种子是正交口径，不与三态标记混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯入口，入参不可变、出参只读回执；上层后续接目录抽样预览、候选项优先队列、检索前缀补全时，只调 `SamplerKernel2` 对象方法 / `BinaryHeap2` / `PrefixTrie2` 实例方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `perf2/FrameSampler`、`terrain/TerrainSampler`、`TerrainLodSampler`、`sandbox/TerrainHeightSampler`、`spring2/SpringSampler`、`EventsQuery` 优先队列、`AhoCorasick2`、`SkeletonTree`、`tagtree2/Node` 无符号重叠；上层可逐包灰度对照下标抽样口径、堆保序规则、前缀匹配行为，旧包不删不判废。职责边界：地形 / 帧率 / 弹簧采样归各自既有包，事件 top-k 归 `EventsQuery`，多串匹配归 `AhoCorasick2`，本三包只做纯算抽样分片 / 二叉堆 / 前缀树；正文切分与排版归上层引擎。
- 三阶（长期维护）：等距间距口径、分片余数规则、堆序比较器、前缀回收策略均为显式函数 / 常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。种子随机源在分层采样内逐层派生，后续若引入权重抽样 / 败者树 / 字典树压缩，只扩本包私有件，不外溢接口面。
- 三阶（边界兜底完备性）：空串 / 纯空白、空堆、空前缀、路径不存在、k>n、m>n、容量 ≤0、重复插入、非终端前缀删除、空片、单元素序列均有显式口径，不留空白态与崩溃路径；除零、负取模、空表访问在运算前先做合法性收口；未知分支统一收口为 INVALID 回执。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 等距落点、分片边界、分层区间数值由独立 Python 回算对照（5,3→[0,2,4]；4,3→[0,1,3]；3,5→[0,1,2]；10,3→[4,3,3]；9,3→[3,3,3]；1,3→[1,0,0]），Kotlin 整数除法与 `Random(seed + s).nextInt(size)` 的逐位一致性未经实跑对照。
- 中文词字典序按 UTF-16 码位排序（`山光, 山水, 山河`），未接本地化拼音 / 部首排序规则校验。
- 堆的同权重保序仅以入堆次序 `insertSeq` 为 tie-break；未压测大批量下上浮下沉常数与峰值内存。
- 前缀树删除回收仅摘空叶链，未做节点池化与跨词共享后缀压缩；统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验三态分布与扇出。

---

域: core/a2/sampler2,core/a2/heap2,core/a2/trie2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W352 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
