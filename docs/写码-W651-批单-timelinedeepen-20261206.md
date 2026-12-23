# 写码 W651 · 批单 timelinedeepen 三包：density / ticks / split

## §1 范围与落地
- 单号 W651；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../timelinedeepen/{density,ticks,split}/` 与 3 件 test，未删改既有件；`core/timeline/{lane,compress,label}`（W619 已入库）只读复用，未改。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 时间线面（旧已入库 116 / 新已入库 1336，本轮已落 timeline 三包，此为二次深化）。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统钟；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/线程；测试只用 `org.junit.Test` + `org.junit.Assert.*`。

## §2 三包契约
- `density/`：`DensityEvent(id,startMs,endMs)` 倒置归一、单点合法；`DensityBucket` 半开网格桶，留事件 id 清单与裁剪后重叠时长，空桶原位保留；`DensityBand.build` 先拦空表 / 坏 id / 桶宽 ≤0 / 上限 <1，网格从总起点对齐归集，桶数超 `maxBuckets` 自动加宽压入上限（`escalated` 留痕），全桶时长守恒；`DensityReport` 三态 Success/Empty/InvalidParameter。
- `ticks/`：`TickUnit` YEAR/DECADE/CENTURY 三档（1/10/100 年）；`AxisMark` 带年份、档位、角色 START/END/REGULAR；`TicksEngine.plan` 由细到粗选档，内点按档位向下对齐（负数向更小方向取整），首尾边界强制落刻度，同年去重；全档超限落百年档；`TicksPlan` 三态 Success/InvalidInterval/InvalidParameter。
- `split/`：`SplitEvent(id,startYear,endYear)` 闭区间逐年计数、倒置归一；`DynastyRange` 按年份数值区间判定归属；`SplitPart` 一片一年、片序号事件内递增，未覆盖记 `UNMATCHED`；`SplitEngine.split` 先拦空表 / 坏 id / 朝代倒置重叠，逐年出片，各片年数之和等于原事件年数（时长守恒）；`SplitPlan` 四态 Success/Empty/Invalid/Conflict。

## §3 测试清单
- `timelinedeepen/DensityTest.kt`：30 断言；空表、坏 id 留痕、非法桶宽 / 上限、同桶计数时长、跨桶拆分守恒、空桶保留不跳号、上限自动加宽、倒置归一、单点落桶零时长、时间戳回传。
- `timelinedeepen/TicksTest.kt`：27 断言；参数 / 区间非法、短段逐年、十年档向下对齐、终点未对齐强制尾刻、超限升档百年、负数对齐、首尾内点去重、时间戳回传。
- `timelinedeepen/SplitTest.kt`：27 断言；空表、坏 id、朝代倒置 / 重叠冲突留名、单年一片、跨年逐年切片、年数守恒、按数值归属朝代、未系朝代、倒置归一、时间戳回传。

## §4 边界与未验证
- 空表、空白 / 重复 id、倒置区间、单点事件、零时长、跨桶边界、空桶、桶数超限、负年份、朝代倒置 / 重叠 / 空表、未覆盖年份均有显式口径；无空白态与崩溃路径。
- 本层只做数值数轴：不做「无公元 0 年」折算，不做干支 / 年号换算，那部分归 chronicle 与 `timeline.EraAxisTicks`；朝代表、事件表由接线层传入。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。

DUP: 与 `timeline/lane`（LaneEvent/LaneAssigner/LaneResult）、`timeline/compress`（Clusterizer/ClusterResult/CompressPoint）、`timeline/label`（LabelPlacer/LabelMetrics/LabelSpec）、`timeline/EraAxisTicks`（YearTick/TickRole/AxisTicksResult/DynastySegment）、`timeline/topic`（TimelineEntry/RouteLine）并存对照，不删不改不判废；嵌套同名 `Success`/`Empty`/`InvalidParameter`（DensityReport / TicksPlan）、`Success`/`Empty`/`Invalid`/`Conflict`（SplitPlan）按 FQN 隔离，测试 import 到子包级。
RECEIPT: W651 | 新建 15 | 测试 84 断言（30/27/27）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/timelinedeepen/`。
