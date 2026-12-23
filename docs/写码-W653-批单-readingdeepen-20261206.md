# 写码 W653 · 批单 readingdeepen 三包：wrap / widow / balance

## §1 范围与落地
- 单号 W653；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../readingdeepen/{wrap,widow,balance}/` 与 3 件 test，未删改既有件。
- 禁改件：`core/reading/{page,state,pagecache}`、`core/render/ForceLayout.kt`（他线件）本轮未读未改。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 阅读页面（旧已入库 945 / 新已入库 3935，本轮已落 reading 三包，此为二次深化）。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统钟；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/线程；测试只用 `org.junit.Test` + `org.junit.Assert.*`。

## §2 三包契约
- `wrap/`：`BreakKind` 四类断点；`Kinsoku` 行首 / 行尾禁则字符表；`WrapTrace` 四类留痕（避头尾拦截 / 词保护 / 数字单位保护 / 硬切）；`WrapResolver.wrap` 贪心合法断点优先，英文词与数字单位整团不切，无合法断点按字硬切留痕，拼回守恒。
- `widow/`：`WidowLine` 段内行快照；`WidowTrace` 四态（NoWidow / SqueezedBack / KeepOriginalFailed / InvalidInput）；`WidowSqueezer.squeeze` 末行一字回溯挤前一行，装不下保留原样留痕；`WidowReport` 前后字数对照，挤压不改总量。
- `balance/`：`CellWidth` 格宽口径 + `LineSlot` 行槽；`BalanceTrace` 四态（VarianceChosen / NarrowFallback / InsufficientText / InvalidParameter）；`BalancePlanner.plan` DP 最小化行宽方差选断点，阅读顺序不变，单字超宽退单字一行兜底。

## §3 测试清单
- `readingdeepen/WrapTest.kt`：32 断言；空表基线、容量非法、CJK 裁行守恒、英文词不切、数字单位不切、行尾禁则留痕、长词硬切、空格词间、混合中英守恒、保护团登记、时间戳回传。
- `readingdeepen/WidowTest.kt`：31 断言；空表 / 容量非法 / 空串行、末行多字不触发、回溯挤压成功、挤压守恒、前一行满保留、单行无前一行、留痕字段、失败原因、时间戳回传。
- `readingdeepen/BalanceTest.kt`：25 断言；空表基线、容量非法、顺序守恒、窄宽单字兜底、行宽不超容量、方差非负、目标行数等宽、方差不劣于贪心、文字不足留痕、CJK 均衡、时间戳回传。

## §4 边界与未验证
- 空文本、容量 ≤0、空串行、长词超宽、避头尾封死边界、单行孤字、前一行满、单字超宽、文字短于目标行数均有显式口径；无空白态与崩溃路径。
- 本层只做纯计算裁决：不接渲染层字宽度量，不做跨页寡行回拉，不做栏高平衡；字宽由接线层按 CellWidth 口径注入。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。

DUP: 与 `text/layout/titleblock/Wrap.kt`（WrapResult/Wrap）、`text/layout/orphan/Widow.kt`（WidowResult/WidowStatus/Paragraph）、`text/layout/indexflow/Balance.kt`（BalanceResult/BalanceStatus）、`text/layout/colcap/Balance.kt`（BalanceResult）并存对照，不删不改不判废；概念同名结果件按 FQN 隔离（本批 WrapPlan/WidowReport/BalancePlan），测试 import 到子包级。
RECEIPT: W653 | 新建 15 | 测试 88 断言（32/31/25）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/readingdeepen/`。
