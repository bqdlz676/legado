# W711 动效时序模型 写码批单（motiontiming，2026-12-08）

## 一、范围
- 纯 JVM Kotlin 数值动画模型，3 子包 × 4 生产件 = 12 个 Kotlin 文件，全部新建，不改任何既有文件。
- 另含 3 个 JUnit 测试与本批单；不碰 UI 框架、排版引擎与既有界面。

## 二、生产件清单（main 包）
- curve/CubicBezier.kt：67 行，牛顿迭代 6 次解 x 回代 y，未收敛回线性。
- curve/CurvePreset.kt：39 行，STANDARD/DECELERATE/ACCELERATE/SHARP 预设映射。
- curve/EasingCurve.kt：24 行，progressAt 夹 0..1，durationMs<=0 回 1f。
- curve/CurveGuard.kt：20 行，控制点 x 夹 0..1，y 原样保留。
- spring/SpringSpec.kt：14 行，刚度/阻尼/质量纯数据载体。
- spring/SpringSolver.kt：46 行，半隐式欧拉一步，dt 夹 1..64，mass<=0 兜底 1f。
- spring/SpringSettle.kt：28 行，位置 + 速度双门槛判稳定。
- spring/SpringGuard.kt：34 行，刚度 1..2000、阻尼 1..120、质量 0.1..10。
- plan/MotionPlan.kt：18 行，段名/起点/时长/曲线。
- plan/MotionPlanner.kt：50 行，三表最短截断，startMs 累加，gap 负归 0。
- plan/MotionProgress.kt：23 行，早于起点 0f，超出终点 1f。
- plan/MotionGuard.kt：29 行，空表兜底一条 220ms 标准曲线默认计划。

## 三、测试与验收（test 包，仅 org.junit.Test + Assert.*）
- CubicBezierTest.kt：71 行，20 调用点；覆盖 t 两端夹紧、中点单调、四预设端点、零/负时长回 1、进度夹紧、x 夹 y 不夹。
- SpringSolverTest.kt：69 行，16 调用点；覆盖一步方向、dt 夹紧、mass 兜底、settle 双门槛、sanitize 三档夹紧。
- MotionPlannerTest.kt：83 行，17 调用点；覆盖三表截断、start 累加、负 gap 归零、早 0 晚 1、空表兜底。
- 断言条数均 ≥11；每条规则源码内附一行注释说明原因/适用条件。

## 四、硬约束
- 禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统时钟；时间以 nowMs/elapsedMs:Long 入参，时长毫秒 Long；禁 gradlew/gradle/javac/kotlinc 本地编译与任何 git 命令，编译只走云端 CI。

## DUP
- 无复用既有实现；数值模型独立成包，未改 Legado 排版层，未留旧格式兼容层。

## RECEIPT
- 落盘路径见本单第二节；HEAD commit：未提交（禁 git），代码槽先落盘待调度层推送。

## CI
- 未本地编译；云端 CI 绿红与单测结果待调度层拉取回报。

## OUT
- 产物：12 生产 kt + 3 测试 kt + 本批单，无未落盘项。
