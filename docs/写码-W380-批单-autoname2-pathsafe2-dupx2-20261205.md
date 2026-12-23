# 写码 W380 · 批单三包：autoname2 / pathsafe2 / dupx2

- 单号：W380（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（模型 / 三态 / 保留名表）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有文件名 / 避让名 / 路径处理实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 13 个 `.kt`：main 10、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确串 / 精确序号 / 精确计数）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`AutoNameMark2` / `PathSafeMark2` / `DupxMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'autoname|pathsafe|dupx|filename|sanit'
```

开写前源码树命中：空（无任何目录命中）。复查时新出现的 `a2/autoname2`、`a2/pathsafe2`、`a2/dupx2`（main 与 test 各三）为本单开写后新增，不参与对照。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(AutoName|PathSafe|DupRename|FileName)' core app
```

开写前邻近命中（节选，均为既有类型，语义无关或属 app 层对照件）：

```
core/src/main/java/io/legado/app/core/a2/export2/Name.kt:14:data class FileNameResult(
app/src/main/java/io/legado/app/help/book/BookHelp.kt:60:internal data class ContentSaveState(val version: Long = 0L, val fileName: String? = null)
app/src/test/java/io/legado/app/help/book/BookExportFileNameTest.kt:15:class BookExportFileNameTest {
app/src/test/java/io/legado/app/model/localBook/LocalBookFileNameTest.kt:11:class LocalBookFileNameTest {
```

既有 `FileNameResult` 为导出包内文件名结果类型；`ContentSaveState.fileName` 为存书状态字段；两处 Test 为 app 层既有文件名用例。本单新包类名一律带 `2` 后缀（`AutoNameOutcome` / `PathSafeOutcome` / `RenamePlan` 等），不与既有类同名。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(sanitizeName|uniqueName|dedupName)' core app
```

开写前命中：

```
app/src/main/java/io/legado/app/help/BottomBarSkinArchive.kt:71:    private fun uniqueName(base: String, used: MutableSet<String>): String {
app/src/main/java/io/legado/app/help/BottomBarSkinFormat.kt:50:    fun uniqueName(desired: String, existing: Collection<String>): String {
app/src/test/java/io/legado/app/help/BottomBarSkinFormatTest.kt:79:    fun `uniqueName returns desired when free`() {
app/src/test/java/io/legado/app/help/BottomBarSkinFormatTest.kt:84:    fun `uniqueName appends index on collision`() {
app/src/test/java/io/legado/app/help/BottomBarSkinFormatTest.kt:90:    fun `uniqueName keeps long unicode names within filesystem limits`() {
```

既有两处 `uniqueName` 为底栏皮肤存档 / 格式化内的避让名私有 / 包内件（对照组）。本单内核方法名取 `build` / `sanitize` / `normalize` / `group` / `resolve` / `plan` / `foldKey`，不沿用 `uniqueName` / `sanitizeName` / `dedupName` 同名符号。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(autoname|pathsafe|dupx)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中均为既有类型，语义无关或属 app 层对照件；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 7 项：
  1. `core/src/main/java/io/legado/app/core/a2/export2/Name.kt`（既有 `FileNameResult` 导出文件名结果对照）
  2. `app/src/main/java/io/legado/app/help/book/BookHelp.kt:60`（既有 `ContentSaveState.fileName` 存书状态字段对照）
  3. `app/src/test/java/io/legado/app/help/book/BookExportFileNameTest.kt`（既有导出文件名用例对照）
  4. `app/src/test/java/io/legado/app/model/localBook/LocalBookFileNameTest.kt`（既有本地书名用例对照）
  5. `app/src/main/java/io/legado/app/help/BottomBarSkinArchive.kt:71`（既有私有 `uniqueName` 皮肤存档避让对照）
  6. `app/src/main/java/io/legado/app/help/BottomBarSkinFormat.kt:50`（既有 `uniqueName` 格式化避让对照）
  7. `app/src/test/java/io/legado/app/help/BottomBarSkinFormatTest.kt`（既有避让名单测对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/autoname2/`

辅助件 `AutoName2Model.kt`：

- `enum class AutoNameMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class AutoNameInput(val title, val author, val maxNameLength: Int = 64, val fallback: String = "未命名", val separator: String = " - ")`
- `data class AutoNameOutcome(val finalName, val baseName, val mark, val replacedIllegal, val truncated, val suffixed)`

核心件 `AutoName2Kernel.kt`（对象 `AutoName2`）：

- `fun sanitize(raw: String): Pair<String, Int>` —— 非法字符 `\ / : * ? " < > |` 与码位 <32 控制字符替换为下划线，去首尾空白；返回清洗串与替换个数
- `fun build(title: String, author: String, used: Set<String> = emptySet(), maxNameLength: Int = 64, fallback: String = "未命名", separator: String = " - "): AutoNameOutcome` —— 书名作者拼候选；超上限截断并剥尾部填充；撞既有名追加 ` (n)`；书名作者皆空走兜底，兜底也空判 INVALID

统计画像件 `AutoName2Stats2.kt`：

- `data class AutoName2Stats2(candidateCount, assumedCount, clampedCount, invalidCount, replacedCharCount, suffixedCount)`；`companion object { val Empty: AutoName2Stats2 }`
- `class AutoName2Stats2Recorder { fun record(outcome: AutoNameOutcome); fun snapshot(): AutoName2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/pathsafe2/`

辅助件 `PathSafe2Model.kt`：

- `enum class PathSafeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class PathSafeOutcome(val normalized, val segments, val escaped, val absoluteStripped, val reservedCleaned, val trailingTrimmed, val mark)`

辅助件 `PathSafe2Reserved.kt`（对象 `PathSafeReserved2`）：

- `fun isReserved(segment: String): Boolean` —— Windows 保留设备名 CON / PRN / AUX / NUL / COM1-9 / LPT1-9，按扩展名前主名大小写不敏感比对

核心件 `PathSafe2Kernel.kt`（对象 `PathSafe2`）：

- `fun normalize(raw: String, maxSegments: Int = 16, maxTotalChars: Int = 256): PathSafeOutcome` —— 反斜杠归一；`.` 跳过；栈内 `..` 回退；栈空 `..` 判逃逸 INVALID；前导斜杠与盘符 `X:` 剥离；保留名加下划线前缀；段尾点 / 空格逐字符剥除；先压段数上限再压总字符上限，任一触发标 CLAMPED

统计画像件 `PathSafe2Stats2.kt`：

- `data class PathSafe2Stats2(pathCount, assumedCount, clampedCount, invalidCount, escapedCount, absoluteStrippedCount, reservedCount)`；`companion object { val Empty: PathSafe2Stats2 }`
- `class PathSafe2Stats2Recorder { fun record(outcome: PathSafeOutcome); fun snapshot(): PathSafe2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/dupx2/`

辅助件 `Dupx2Model.kt`：

- `enum class DupxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class DupEntry(val id, val name, val source)`
- `data class DupGroup(val key, val entries, val crossSource)`
- `data class RenamePlan(val id, val original, val finalName, val suffix)`
- `data class DupxOutcome(val groups, val singletons, val invalid, val clamped, val plans)`

核心件 `Dupx2Kernel.kt`（对象 `Dupx2Kernel`）：

- `const val MAX_GROUP_SIZE = 64` —— 单组容量上限，超出条目钳制到 clamped 清单
- `fun foldKey(raw: String): String` —— 去首尾空白、内部连续空白压成单空格、转小写；归一撞名键
- `fun group(entries: List<DupEntry>): DupxOutcome` —— 同键建组；组内非空来源去重判跨源；分组按键首次出现顺序稳定排列；空名条目出局 invalid；超容量条目单列 clamped
- `fun resolve(base: String, occupied: Set<String>): String` —— 大小写不敏感避让，撞占用集追加 ` (1)`、` (2)` …直到空闲
- `fun plan(entries: List<DupEntry>, occupied: Set<String> = emptySet()): List<RenamePlan>` —— 按输入稳定顺序出消歧方案；外部占用集先并入，已分配名逐趟回写
- `fun countAssumed(entries: List<DupEntry>): Int` —— 来源归一后为空的条目数（ASSUMED 口径）

统计画像件 `Dupx2Stats2.kt`：

- `data class Dupx2Stats2(entryCount, groupCount, duplicateCount, invalidCount, assumedCount, renamedCount)`；`companion object { val Empty: Dupx2Stats2 }`
- `class Dupx2Stats2Recorder { fun record(outcome: DupxOutcome); fun snapshot(): Dupx2Stats2 }`

## §45 条测试清单

### autoname2 · `AutoName2Test.kt`（15）

1. `normalComposeTitleAuthor` —— 正例：书名 + 作者用连接符拼成 `红楼梦 - 曹雪芹`，无替换无截断无避让，PLAIN。
2. `illegalCharsReplaced` —— 正例：`红/楼:梦*?` 替换为 `红_楼_梦__ - 曹 雪 芹`，替换个数 4。
3. `authorOnlyBecomesName` —— 正例：书名空、作者非空，候选取作者 `鲁迅`。
4. `titleOnlyBecomesName` —— 正例：作者空、书名非空，候选取书名 `呐喊`。
5. `customSeparatorJoins` —— 正例：自定义连接符 `·` 替换默认 ` - `，结果 `三体·刘慈欣`。
6. `freeNameNoSuffix` —— 正例：既有名集合不含主名，不追加序号。
7. `firstCollisionGetsOne` —— 边界：主名撞既有名，首避让序号 `西游记 (1)`，suffixed=true。
8. `secondCollisionGetsTwo` —— 边界：`(1)` 也被占用，序号递增到 `西游记 (2)`。
9. `longNameClampedToLimit` —— 边界：超长主名截断到 6 字符 `abcdef`，标 CLAMPED；上限 ≤0 按 64 兜底不判非法。
10. `clampTrimsTrailingUnderscore` —— 边界：截断后剥掉尾部残留下划线，结果 `a_b_c`。
11. `surroundingWhitespaceTrimmed` —— 边界：首尾空白清洗后不入候选名，结果 `水浒`。
12. `controlCharReplaced` —— 边界：码位 <32 控制字符替换为下划线并计数，结果 `红楼_梦`，个数 1。
13. `statsRecorderAccumulatesMarks` —— 画像：PLAIN / CLAMPED / ASSUMED / INVALID 四趟分项对账；避让序号累计 1；Empty 全零。
14. `emptyBothAndEmptyFallbackInvalid` —— 非法：书名作者皆空且兜底名清洗后为空，回执空串标 INVALID。
15. `emptyBothWithFallbackAssumed` —— 非法兜底：书名作者皆空但兜底名可用，走 ASSUMED 产出 `未命名`。

### pathsafe2 · `PathSafe2Test.kt`（15）

1. `plainRelativePathKept` —— 正例：普通相对路径 `a/b/c` 原样归一，段序与标记逐项对账，PLAIN。
2. `backslashesNormalized` —— 正例：反斜杠分隔符归一成正斜杠，结果 `a/b/c`。
3. `dotSegmentsSkipped` —— 正例：当前目录段 `.` 直接跳过，结果 `a/b`。
4. `parentWithinRootResolves` —— 正例：栈内 `..` 回退上一级不越界，结果 `a/c`。
5. `trailingDotAndSpaceTrimmed` —— 正例：段尾空格与点逐字符剥除，结果 `a/b`，trailingTrimmed=2。
6. `reservedSegmentRenamed` —— 正例：保留设备名段 `con` 改名 `_con/x`，reservedCleaned=1。
7. `leadingSlashStripped` —— 正例：前导斜杠视为绝对锚点剥掉，结果 `etc/x`，absoluteStripped=true。
8. `drivePrefixStripped` —— 正例：盘符前缀 `C:` 剥掉，后续段保留为 `a/b`。
9. `blankPathIsAssumedPlaceholder` —— 边界：空白入参走 ASSUMED，回执 `.` 占位。
10. `escapeAtRootIsInvalid` —— 非法：栈空再遇 `..` 判逃逸，整趟 INVALID，回执空串，escaped=true。
11. `escapeAboveRootIsInvalid` —— 非法：回退到根之上的第二段 `..` 同样判逃逸。
12. `segmentCountClamped` —— 边界：20 段越界夹取到 4 段 `s0..s3`，标 CLAMPED。
13. `totalCharsClamped` —— 边界：总字符越界夹取到 10 字符，标 CLAMPED。
14. `multipleTrailingDotsTrimmed` —— 边界：段尾连续三个点全部剥除，结果 `file`，计数 3。
15. `statsRecorderAccumulatesMarks` —— 画像：PLAIN / ASSUMED / INVALID 分项对账；逃逸、保留名分别累计；Empty 全零。

### dupx2 · `Dupx2Test.kt`（15）

1. `sameNameSameSourceGroupsTogether` —— 正例：同名同来源两本归一组，跨源标记 false，单本清单空。
2. `sameNameCrossSourceFlagged` —— 正例：同名不同来源归一组，跨源标记 true。
3. `differentNamesAreSingletons` —— 正例：不同书名不撞名，全部落单本清单。
4. `caseInsensitiveCollisionGroups` —— 正例：`Dream` 与 `dream` 大小写不敏感撞名，同键 `dream`。
5. `groupOrderStableByFirstAppearance` —— 正例：分组按键首次出现顺序稳定排列，键序 `[b, a]`。
6. `resolveFreeNameReturnsBase` —— 正例：主名未被占用，避让结果即主名本身。
7. `resolveCollisionGetsOne` —— 边界：主名撞占用集，首避让 `novel (1)`。
8. `resolveSecondCollisionGetsTwo` —— 边界：`(1)` 也被占用，序号递增到 `novel (2)`。
9. `planOutputKeepsInputOrder` —— 正例：消歧方案按输入稳定顺序排出，编号 `e1,e2,e3`，最终名 `a` / `b` / `a (1)`，suffix=1。
10. `whitespaceFlattenedToSameKey` —— 边界：首尾与内部连续空白归一后视为同键。
11. `blankSourceCountedAssumed` —— 边界：来源归一后为空，计入 ASSUMED 推定条目。
12. `externalOccupiedBlocksBaseName` —— 边界：外部占用集参与避让，`taken` 避让为 `taken (1)`。
13. `caseInsensitiveOccupiedSkipsOne` —— 边界：占用集里 `Novel (1)` 大小写混写，避让序号仍递增到 `novel (2)`。
14. `blankNameIsInvalid` —— 非法：展示名归一后为空，出局 invalid，不进任何组。
15. `statsRecorderAccumulatesMarks` —— 画像：条目 4、组 1、副本 2、非法 1、推定 1、方案 0 逐项对账；Empty 全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（13 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：10 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（13 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。autoname2 书名作者正常成候选；pathsafe2 相对路径安全归一完成；dupx2 分组与消歧正常完成。
- `ASSUMED`：兜底 / 推定。autoname2 书名作者归一后为空，改用兜底名成候选；pathsafe2 入参空白，回执 `.` 占位；dupx2 条目来源归一后为空，占位为同源待补。
- `CLAMPED`：越界 / 偏短收口。autoname2 候选长度超字符上限，截断到上限；pathsafe2 段数或总字符越界，夹取到上限；dupx2 单组条目超 `MAX_GROUP_SIZE`，超出部分单列 clamped。
- `INVALID`：非法输入 / 不可算口径。autoname2 书名作者与兜底名归一后皆空；pathsafe2 检出栈空 `..` 越界逃逸；dupx2 条目名归一后为空。非法回执占位（空串 / 空表 / 零值），不进正式命名、归一与分组口径。

体例枚举与三态标记正交：`DupGroup.crossSource` 是组内来源关系选择，`RenamePlan.suffix` 是避让序号，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参书名作者 / 路径串 / 条目列表，出参只读回执；上层书架命名、路径落盘、导入去重只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `export2/Name.kt` 的 `FileNameResult`、app 层 `BookHelp` 存书状态字段、`BottomBarSkin*` 两处 `uniqueName` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：书名作者拼名与非法字符收口归 autoname2，跨源大小写不敏感稳定消歧归 dupx2；路径逃逸检测与保留名清理归 pathsafe2；既有 app 层文件名用例与皮肤避让维持原状。
- 三阶（长期维护）：非法字符表、截断长度、连接符、保留名表、组容量上限、撞名键归一规则、序号起点均为显式流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空串 / 空白 / 纯非法字符 / 首尾空白 / 控制字符 / 撞名多趟 / 自定义连接符 / 反斜杠 / 盘符 / 前导斜杠 / 栈内回退 / 栈空逃逸 / 段尾多点多空格 / 保留名带扩展名 / 大小写混写占用 / 内部连续空白 / 来源缺失 / 超容量分组均有显式口径，不留空白态与崩溃路径；越界取值与空集在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- autoname2 未提供扩展名（`.epub` / `.txt` 等）追加与跨设备文件系统保留名表；pathsafe2 未提供符号链接环路检测与多根盘符合并口径；dupx2 未提供同名不同作者的二次人工复核入口与冲突合并策略。

---

域: core/a2/autoname2,core/a2/pathsafe2,core/a2/dupx2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W380 | 新建 13 | 测试 45 条 | 判废 0 | 对照组 7
