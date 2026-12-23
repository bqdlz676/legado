# W668 批单 · 战役阵型（formation 列位 / order 序列 / stance 姿态相克）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 70 行「战役推演」面（116/1657）、第 64 行「地名地理」面（212/1503），均属补强缺口。
- 批号 W668；主题：方阵/雁行/锋矢列位生成与间距均分、人数不足降级；行动序列指令受理、先令为准、非法拒绝留痕；攻守姿态相克表、克制上限、平手回中性；全新建，未改 / 未删既有文件。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- formation（core/src/main/java/io/legado/app/core/battleformation/formation/）：FormationKind.kt、RankSlot.kt、FormationLayout.kt、FormationPlanner.kt
- order（core/src/main/java/io/legado/app/core/battleformation/order/）：OrderAction.kt、OrderCommand.kt、OrderTrace.kt、OrderQueue.kt
- stance（core/src/main/java/io/legado/app/core/battleformation/stance/）：Stance.kt、StanceRelation.kt、StanceTable.kt、StanceJudge.kt
- 测试（core/src/test/java/io/legado/app/core/battleformation/）：FormationPlannerTest.kt、OrderQueueTest.kt、StanceJudgeTest.kt

## 三、口径与硬约束
- formation：兵力 ≤0 出空阵；间距非有限 / ≤0 回默认并钳到 [0.5, 10.0]；少于形制 minSoldiers 降级单列纵队不砍兵；同行横距、邻行纵距恒等于 spacing，错牙只叠加半间距偏移。
- order：序号 ≤0 / 目标空白 / 时间戳为负 → ILLEGAL 拒绝留痕；同目标在先令与后令互斥 → CONFLICT 驳回，先令保留；接受与拒绝逐条入 traces，计数只增不减。
- stance：相克环 守克攻 → 攻克中性 → 中性克守；加成取 ±0.25 并双向钳上限；|advantage|<1e-9 判平手，resolved 回 NEUTRAL。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；时间一律 nowMs:Long 入参；测试只用 org.junit.Test + Assert.*；规则注释写明为什么 / 适用条件。

## 四、自测结论
- 逐件 find/grep 确认 15 件全部落盘；main 仅 import kotlin.math 标准库；测试仅 import 本包符号 + org.junit。
- 断言实调点（扣 import 行）：FormationPlannerTest 33、OrderQueueTest 29、StanceJudgeTest 28，合计 90；@Test 16 / 15 / 14。
- 纯度扫描：两侧无 android、androidx、java.io、java.time、coroutines、Logger、Random、系统钟、Date、Thread 命中；无跨包引用 battle/sim、campaign 既有件；未跑 gradlew/gradle/javac/kotlinc，未做 git 写操作。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: core.battleformation.formation.FormationKind ≡ core.campaign.FormationArrayContract（形制枚举 ↔ 阵型展布契约）。
- DUP-2: RankSlot ≡ core.campaign.formation2.Form（格位编排单元）；FormationLayout ≡ core.campaign.formation2.FormOutcome（编排快照）。
- DUP-3: core.battleformation.order.OrderAction ≡ core.campaign.InstructionExecutionContract.InstructionAction；OrderCommand ≡ Instruction（动作枚举 / 指令条目）。
- DUP-5: core.battleformation.order.OrderTrace ≡ core.campaign.InstructionExecutionContract.ExecutionResult（受理结论留痕）。
- DUP-6: core.battleformation.order.OrderQueue ≡ core.battle.sim.turn.TurnScheduler（行动序列调度器）。
- DUP-7: core.battleformation.stance.StanceRelation ≡ core.campaign.DuelAdjudication.DuelResult（对决研判结论）。
- DUP-8: core.battleformation.stance.StanceJudge ≡ core.campaign.DefendHoldContract.Contract（攻守裁决纯函数）。

## RECEIPT
W668 | 新建 15 | 测试 90 断言 | 判废 0 | 对照组 0

## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节；断言分布：formation 33 / order 29 / stance 28；批单：docs/写码-W668-批单-battleformation-20261206.md。
