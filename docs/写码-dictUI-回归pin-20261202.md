# 写码-dictUI 回归 pin 契约测试（WB214 收尾）

分支 `wip/b-20261202`；本批只收尾三件已落盘 pin 测试，未新开题目、未新增生产类、未改任何既有生产件或既有测试件。三件均纯 JVM，仅调用既有公开签名，不反射私有成员，不引平台 / 视图类型。

## 一、交付清单与行数

测试目录：`app/src/test/java/io/legado/app/ui/dict/`。行数口径来自 `check-line-budget.py`（有效行 = 物理行 − 空行 − 纯注释行 − KDoc 块行）；断言条数为断言调用点（不含 `import org.junit.Assert.*` 行）。

| 新测试件 | @Test | 断言条数 | 物理行 | 有效行 | 注释密度 | 档位 |
| --- | --- | --- | --- | --- | --- | --- |
| DictPinQueryNormalizerContractTest.kt | 7 | 18 | 87 | 56 | 27% | IN-BAND |
| DictPinLookupHistoryContractTest.kt | 7 | 20 | 104 | 66 | 26% | IN-BAND |
| DictPinSenseExpandContractTest.kt | 8 | 19 | 123 | 83 | 20% | IN-BAND |
| 合计 | 22 | 57 | 314 | 205 | — | — |

DoD：合计 @Test 22 ≥ 18；每件 7 / 7 / 8 均 ≥ 6。

禁令自检（grep 实测）：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`；无 `assertTrue(true)` 占位；无空体 `@Test`；无空测试方法。

## 二、被 pin 文件 + 行号 + 断言条数表

### 2.1 DictPinQueryNormalizerContractTest.kt

被 pin 生产件：`app/src/main/java/io/legado/app/ui/dict/DictQueryNormalizer.kt`；字段 / 状态口径回源 `DictQueryState.kt`。

| 钉点测试（@Test） | 回源行号 | 断言条数 | 钉住的既有行为 |
| --- | --- | --- | --- |
| zero width joiner codepoints 200c and 200d are stripped | DictQueryNormalizer.kt:47,103 | 2 | 去零宽剔除 U+200C / U+200D（ZERO_WIDTH 集） |
| control gate runs before zero width strip and rejects without peeling | :32-33,44-47 | 4 | 控制字符闸先于折叠 / 去零宽；命中即拒，不剥除后放行 |
| first reported control codepoint follows source order | :83-88 | 2 | 左到右扫描，首现违规码点即返回 |
| non foldable punctuation is kept verbatim | :95-99 | 2 | halfWidth 未覆盖字符 else 返回 null，原样保留 |
| whole string key precedes token keys in fixed left to right order | :75-78 | 3 | 整串为首键，实义词根按序补入，linkedSetOf 确定序 |
| normalized state keeps raw input untouched | :64 | 2 | raw 原样留痕，不改入参字符串 |
| cleared blank input stays cleared on second pass | :50-51 | 3 | 归一后空词面落 Cleared；再归一结论不变 |

### 2.2 DictPinLookupHistoryContractTest.kt

被 pin 生产件：`app/src/main/java/io/legado/app/ui/dict/LookupHistoryStack.kt`；字段 / 状态口径回源 `LookupHistoryState.kt`。

| 钉点测试（@Test） | 回源行号 | 断言条数 | 钉住的既有行为 |
| --- | --- | --- | --- |
| back on empty history keeps empty unchanged | LookupHistoryStack.kt:87 | 3 | 空栈 / 游标 <0，回退原样返回 |
| forward on empty history keeps empty unchanged | :95 | 2 | 空栈 / 游标 <=0，前进原样返回 |
| word at exact max word length is accepted | :49 | 3 | 仅 `> MAX_WORD_LENGTH` 拒绝；等长边界放行 |
| duplicate of older cursor entry after back is rejected | :59-65 | 4 | 游标所在词条完全相同 → DUPLICATE，幂等无操作 |
| second reject unwraps prior snapshot instead of stacking reject | :116 | 3 | 当前已是拒绝态时回读其前一快照，不叠拒态 |
| clear from rejected state returns empty history | :38 | 2 | Clear 路由恒落 LookupHistoryState.Empty |
| normalize collapses tabs and newlines inside word | :129 | 2 | 裁首尾空白，内部连续空白压成单个空格 |

### 2.3 DictPinSenseExpandContractTest.kt

被 pin 生产件：`app/src/main/java/io/legado/app/ui/dict/SenseExpandMachine.kt`；字段 / 状态口径回源 `SenseExpandState.kt`。

| 钉点测试（@Test） | 回源行号 | 断言条数 | 钉住的既有行为 |
| --- | --- | --- | --- |
| expand sense rejected on idle state and idle preserved | SenseExpandMachine.kt:67,145-149 | 2 | 非展示态拒绝；isDisplayable 仅三态为真 |
| expand sense rejected on empty sense state | :67 | 2 | 空义项态非展示态，事件丢弃、保留原态 |
| expand all rejected on failed state and failed preserved | :95,116-124 | 3 | 失败态非展示态；保留词面与已携义项块 |
| load word at hard sense limit is accepted | :53 | 2 | 仅 `> MAX_SENSE_COUNT` 拒绝；等长边界放行 |
| expand all at soft cap boundary yields fully expanded without capped | :97 | 2 | 义项数 `<= EXPAND_ALL_CAP` 落 FullyExpanded，不标截断 |
| toggle rejected on idle state | :81 | 2 | 非展示态 / 越界拒绝，原样返回当前态 |
| load failed from idle yields failed with empty headword and blocks | :119-123 | 4 | 失败态词面 / 块取自当前态；空闲态为空 |
| collapse all rejected on failed state | :111 | 2 | 失败态非展示态，全折叠拒绝、保留原态 |

阈值回源（沿用既有常量，未自拟数字）：`MAX_WORD_LENGTH = DictLookupLimits.MAX_QUERY_LENGTH = 60`（DictLookupState.kt:77）；`MAX_SENSE_COUNT = 20`、`EXPAND_ALL_CAP = 5`、`DEFAULT_EXPANDED_COUNT = 1`（SenseExpandState.kt:77,85,92）。

## 三、已修正项 / 未验证项 / 命名映射

### 3.1 已修正项

无。逐件 Read 三件测试与其被 pin 源码（含对应 State 件）后，逐条断言与源码行为比对一致：闸序、首现码点、键序、快照回读、边界等长放行、非展示态拒绝、失败态留块等均与实现相符；本轮未改测试断言，亦未改任何生产件。

### 3.2 未验证项

- 未本地编译、未跑 JUnit 实跑（本棒禁编译、禁跑单测）；三件行为真值待云端 CI 跑过回填，红绿只认 CI。
- `check-core-purity.py` 判据只扫 `core/` 全量；本三件位于 `ui/dict` 测试目录，未被该闸直接覆盖，其平台 / 反向依赖合规性以第二节禁令自检 grep 为准。
- 顶层查重 `--new-only` 登记 4 组既有已入库件之间的重名债（core.globe / lib.dialogs / ui.book.explore / utils），均非本批三件，不阻断本次。
- 若 B 段 CI 暴露断言与实现不符，以源码既有行为为准修测试，不得反向改生产件迁就测试。

### 3.3 命名映射

| 本批 pin 测试类 | 被 pin 生产对象（State 件） | 既有等价行为单测 |
| --- | --- | --- |
| DictPinQueryNormalizerContractTest | DictQueryNormalizer（DictQueryState） | DictQueryNormalizerTest.kt |
| DictPinLookupHistoryContractTest | LookupHistoryStack（LookupHistoryState） | LookupHistoryStackTest.kt |
| DictPinSenseExpandContractTest | SenseExpandMachine（SenseExpandState） | SenseExpandMachineTest.kt |

既有行为单测覆盖主路径与各拒绝态，但断言不锚源码行号；本批三件只补既有件未钉的分支与边界钉点，不复述已覆盖主路径，无第二套口径、无同义实现并存（W22）。

### 3.4 机检末行原文（真实运行，未改写、未概括）

- 语法 lint（三新件）：`KOTLIN-LINT: PASS（3 个文件）`
- core 纯净闸（全量）：`✓ core 纯净：929 个 .kt 无平台/androidx 与 ui 反向依赖`
- 行数预算：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 顶层查重 `--files`：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only`：`TOP-LEVEL-DUP: PASS`
