# 写码回执 W360 · 批单三包（markov2 / entropy2 / huff2）· 2026-12-05

> 单号 W360，批单制一单三包。范围：`core/src/main/java/io/legado/app/core/a2/` 下三个互不 import 的纯计算包；禁碰 app/ui、core/text、core/render、data_scripts。禁本地编译、禁 git 写、只新建不改既有 .kt。

## §1 件头结论

- 新建主件 9 个、测试件 3 个，合计 **12 个文件**；三包各 15 条 `@Test`，合计 **45 条**。
- 判废 **0**；对照组 **2**（既有 Histogram，见 §2）。
- 纯算铁律自检：main 内 `android.` / `androidx.` / `io.legado.app.ui` 命中 **0**；无 IO、无线程、无可变全局；树与位串操作全部自实现；主件第三方依赖仅 `kotlin.math.abs`、`kotlin.math.ln`。
- 语法预检 `kotlin-syntax-lint.py`：**PASS（12 个文件）**。
- 未编译、未跑单测，编译 + 单测留待云端 CI（green-next）。

### 新建文件清单

主件（9）：

1. `core/src/main/java/io/legado/app/core/a2/markov2/Model.kt`（三态枚举 / 平滑枚举 / 回执数据类）
2. `core/src/main/java/io/legado/app/core/a2/markov2/MarkovChain2.kt`（一阶转移计数、行归一、平滑、合法性校验）
3. `core/src/main/java/io/legado/app/core/a2/markov2/Markov2Stats2.kt`（统计画像快照 + 累加器）
4. `core/src/main/java/io/legado/app/core/a2/entropy2/Model.kt`（三态枚举 / 熵 · 互信息 · KL 回执）
5. `core/src/main/java/io/legado/app/core/a2/entropy2/Entropy2.kt`（香农熵 / 条件熵 / 互信息 / KL 散度）
6. `core/src/main/java/io/legado/app/core/a2/entropy2/Entropy2Stats2.kt`（统计画像快照 + 累加器）
7. `core/src/main/java/io/legado/app/core/a2/huff2/Model.kt`（三态枚举 / 节点 sealed class / 树 · 码表 · 编解码回执）
8. `core/src/main/java/io/legado/app/core/a2/huff2/Huffman2.kt`（频次建树、码表生成、前缀自校验、编解码往返）
9. `core/src/main/java/io/legado/app/core/a2/huff2/Huff2Stats2.kt`（统计画像快照 + 累加器）

测试件（3）：

10. `core/src/test/java/io/legado/app/core/a2/markov2/Markov2Test.kt`
11. `core/src/test/java/io/legado/app/core/a2/entropy2/Entropy2Test.kt`
12. `core/src/test/java/io/legado/app/core/a2/huff2/Huff2Test.kt`

## §2 查重记录（开写前跑完，命令原文 + 输出）

命令 ① `find core app -type d | grep -iE 'markov|entropy|huff|prob'`

- 开写前输出：空（exit=1），无同域目录。

命令 ② `grep -rn --include=*.kt -iE 'class .*(Markov|Entropy|Huffman|Histogram|Probability)' core app`

- 开写前命中两条既有同语义旁支（对照组，**判废恒 0，禁删禁改**）：
  - 对照组：`core/src/main/java/io/legado/app/core/a2/statx2/Histogram.kt`（`data class HistogramResult`，频次直方图，统计描述口径，非马尔可夫 / 熵 / 霍夫曼）
  - 对照组：`core/src/main/java/io/legado/app/core/text/layout/luma/Histogram.kt`（`data class Histogram`，亮度直方图，落在禁碰的 core/text 域，仅留档不动）
- 新包命名已带 `2` 后缀（markov2 / entropy2 / huff2），与上述旁支不同域。

命令 ③ `git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|util|stats)/'`

- HEAD 树内 a2/util/stats 路径共 864 行（开写前）；其中 `markov|entropy|huff` 二次过滤命中空（exit=1），HEAD 无同域已提交件。

命令 ④ `git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(markov|entropy|huff)'`

- 输出空（exit=1），origin/green 分支无同域已提交件。

## §3 三包契约

### 3.1 markov2（一阶马尔可夫链内核）

- `MarkovChain2(sequence: List<String>, smooth: MarkovSmooth2 = NONE, addK: Double = 1.0)`
  - `states(): List<String>`：词表，按首次出现顺序。
  - `mark(): MarkovMark2`：构造回执三态。
  - `transitionCount(from, to): Long`：实测转移次数；词表外回 0。
  - `row(from): MarkovRow2`：整行转移回执（出度、格表、行概率和、三态）。
  - `probability(from, to): Double`：单点转移概率；词表外回 0.0。
  - `predict(from, limit): List<TransitionCell2>`：概率降序，同概率按目标字典序兜底；limit<0 夹到 0。
  - `legality(): ChainLegality2`：空链不通过；非零出行概率和须在 1e-9 内归 1；零出度状态记吸收态提示；零边链不通过。
- 平滑口径：NONE `c/total`；LAPLACE `(c+1)/(total+V)`；ADD_K `(c+k)/(total+kV)`。addK<0 夹到 0、>100 夹到 100，标 CLAMPED。
- `Markov2Stats2`：`companion object { val Empty }` + `Markov2Stats2Recorder.snapshot()`，字段 rounds/buildCount/rowCount/queryCount/predictCount/legalityCount/assumedCount/clampedCount/invalidCount。

### 3.2 entropy2（信息量内核）

- `Entropy2.shannonEntropy(probs: List<Double>, base: Double = 2.0): EntropyResult2`
- `Entropy2.conditionalEntropy(joint: List<List<Double>>): EntropyResult2`（行 X、列 Y）
- `Entropy2.mutualInformation(joint: List<List<Double>>): MiResult2`（I=H(X)+H(Y)-H(X,Y)）
- `Entropy2.klDivergence(p, q): KlResult2`（单位 nat；Q 零概率而 P 正质量回 +Inf）
- 零概率处置：0·log0=0 跳过；负概率 INVALID；质量和偏离 1 超 1e-9 内部归一标 CLAMPED；对数底 ≤0 夹回 2.0；空质量表 ASSUMED 熵 0。
- `Entropy2Stats2`：`companion object { val Empty }` + `snapshot()`，字段 rounds/entropyCount/conditionalCount/miCount/klCount/assumedCount/clampedCount/invalidCount。

### 3.3 huff2（霍夫曼编码内核）

- `Huffman2.build(freq: Map<String, Int>): HuffTree2`：优先队列自实现（列表 + 每次按 (freq, minSymbol) 排序取最小，O(n²)）；同频次按子树最小符号字典序兜底，码表确定性可复现。
- `Huffman2.prefixFreeCheck(table: List<HuffCode2>): PrefixCheck2`：两两前缀比对自校验。
- `Huffman2.encode(tree, symbols: List<String>): HuffEncode2`：拼前缀码；遇未知符号截断，回已编码部分。
- `Huffman2.decode(tree, bits: String): HuffDecode2`：沿树走位；非法位字符 INVALID；尾串残缺 CLAMPED；单叶子树逐位解出该符号。
- 左支 0、右支 1；单符号退化码 `0`，标 ASSUMED；空表 / 负频次 INVALID 空树。
- `Huff2Stats2`：`companion object { val Empty }` + `snapshot()`，字段 rounds/buildCount/encodeCount/decodeCount/validateCount/assumedCount/clampedCount/invalidCount。

## §4 45 条测试清单（正例 / 边界 / 非法）

### markov2（15）

1. `countsFirstOrderPairs` 正例：A B A B A，A→B=2、B→A=2、A→A=0，词表 [A,B]。
2. `noneSmoothingRowProbability` 正例：NONE 下 A→B=1.0、A→A=0.0，行和 1.0。
3. `laplaceSmoothingProbability` 正例：LAPLACE P(A→A)=0.25、P(A→B)=0.75。
4. `addKSmoothingProbability` 正例：k=0.5，P(A→A)=1/6、P(A→B)=5/6。
5. `rowProbabilitySumsToOne` 正例：两行概率和均 1.0。
6. `predictTieBreakByTarget` 正例：同概率按目标字典序，predict 顺序 B、C。
7. `legalityValidChain` 正例：双链两边合法，理由表空，edgeCount=2。
8. `singleTokenAssumed` 边界：单 token 标 ASSUMED，零边链合法性不通过。
9. `emptySequenceInvalid` 边界：空序列标 INVALID，词表空，合法性不通过。
10. `absorbingStateReasonRecorded` 边界：B 无出度记吸收态提示，A 行仍合法。
11. `negativeAddKClamped` 边界：负 k 夹到 0 标 CLAMPED，概率退化为 NONE 口径。
12. `zeroOutgoingRowAssumed` 边界：零出度行标 ASSUMED，单点概率 0.0。
13. `unknownSourceInvalid` 非法：词表外源状态 INVALID 空行，predict 空表。
14. `unknownTargetZero` 非法：词表外目标计数与概率均 0。
15. `statsSnapshotBuckets` 统计：快照三态分桶对账；Empty 基线全零。

### entropy2（15）

1. `uniformTwoEntropyOneBit` 正例：[0.5,0.5] 熵 1.0 bit，零计数 0。
2. `deterministicEntropyZero` 正例：[1.0] 熵 0.0，PLAIN。
3. `fourUniformEntropyTwoBits` 正例：四值均匀熵 2.0 bit。
4. `conditionalIndependentEntropyOneBit` 正例：独立联合表条件熵 1.0 bit。
5. `conditionalDeterministicEntropyZero` 正例：一一对应联合表条件熵 0。
6. `mutualInformationIndependentZero` 正例：独立变量 MI=0，H(X)=1、H(XY)=2。
7. `mutualInformationBijectionOneBit` 正例：一一对应 MI=1 bit，H(X)=H(Y)=1。
8. `klIdenticalZero` 正例：同分布 KL=0，PLAIN。
9. `klAsymmetricValue` 正例：D(P‖Q)=0.5·ln(4/3) nat≈0.143841036。
10. `klZeroInQInfinite` 边界：Q 零概率而 P 正质量，散度 +Inf，CLAMPED，zeroInQ=1。
11. `emptyMassAssumed` 边界：空质量表 ASSUMED 熵 0。
12. `zeroProbabilitySkipped` 边界：零概率项跳过，zeroCount=1，熵 0。
13. `massRenormalizedClamped` 边界：[1,1] 内部归一后熵 1.0，CLAMPED。
14. `invalidBaseClampedToTwo` 边界：底 -3 夹回 2.0，熵 1.0，CLAMPED。
15. `negativeMassInvalidAndStats` 非法 + 统计：负概率 INVALID 熵 0；快照三态分桶对账，Empty 全零。

### huff2（15）

1. `buildCodeTableDeterministic` 正例：A5 B2 C1 D1，码表 A=1、B=00、C=010、D=011，leafCount=4。
2. `builtTablePrefixFree` 正例：生成码表前缀无歧义自校验通过。
3. `encodeRoundTripBits` 正例：ABCD 编码 `100010011`，解码往返一致。
4. `singleSymbolDegenerate` 边界：单符号退化码 0，AAA 编码 `000` 往返，ASSUMED。
5. `frequencyPreserved` 正例：码表保留频次，A 频次 5。
6. `codeLengthMonotonic` 正例：码长 A1≤B2≤C3=D3。
7. `repeatedSequenceRoundTrip` 边界：ABAB 编码 `100100` 往返一致。
8. `zeroFrequencySymbolRetained` 边界：零频次符号仍进码表，leafCount=2。
9. `prefixViolatorDetected` 边界：手工码 `0` 与 `01` 被判前缀冲突。
10. `emptyFrequencyInvalid` 非法：空频次表 INVALID 空树，root null。
11. `negativeFrequencyInvalid` 非法：负频次 INVALID 空树。
12. `encodeUnknownSymbolInvalid` 非法：遇未知符号截断，bits=`1`、count=1，INVALID。
13. `decodeIllegalCharInvalid` 非法：位串含 `2`，INVALID，符号空。
14. `incompleteTailClamped` 边界：尾串残缺标 CLAMPED，回已解出的 [A]。
15. `statsSnapshotBuckets` 统计：快照三态分桶对账；Empty 基线全零。

## §5 四闸末行原文

闸① 语法预检：`python3 data_scripts/kotlin-syntax-lint.py <12 文件>` → 末行 `KOTLIN-LINT: PASS（12 个文件）`。

闸② 禁 import 扫描：`grep -rn --include=*.kt -E "android\.|androidx\.|io\.legado\.app\.ui" <三包 main>` → 无命中（exit=1）。

闸③ 测试清点：`grep -c "@Test" <三包 test>` → markov2=15、entropy2=15、huff2=15；无 `@Ignore`、无裸 `assertNotNull`；测试函数名无 JVM 非法字符。

闸④ 跨包 / 孤儿扫描：三包互相 `import io.legado.app.core.a2.<他包>` 无命中（exit=1）；`check-orphan-entries.py --list` 过滤 markov|entropy|huff 无命中（exit=1）；既有 main 源码无新符号引用（测试为唯一引用方，纯内核层口径）。

## §6 三态说明

三包共用同一四值枚举口径（包内各自声明，不跨包引用）：PLAIN 正常；ASSUMED 推定（无样本可测，按占位口径）；CLAMPED 钳制（参数越界夹回端点 / 残缺兜底）；INVALID 非法（输入不成立，结果不进正式统计口径）。

- markov2：ASSUMED=单 token 无转移 / 零出度行；CLAMPED=addK 越界；INVALID=空序列 / 词表外查询。
- entropy2：ASSUMED=空质量表；CLAMPED=质量和不归一内部归一 / 底非法夹回 / Q 零概率处散度 +Inf；INVALID=负概率 / 长度不齐 / ragged 行。
- huff2：ASSUMED=单符号退化码表；CLAMPED=尾串残缺；INVALID=空表 / 负频次 / 未知符号 / 非法位字符。

## §7 二阶三阶影响

- 直接效果：三个纯计算内核落位，可被上层检索 / 推荐 / 压缩 / 统计口径层直接调用；当前无既有调用方，属新增能力面，不改既有行为。
- 二阶影响：
  - 三包互相不 import，各自可独立被引用、独立单测；后续若上层要把马尔可夫转移概率喂给熵 / 互信息口径，应由上层组装，不在内核层耦合。
  - 统计画像件只计数不参与计算，recorder 实例内可变字段不跨对象共享；上层换 recorder 实例不影响内核结果。
- 三阶影响 / 维护成本：
  - 命名带 `2` 后缀与仓内既有 a2 批次并存；接手人需知道 `ngram2` 是 n-gram 计数 + 困惑度口径，`markov2` 是状态转移链 + 合法性校验，二者角度不同，不要合并。
  - 霍夫曼优先队列用 O(n²) 列表排序自实现，符号规模上限由上层约束；若未来符号量到上千，需换堆实现，接口签名可不动。
- 反例与边界（先假设本方案有误，找反例）：
  - 空数据：空序列 / 空质量表 / 空频次表均有 ASSUMED 或 INVALID 回执，不抛异常、不出空白态。
  - 零概率 / 零频次：熵按 0·log0=0 跳过；霍夫曼零频次符号仍进码表；马尔可夫未见目标在行内占位展开。
  - 极端参数：负 k、非法底、负频次、未知符号、非法位字符、尾串残缺，均有钳制或非法回执兜底。
  - 同名消歧：与既有 `statx2/Histogram`、`text/layout/luma/Histogram` 不同域，未判废未删除。
- 认知成本：新增三个概念层（转移链 / 信息量 / 前缀码），每层一个核心件 + 一个回执件 + 一个画像件；公开入口均在 KDoc 写明口径，无需跨文件上下文即可读懂。

## §8 未验证项

- 未本地编译（禁跑 gradlew/gradle/javac/kotlinc）；类型解析、泛型、sealed 穷尽分支未经编译器证实。
- 未跑单测；45 条断言的期望值经 Python 独立复算常数（KL=0.5·ln(4/3)≈0.143841036、LAPLACE 0.25/0.75、ADD_K 1/6 与 5/6、霍夫曼编码 `100010011` 往返），但 JVM 实跑结果待 CI。
- 未在真机 / 上游链路接线；新符号当前仅测试引用，属纯内核层预留。
- 待 green-next 云端 CI 编译 + 单测全绿后，方可并入正式交付。

域: core/a2/markov2,core/a2/entropy2,core/a2/huff2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W360 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 2
