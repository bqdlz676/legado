# core / compute/integrate2 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `IntegrateStats` data class，`core/compute/integrate2/IntegrateStats.kt:11`，文件 50 行 —— 积分画像只读快照。 @param integralCount 上报的积分调用次数 @param refinedLayers 累计自适应细化层
- `IntegrateStatsRecorder` class，`core/compute/integrate2/IntegrateStats.kt:29`，文件 50 行 —— 积分计数累加器：逐次积分上报细化层数、未达次数与段数，快照冻结一帧。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
- `IntegrateResult` data class，`core/compute/integrate2/SimpsonAdaptive.kt:13`，文件 104 行 —— 自适应辛普森积分结果快照。 @param value 积分近似值 @param layers 实际发生自适应对半细化的最大层数；未细化为 0
- `SimpsonAdaptive` object，`core/compute/integrate2/SimpsonAdaptive.kt:29`，文件 104 行 —— 自适应辛普森积分器：先取整段辛普森值，再与左右两半之和比较，误差超容限则对半递归。 口径与兜底： - 端点不要求有序，内部交换为 [lo, 
- `TrapResult` data class，`core/compute/integrate2/Trap.kt:9`，文件 59 行 —— 梯形法分段结果：每段子梯形面积与合成总值。 @param parts 各子区间梯形面积，下标与分段顺序一致 @param total 合成总
- `Trap` object，`core/compute/integrate2/Trap.kt:22`，文件 59 行 —— 累进梯形积分器：把区间等分成 segments 段，逐段累加梯形面积。 口径与兜底： - segments ≤ 0 视为单段兜底，返回整段梯
