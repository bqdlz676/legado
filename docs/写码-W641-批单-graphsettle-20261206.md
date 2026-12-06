# 写码 W641 · 批单三包：graph/settle · force / collide / stop

- 单号 W641（力导向图纯计算：斥力引力 / 碰撞分离 / 收敛判据）｜落地 2026-12-07｜仓库根 `/home/user/Doubao/chats/38454122521460994/legado`
- 缺口：`docs/清点-功能面总账-20261207复算.md`「力导向图」行（旧 64 / 新 1828，本轮无新包，补强缺口）
- 范围：仅 `core/.../graph/settle/{force,collide,stop}/` 三包；全新建，既有件零改动；不读不改 `core/render/ForceLayout.kt` 及其测试（他线未提交件）；纯 JVM，禁 android/androidx/java.io/java.time/协程/日志/随机/系统钟，时刻走 `nowMs: Long` 入参。

## §1 件头结论

- 新建 15 件：main 12（三包各 4）+ test 3；既有件零改动、零判废、对照组 0。
- 断言 96 处：ForceTest 41、CollideTest 29、StopTest 26，每包 ≥11；无 `@Ignore`、无裸 `assertNotNull` 占位。
- 三包互相 import 命中 0；无平台/androidx/ui 反向依赖；纯函数 + 不可变 data class + sealed 结论态。
- 二阶/三阶：力计算只读快照、出参只读回执；阈值/上限/步长集中入参常量；空表、NaN、负值、零距离、同点、负半径均显式兜底；推不开只留痕不补抖。

## §2 查重记录

- 目录/类名/符号层：`graph/settle/{force,collide,stop}` 新建；与既有 `relation/ForceLayoutStepper.kt` 及 `compute/` 各包逐个比对，无重名实现；`Trace` 简单名按 FQN 隔离（见 §DUP）。
- 查重仅在新建目录与 `core/src` 指定子包内执行；未全仓扫描、未跑 git 写操作、未本地编译。

## §3 三包契约

- force：`ForceNode(index,x,y,mass,radius)`；`RepulsionForce(dx,dy,magnitude)`；`object CoulombRepulsion.pair(a,b,k,minDistance)`（库仑斥力 d² 衰减、零距离兜底、负质量钳 1、NaN 回落零向量）；`AttractionForce(dx,dy,magnitude,stretched)`；`object SpringAttraction.pair(a,b,restLength,springK)`（Hooke 线性、拉伸拉/压缩推、同点黄金角兜底）；`ClampedStep(dx,dy,clamped,originalLength)`；`object DisplacementClamp.clamp(dx,dy,maxStep)`（等比缩上限保方向）；`DeterministicShift(dx,dy,magnitude)`；`object DeterministicOffset.shift/trace(index,base,nowMs)`（下标黄金角确定性偏移，零随机源）。
- collide：`CollisionBody(index,x,y,radius)`（负/NaN 半径归 0）；`PushRecord(lowerIndex,higherIndex,overlap,pushX,pushY)`；`object IndexOrderPush.plan/trace(bodies,epsilon,nowMs)`（升序依次推、高序让位、同点确定方向）；`CollisionResult(placed,pushes,stuck)`；`object CollisionResolver.resolve(bodies,epsilon,maxPasses)`（多轮消解、一轮空转即停、终态残差入 stuck）；`StuckRecord(aIndex,bIndex,residualOverlap,passCount)`；`object StuckTrace.isStuck/record`（推不开留痕，不反复补推加抖）。
- stop：`MotionSample(index,dx,dy)`（NaN 分量记零长度）；`MotionBudget(totalDisplacement,sampleCount)`；`object DisplacementBudget.total/isUnderThreshold`；`StepLedger(step,maxSteps,exhausted,remaining)`；`object StepBudget.evaluate/exhausted`；sealed `ConvergenceOutcome.{Converged(capped),StillRunning(remainingSteps)}`；`object ConvergenceJudge.judge(samples,step,maxSteps,threshold,nowMs)`（先步数闸后位移闸；超限按已收敛返回并标 capped）；`object ConvergenceJudge.trace(outcome,nowMs)`。

## §4 测试清单

- ForceTest（41）：斥力方向背离、d² 衰减、k 非正零力、同点有限、NaN 回落、负质量归一、拉伸拉向、压缩推开、弹簧零系数、钳步未超限原样、超限等比缩、钳步 NaN、偏移确定性、下标错开、负步长回落、偏移留痕时刻。
- CollideTest（29）：半径和推开、不重叠不推、同点不爆、多体升序成对、残差卡住三分支、卡住轮次兜底、空表空回执、负阈值回落、负半径零半径、两次确定性、NaN 坐标不参与、推开留痕回执。
- StopTest（26）：位移勾股累计、空表记零、阈值两分支、负阈值回落、步数未用尽剩余、用尽归零、上限非正回落、达标收敛 capped 假、超限 capped 真、未收敛剩余步数、NaN 样本零长度、判定留痕回执。

## §DUP 同名符号 FQN 隔离

- `Trace` 三包各一，互不 import：`…settle.force.Trace`（DeterministicOffset.kt）、`…settle.collide.Trace`（IndexOrderPush.kt）、`…settle.stop.Trace`（ConvergenceJudge.kt）；其余符号包内唯一。

---

RECEIPT: W641 | 新建 15 | 测试 96 断言 | 判废 0 | 对照组 0
CI: 未跑（禁本地编译/gradlew/gradle/javac/kotlinc，单测未 JVM 实跑，待云端 green-next）
OUT: 无 APK（本单纯计算件，不出包）
