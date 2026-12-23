# 写码 W652 · 批单 sourcedeepen 三包：version / stale / toggle

## §1 范围与落地
- 单号 W652；落地 2026-12-07；仓库根 `legado/`；全新建 `core/.../sourcedeepen/{version,stale,toggle}/` 12 main + 3 test，未删改既有件；`core/source/rulecheck`（W620 已入库）只读不碰。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 第 55 行「书源规则」面（旧 378 / 新 598，本轮已落 rulecheck，此为二次深化）。
- core 纯 JVM：时间入参 `nowMs:Long`（仅 stale 留检测时刻）；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；测试只用 `org.junit.Test` + `Assert.*`。

## §2 三包契约
- `version/`：`VersionTag` 回查键 + 原始串；`SemVersion` 三段数值 + `ParseState` OK/MISSING/INVALID + `CompareVerdict` NEWER/OLDER/EQUAL/UNCOMPARABLE；`VersionTrace`/`VersionReport`/`VersionPlan`；`VersionComparator` 语义解析（缺段补 0）、缺失按最旧、非法兜底不抛、任一非法即不可比。
- `stale/`：`StaleRule` 命中/样本计数；`Verdict` FRESH/STALE/INSUFFICIENT + `Cause` ZERO_HIT/LOW_RATE/INSUFFICIENT_SAMPLE/NONE；`StaleEntry`/`StalePlan`；`StaleDetector` 样本闸门先于阈值，零样本不除零，按原因分组，`recordedAtMs` 留检测时刻。
- `toggle/`：`ToggleRule` 库存件；`ToggleAction` ENABLE/DISABLE + `ToggleSelection`（id/来源/分组混选）；`ToggleCounts`/`TogglePlan`；`ToggleBatcher` 并集归集、按 id 去重、越界 id 剔除留痕、noop 与改写计数、快照隔离不改入参。

## §3 测试清单
- `VersionTest.kt`：28 断言；三段解析、缺段补零、新旧/相等、主版本压次版本、缺失按最旧、双缺失相等、非法不抛、不可比双侧留痕、空段非法、正常无留痕、空白 ruleId 非法、原始串回留。
- `StaleTest.kt`：30 断言；达标可用、低命中衰退、零命中完全失效、样本不足、零样本不除零、阈值边界相等可用、负计数/超样本/阈值越界/负下限/空白 id 非法、原因分组、三类计数、时刻回传、空表。
- `ToggleTest.kt`：34 断言；来源启用、分组停用、混选并集、重复 id 去重、越界留痕、noop、停用快照、空库存、库存重复 id 非法、空白选择 id 非法、计数一致、方向回传、交叉命中只算一次。

## §4 边界与未验证
- 空表、空白/重复 id、负计数、命中超样本、阈值越界、零样本、缺段版本、非法版本串、重复选择、越界 id 均有显式口径；无空白态与崩溃路径。
- 本层只做纯计算：不接视图、不持久化、不读时钟；版本号不做预发布/构建元数据（`-rc`/`+build`）比较，归因与落库由接线层完成。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。

DUP-1: `stale.Verdict` 与 a11y/guard、anomaly、backup/verify、imports/dup、map3ddeepen/cull、motion/spring、note、pageflip/settle、search/suggest、text/layout 等同名 `Verdict` 并存对照，FQN 隔离，互不引用，不删不改不判废。
DUP-2: 三包密封态 `Success`/`Empty`/`InvalidParameter`（version 无 Empty）与 timelinedeepen、rulecheck 同名状态按 FQN 隔离，测试 import 到子包级。
DUP-3: 与既有 `source/rule`（RuleExpr/RuleStats/SelectorChain/UrlTemplate）、`source/rulecheck`（W620）、`source/clean`、`source/merge` 同属书源规则域；本包只做版本比对/失效检测/批量启停，不回改 rulecheck。

RECEIPT: W652 | 新建 15 | 测试 92 断言（28/30/34）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/sourcedeepen/`。
