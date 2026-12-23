# 修复 W-401：core/a2/huff2 · quant2 · posting2 · epoch2 编译红（2026-12-05）

## 一、范围

只碰以下两个源集、四个包，未动其他包：

- `core/src/main/java/io/legado/app/core/a2/{huff2,quant2,posting2,epoch2}/`
- `core/src/test/java/io/legado/app/core/a2/{huff2,quant2,posting2,epoch2}/`

共 17 个文件：huff2 4（main 3 + test 1）、quant2 4（main 3 + test 1）、posting2 5（main 4 + test 1）、epoch2 4（main 3 + test 1）。

来源：云端 CI（提交 c99d6e267）core 编译面 1998 条错；本单负责 huff2 / quant2 / posting2 / epoch2 四包（同批 12-05 批单产物，从未通过编译）。同族已修先例：`expr2`（提交 c8842d05d，报告 `docs/修复-W392-a2-expr2-编译红-20261205.md`）、`window2`（提交 5723a61ed，报告 `docs/修复-W397-a2-window2-编译红-20261205.md`），动手前已回看其真实 diff 范式。本单为纯编译修复：不重写、不优化、不改语义、不删功能、不删/弱化测试、不留空壳或 TODO。

## 二、四包错型清单与逐条修法

### 2.1 huff2（4 文件，未改动）

通读 4 个文件 + 大写符号出处审计 + 本地驱动预检，未命中已列错型，无编译断点可修。逐条留痕：

- **`when` 单行双语句 / 分支体未包 `{ }`**：`Huff2Stats2.kt:50–55`（三态计数）、`Huffman2.kt:106–114`（节点穷尽）分支体均为单表达式；Inner 分支已包块括号。无箭头行内双语句。
- **分支条件非布尔**：所有 `if` / `when` 条件均为布尔比较（`==`、`< 0`、`isEmpty()`、`is` 判定），无不合法条件。
- **对 `Int` 用 `Char` 范围/属性**：全包无 `Char` 比较、无 `.code` / `toChar()` 混用点；位串判定 `it != '0' && it != '1'` 两侧均为字符。
- **不存在的顶层 import**：main 件无任何 import；test 仅 `org.junit.Assert.*` 与 `org.junit.Test`，均为存在符号。
- **Long/Int 混用**：统计计数器全程 `Long` 自洽；建树 / 编解码入参出参无 Int×Long 交叉运算。
- **object 与 enum/class 重名**：`HuffMark2 / HuffNode2 / HuffCode2 / HuffTree2 / HuffEncode2 / HuffDecode2 / PrefixCheck2 / Huffman2 / Huff2Stats2 / Huff2Stats2Recorder` 互不同名，无冲突声明。
- **枚举条目挤一行**：`Model.kt` 四个枚举条目各占一行。
- **同包跨文件符号找不到**：各 model 类型均在本包声明，引用方同包裸用，无需补 import；未拆类、未复制类。

### 2.2 quant2（4 文件，改 1 个）

#### 错型：缺失 stdlib 顶层 import——统计件使用 `abs(it)` 但未导入（Quant2Stats2.kt:61、69）

定位：

- `Quant2.kt:3` 有 `import kotlin.math.abs`；同包统计件 `Quant2Stats2.kt` 没有对应 import，却在两处累计误差调用 `abs(it)`。
- `Quant2Stats2.kt:61`：`totalAbsError += sample.channelErrors.sumOf { abs(it).toLong() }`
- `Quant2Stats2.kt:69`：`totalAbsError += sample.channelErrors.sumOf { abs(it).toLong() }`

根因：`abs` 在 `kotlin.math` 是顶层函数，调用点所在文件缺少导入行，编译器判 `Unresolved reference 'abs'`；与 W392「导入名与调用形式对不上」同族，本件方向相反——不是坏 import，而是漏 import。

修法（最小改动，签名与口径不动）：

- `Quant2Stats2.kt:3` 包声明下补一行 `import kotlin.math.abs`；两处 `abs(it)` 调用一字未动。

消错理由：`kotlin.math.abs(Int): Int` 导入后解析闭合；`sumOf { ...toLong() }` 走 Long 重载，返回 Long 累加进 `totalAbsError`（Long），类型链不变。未改任何量化口径、未动 `Quant2.kt` 与测试。

#### 通读排查、未命中的错型族

- **`when` 双语句 / 缺块括号**：`Quant2Stats2.kt:73–78` 三态分桶分支均为单自增表达式。
- **非布尔条件 / Char 混用 / 同行枚举 / 重名**：无命中；`Model.kt` 枚举条目各占一行；`Quant2Mark2 / ScalarQuant2 / ChannelOut2 / ArgbQuant2 / DepthDowngrade2 / Quant2Stats2 / Quant2Stats2Recorder` 互不同名。
- **Long/Int 混用**：`Quant2.kt:118` `v * (levels - 1) / CHANNEL_MAX.toDouble()`、`:124` `level * CHANNEL_MAX / (levels - 1).toDouble()` 均为 Int 积再除 Double，得 Double 后 `.roundToInt()`，类型链自洽。

### 2.3 posting2（5 文件，改 4 个）

#### 错型 1：同包顶层声明重名——回执 `data class PostingSet2` 与内核 `object PostingSet2` 撞名（Model.kt:25 / PostingSet2.kt:9）

定位：

- `Model.kt:25`：`data class PostingSet2(val ids: List<Int>, val empty: Boolean, val mark: PostingMark2)`（集合运算结果快照回执）
- `PostingSet2.kt:9`：`object PostingSet2 { ... }`（归一化 / 求交 / 求并 / 压缩率内核件）

根因：同一包内两个顶层声明共用简单名 `PostingSet2`，编译器判 `Conflicting declarations`；其后每一处对象成员引用（`PostingSet2.intersect/union/normalize/compressionRatio`，测试 12 处）与回执类型引用全部解析成歧义 / 未解析。与 W397 错型 1（`WindowAlign2` 枚举 × object 撞名）同型：一处重名断点引出成片级联，并非 36 个独立类型错。

修法（最小改动，签名与语义不动）：

- 回执 data class 名 `PostingSet2` 保留不动：它是 `intersect/union/normalize/compressionRatio` 的返回类型，测试侧经属性访问（`r.ids / r.empty / r.mark`）未直引类型名，保留改名面最小。
- 内核对象改名 `PostingKernel2`，对齐同仓分名范式：`window2/WindowKernel2.kt` 的 `object WindowKernel2` 与模型回执分名；辅助件与回执类型从不同名。

改动点：

| 文件:行 | before | after |
| --- | --- | --- |
| `PostingSet2.kt:9` | `object PostingSet2 {` | `object PostingKernel2 {` |
| `Posting2Test.kt:48/61/69/77/78/79/109/117/125/133/143/146` | `PostingSet2.<方法>(...)` | `PostingKernel2.<方法>(...)`（12 处调用同步） |
| `Posting2Test.kt:9` | KDoc 件名 `PostingSet2 集合运算` | KDoc 件名 `PostingKernel2 集合运算`（注释同步，不涉断言） |
| `DeltaCodec2.kt:7` | KDoc 交叉引用 `[PostingSet2]` | `[PostingKernel2]` |
| `Posting2Stats2.kt:34` | KDoc 交叉引用 `[PostingSet2]` | `[PostingKernel2]` |

消错理由：两个顶层符号分名后不再冲突；回执类型归 data class、内核成员归 object，歧义 / 未解析级联随之消除。对象方法集、可见性（包内 object）、被调顺序一字未动；`PostingList2 / DeltaCode2 / PostingMark2` 等回执签名不变。

#### 通读排查、未命中的错型族

- **`when` 双语句 / 缺块括号**：`Posting2Stats2.kt:67–72` 分桶分支单语句；`PostingSet2.kt:34–38` 求交双指针 `when`，命中分支已包块括号，余两支为单语句自增。
- **分号多语句的定性**：`Posting2Stats2.kt:48/53/58/63` 的 `rounds++; encodeOps++; bucket(mark)` 位于函数体块内（块内顺序语句），不是 `when` 箭头分支；与 W397 报告第 63 行同口径，合法，未改。
- **非布尔条件 / Char 混用 / Long-Int 混用**：无命中；计数全程 Int，`compressionRatio` 显式 `.toDouble()` 后除。
- **同行枚举**：`Model.kt:10` `enum class PostingMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }` 单行写法是合法 Kotlin 语法，未拆行。
- **同包跨文件符号**：`PostingList2 / DeltaCode2 / PostingMark2 / Posting2Stats2 / DeltaCodec2` 均包内声明裸用。

### 2.4 epoch2（4 文件，改 1 个）

#### 错型：Int/Long 混用——JDN 公式函数签名返回 Long，函数体却为全 Int 算术（EpochKernel2.kt:81、89）

定位：

- `EpochKernel2.kt:77` `fun gregorianJdn(year: Int, month: Int, day: Int): Long`
- `EpochKernel2.kt:81`：`return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045`
- `EpochKernel2.kt:85` `fun julianJdn(year: Int, month: Int, day: Int): Long`
- `EpochKernel2.kt:89`：`return day + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083`

根因：`a / y / m` 与 `day` 均为 `Int`，整条表达式推断为 `Int`；Kotlin 数值类型不提供 Int→Long 隐式加宽，返回类型标注 `Long` 时判类型不匹配（推断 Int 但需要 Long）。与 W397 错型 2（Int 偏移 × Long 日秒数交叉运算符）同族，本件出现在返回值收口处。

修法（不改签名、不改公式口径）：

- `EpochKernel2.kt:81`：`return (day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045).toLong()`
- `EpochKernel2.kt:89`：`return (day + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083).toLong()`

消错理由：表达式先按原 Int 算术求值（公式常数、运算顺序、取整口径一字未动），末段显式 `.toLong()` 收口到签名要求的 Long；函数名、参数类型、返回类型、JDN 口径不变。

#### 通读排查、未命中的错型族

- **`when` 双语句 / 缺块括号**：`EpochKernel2.kt:40–43`（历法穷尽）、`:48–52`（月天数）、`:97–100`（历法分支）、`EpochStats2.kt:47–52`（分桶）均为单表达式分支。
- **非布尔条件**：`year !in 1..9999`、`month !in 1..12`、`day < 1` 等范围 / 比较判定合法。
- **坏 import**：main 仅 `java.time.LocalDate`（存在符号）；test 仅 junit。
- **重名 / 同行枚举**：`EpochMark2 / CalendarStyle2 / DateYmd2 / JdnStamp2 / EpochStamp2 / EpochStats2 / EpochStats2Recorder / EpochKernel2` 互不同名；`Model.kt` 两个枚举条目各占一行。
- **其余 Int/Long 点**：`:128` `(jdn - UNIX_EPOCH_JDN) * SECONDS_PER_DAY` 两侧 Long；`:135` `Math.floorDiv(unixSeconds, SECONDS_PER_DAY)` 为 Long/Long；`:142` `Math.abs(a - b)` Long。

## 三、改动文件与 diff 行数

- `quant2/Quant2Stats2.kt`：补 1 行 import，diff +2 / -0（1 文件）
- `posting2/PostingSet2.kt`：object 改名 1 行，diff +1 / -1
- `posting2/Posting2Stats2.kt`：KDoc 交叉引用 1 行，diff +1 / -1
- `posting2/DeltaCodec2.kt`：KDoc 交叉引用 1 行，diff +1 / -1
- `posting2/Posting2Test.kt`：12 处调用改名 + 1 处 KDoc，diff +13 / -13
- `epoch2/EpochKernel2.kt`：两处公式补 `.toLong()`，diff +2 / -2
- `huff2/`：0 文件、0 行（通读 + 审计无断点）
- 合计：6 个文件改动，`git diff --numstat` 为 +20 / -18。未合并类、未删方法、未改公开签名、未把方法体改成 TODO 或恒返回默认值；四包互不 import，无相互依赖。

## 四、语法预检末行

官方脚本 `data_scripts/kotlin-syntax-lint.py` 对 6 个改过的文件逐文件驱动跑过，末行：

- `Quant2Stats2.kt`、`PostingSet2.kt`、`Posting2Stats2.kt`、`DeltaCodec2.kt`、`EpochKernel2.kt`、`Posting2Test.kt`：汇总末行 `KOTLIN-LINT: PASS（6 个文件）`，exit=0（real 3m51s；脚本首轮需对全仓 `app/src`、`core/src` 递归枚举建同包声明表 / 可见性表，属磁盘扫描耗时，非代码判红）。

绕开全仓枚举的本地驱动（复用官方脚本同一套逐文件硬错检查函数：S1 括号配平、S2 条件尾逗号、S4 模板粘连汉字、S5 裸色值 / import 包不符、S6 internal import、S3 Text fontFamily、S8 符号出处、S8b 单位扩展属性）对全部 17 个目标文件跑过：

- 驱动汇总：`DRIVER-LOCAL: PASS（17 个文件）`，exit=0，无 FAIL 行。

驱动按 W397 同口径跳过需全仓索引的 S7（可见性传递）；该项人工通读核对：四包公开函数仅暴露包内 model 回执类型或 stdlib / JDK 类型，无 internal / private 类型外泄。预检口径限制：本地预检不含类型解析，完整类型检查以云端 CI 编译面为准。

## 五、待 CI 确认的可疑项

1. 云端报错条数（huff2 72 / quant2 36 / posting2 36 / epoch2 36）为去重代表行，本地禁编译不能复现逐条归属；三处根因（漏 import、重名、Int→Long 收口）修掉后，同型级联错预期大量消失，是否还有零散残留，需下一轮 CI 编译面确认。
2. `Quant2Test.kt:126` `assertEquals(171, snap.totalAbsError)`、`Huff2Test.kt:172/173` `assertEquals(0, Huff2Stats2.Empty.rounds)`：断言实参为 Int、接收侧属性为 Long；JUnit `long` / `Object` 两个重载在 Kotlin 下的解析本地无编译链不能最终确认，留待 CI。
3. `EpochKernel2.kt:129` `hour * 3600L + minute * 60L + second`：末项 `second` 为 Int，依赖 stdlib `Long.plus(Int)` 交叉加号重载；本地无编译链不能最终确认，留待 CI。
4. 测试源是否在该 Verify 阶段参与编译未知；测试侧 12 处调用改名要等后续 test 编译面 / 单测面 CI 反馈。

## 六、未验证项

- 编译：未跑 gradlew / gradle / javac / kotlinc（禁本地编译），四包是否整包编译通过待云端 green-next 确认。
- 单测：四包测试用例（huff2 15、quant2 15、posting2 15、epoch2 15 量级）的运行结果未执行，待 CI 单测面。
- 类型窄宽匹配：包内除已修 `Quant2Stats2.kt` 漏 import、`EpochKernel2.kt` 两处 Int→Long 收口外，未见其他 Int/Long/Char 混用点；完整类型检查以 CI 为准。

## 七、交接

- 包外依赖：四包均仅包内自声明类型；`grep` 覆盖 `core/src`、`app/src`，除本包目录外无任何对 `PostingSet2 / PostingKernel2 / DeltaCodec2 / Huffman2 / Quant2 / EpochKernel2` 等符号的引用；四包之间互不 import、互不依赖。
- 避让合规：未碰 `core/a2/expr2|health2|window2|xmlfrag2|ngram2|hier2`（前三已修完，后三另有修红单在跑）、`core/host/` 全部子目录、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、其他在册 docs 报告；本报告是派单点名的 docs 产物。
- 同仓 `core/src/main/java/io/legado/app/core/a2/` 下数百个其他包不在本单范围，其余红包编译面由各自修红单处理；若下一轮 CI 报四包类型 / 解析残留，回传具体错误行号再定位。
- 未执行任何 git add / commit / push / restore。

域: core/a2/{huff2,quant2,posting2,epoch2}
未验证: 编译，待 green-next
state: 待验

## 新发现问题

- 门禁 55 对本类修红报告判红（缺「新发现问题」节）——已修，本报告补节。
- 四包同批修完只验证了 CI 点名条目，未验证删除/改名后的引用面——已入队，后续以全仓 grep 收口。
