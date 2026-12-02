package io.legado.app.core.perf

/**
 * 帧预算分配纯函数内核（零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：每帧可用的毫秒预算如何在「粒子 / 笔画 / 排版 / 预取」等任务间切分、
 * 哪些低优先任务本轮该跳过、连续掉帧后给哪一档降级建议，都是由「目标帧时长、上一帧
 * 实际耗时、各任务权重与优先档、连续掉帧计数」推出的规则判定；本件只算分配，不测量
 * 耗时、不调度线程、不读写系统时钟。接线层把帧现状快照归一成本件的 [FrameRequest]
 * 后注入，本件不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.*`。
 *
 * 〔判定口径〕
 * - 可用预算 = 目标帧时长 − 上一帧超支部分 × [DEBT_RECOVERY_RATIO]（欠账回收），
 *   并钳在闭区间 [BUDGET_FLOOR_MS, 目标帧时长] 内；钳位下限保证再紧的帧也给主任务
 *   留一点可执行量，上限保证不把下帧的债预支掉。
 * - 先保主任务：笔画 / 粒子 / 排版按权重比例切预算，单任务上限 = 可用预算 ×
 *   [SINGLE_TASK_CAP_RATIO]，防止一个高权重任务吃掉整帧；主任务压完后残量才轮到
 *   预取 / 背景粒子。残量不足 [LOW_PRIORITY_RESIDUAL_FLOOR_MS] 时低优先任务整只
 *   跳过并记入跳过清单，不留半笔碎片预算。
 * - 分不完的余量回流最高权重任务（同权按任务 id 升序兜底，保证确定性）。
 * - 连续掉帧达到 [DROP_STREAK_THRESHOLD] 帧即返回降级建议态，建议档只用文案码，与
 *   motion 档位枚举解耦；本件不读 motion、不直接改档位。
 * - 一切非法输入走 sealed 结论分支，禁 `null`、禁默认值兜底、禁静默降级、禁空白态。
 */
object FrameBudgetAllocator {

    /**
     * 兜底目标帧时长（毫秒）：调用方未显式传入目标时长时的参照值。
     *
     * 依据：`docs/落文-规格切片/切片-04-组件系统.md:26`「翻页 ≤ 16ms/frame（不掉帧）」；
     * `docs/落文-规格切片/切片-27-国学宇宙观层.md:245`「整帧守 FRAME_BUDGET_MS=16ms」。
     * 决策口径以请求内传入的目标帧时长为准，此常量只作参照默认值。
     */
    const val DEFAULT_TARGET_FRAME_MS: Double = 16.0

    /**
     * 欠账回收系数（闭区间 [0,1]）：上一帧超支部分按此比例从本帧预算扣回。
     *
     * 为什么是 0.5：超支是上一帧既成事实，全量扣回会让紧接的帧直接跌穿下限、连锁掉
     * 帧；半额回收既让欠账逐步偿还，又给本帧留缓冲。系数集中此处定义，分支内不散落。
     */
    const val DEBT_RECOVERY_RATIO: Double = 0.5

    /**
     * 单任务预算上限系数（闭区间 (0,1]）：任一任务分到的预算不超过可用预算 × 此系数。
     *
     * 为什么是 0.5：留至少一半给同屏其它任务，避免粒子或排版单边垄断整帧；系数集中
     * 此处定义。
     */
    const val SINGLE_TASK_CAP_RATIO: Double = 0.5

    /**
     * 掉帧降级阈值（连续帧数）：连续掉帧达到此值即给降级建议。
     *
     * 依据：`docs/落文-规格切片/切片-26-星空天象层.md:142`「连续 3 帧 >16ms
     * （FRAME_BUDGET_MS）即降层」。阈值集中此处定义。
     */
    const val DROP_STREAK_THRESHOLD: Int = 3

    /**
     * 预算钳位下限（毫秒）：再紧的帧可用预算也不低于此值，保证主任务有可执行余量。
     */
    const val BUDGET_FLOOR_MS: Double = 4.0

    /**
     * 低优先任务残量门槛（毫秒）：主任务切完后残量低于此值时，预取 / 背景粒子本轮
     * 整只跳过。
     *
     * 为什么是 1.0：预取与氛围尘粒属于锦上添花，残量不足 1ms 时硬塞一笔碎片预算不如
     * 整只跳过，避免零碎 draw 污染主帧；门槛集中此处定义，B 段可按真机样本复核。
     */
    const val LOW_PRIORITY_RESIDUAL_FLOOR_MS: Double = 1.0

    /**
     * 单帧任务数硬上限：超出即整帧拒绝分配，防止一次灌几十个任务把比例切分磨成噪声。
     */
    const val MAX_TASKS: Int = 64

    /**
     * 任务类别：标注是否低优先。低优先任务（预取 / 背景粒子）在预算见底时先被跳过。
     *
     * @param lowPriority true 表示低优先，排在主任务之后参与分配、最先被饿死
     * @param label 展示文案，可直接回源呈现，不在分支里拼字符串
     */
    enum class TaskKind(val lowPriority: Boolean, val label: String) {
        /** 笔画：主任务，触屏书写 / 墨线硬化路径。 */
        STROKE(false, "笔画"),

        /** 粒子：主任务，前景水墨墨爆粒子场。 */
        PARTICLE(false, "粒子"),

        /** 排版：主任务，分页 / 重排 / 文本测量。 */
        TYPESET(false, "排版"),

        /** 预取：低优先，前后章排版数据预加载。 */
        PREFETCH(true, "预取"),

        /** 背景粒子：低优先，阅读页极淡氛围尘粒。 */
        BACKGROUND_PARTICLE(true, "背景粒子"),
    }

    /**
     * 一条待分配任务快照；字段只读，本件绝不就地修改入参集合。
     *
     * @param id 任务唯一标识，同权时按此升序兜底排序，保证同输入两次顺序一致
     * @param kind 任务类别，决定优先档与跳过顺序
     * @param weight 分配权重；必须 ≥ 0，全任务权重为 0 落 [FrameBudgetVerdict.InvalidWeights]
     */
    data class FrameTask(
        val id: String,
        val kind: TaskKind,
        val weight: Double,
    )

    /**
     * 一次帧预算评估的输入快照；集合入参在件内复制后操作，调用方原集合不被改写。
     *
     * @param targetFrameDurationMs 目标帧时长（毫秒）；≤ 0 或非有限值落
     *   [FrameBudgetVerdict.InvalidFrameDuration]
     * @param previousFrameElapsedMs 上一帧实际耗时（毫秒）；为负、NaN 或 ±Infinity 落
     *   [FrameBudgetVerdict.InvalidElapsed]
     * @param consecutiveDroppedFrames 连续掉帧计数；达到 [DROP_STREAK_THRESHOLD] 给降级建议
     * @param tasks 本帧待办任务清单；空落 [FrameBudgetVerdict.NoTasks]，多于 [MAX_TASKS]
     *   落 [FrameBudgetVerdict.TooManyTasks]
     */
    data class FrameRequest(
        val targetFrameDurationMs: Double,
        val previousFrameElapsedMs: Double,
        val consecutiveDroppedFrames: Int,
        val tasks: List<FrameTask>,
    )

    /**
     * 一条已分配结果：任务标识 + 类别 + 原权重 + 分到的毫秒预算。
     *
     * @param taskId 对应 [FrameTask.id]
     * @param kind 对应 [FrameTask.kind]
     * @param weight 对应 [FrameTask.weight]
     * @param budgetMs 本帧分到的毫秒预算；≥ 0，合计不超过可用预算
     */
    data class TaskAllocation(
        val taskId: String,
        val kind: TaskKind,
        val weight: Double,
        val budgetMs: Double,
    )

    /**
     * 帧预算决策封闭结论：正常分配 / 降级建议 / 帧时长非法 / 耗时非法 / 无任务 /
     * 权重非法 / 超量拒绝。七态互斥，禁 `null`、禁静默降级到默认动作。
     */
    sealed interface FrameBudgetVerdict {

        /**
         * 正常结论：预算已按权重切分完毕，给出各任务预算与跳过清单。
         *
         * @param availableBudgetMs 本轮可用预算（已做欠账回收与上下限钳位）
         * @param debtRecoveredMs 本轮从上帧欠账中回收的毫秒数；未超支时为 0
         * @param allocations 已分配任务清单，按主任务在前、低优先在后，同档按权重降序
         * @param skipped 本轮被饿死跳过的低优先任务；预算充足时为空清单
         * @param note 留痕说明，可直接回源展示
         */
        data class Allocated(
            val availableBudgetMs: Double,
            val debtRecoveredMs: Double,
            val allocations: List<TaskAllocation>,
            val skipped: List<FrameTask>,
            val note: String,
        ) : FrameBudgetVerdict

        /**
         * 降级建议结论：连续掉帧达阈值，预算照常切分，并给出建议降档文案码。
         *
         * 文案码与 motion 档位枚举解耦：本件只报建议码，真正换档由 motion 层接线执行。
         *
         * @param availableBudgetMs 本轮可用预算（已做欠账回收与上下限钳位）
         * @param debtRecoveredMs 本轮回收的欠账毫秒数；未超支时为 0
         * @param allocations 已分配任务清单
         * @param skipped 本轮被跳过的低优先任务
         * @param droppedStreak 触发本结论的连续掉帧计数
         * @param suggestedTierCode 建议降档文案码（`PERF_DROP_TIER_1/2/3`），只作标签
         * @param reason 降级原因短句，可直接回源展示
         */
        data class DegradationSuggestion(
            val availableBudgetMs: Double,
            val debtRecoveredMs: Double,
            val allocations: List<TaskAllocation>,
            val skipped: List<FrameTask>,
            val droppedStreak: Int,
            val suggestedTierCode: String,
            val reason: String,
        ) : FrameBudgetVerdict

        /** 帧时长非法：目标帧时长 ≤ 0 或非有限值；本态不做任何分配判断。 */
        data class InvalidFrameDuration(
            val targetFrameDurationMs: Double,
            val reason: String,
        ) : FrameBudgetVerdict

        /** 耗时非法：上一帧耗时为负、NaN 或 ±Infinity；本态不做任何分配判断。 */
        data class InvalidElapsed(
            val previousFrameElapsedMs: Double,
            val reason: String,
        ) : FrameBudgetVerdict

        /** 无任务：待办清单为空；无可分配对象，本态不产生预算切分。 */
        data class NoTasks(val reason: String) : FrameBudgetVerdict

        /** 权重非法：存在负权重 / 非有限权重，或全部任务权重为 0；比例切分无意义。 */
        data class InvalidWeights(val reason: String) : FrameBudgetVerdict

        /** 超量拒绝：任务数超过 [MAX_TASKS]；整帧拒分，避免比例被摊成噪声。 */
        data class TooManyTasks(val taskCount: Int, val reason: String) : FrameBudgetVerdict
    }

    /**
     * 评估一次帧预算分配：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     *
     * 校验顺序：帧时长 → 上帧耗时 → 任务空 → 任务超量 → 权重；前一条命中即返回对应
     * sealed 分支，不再往下推演。校验通过后先做欠账回收与钳位，再按权重比例切分，
     * 最后按连续掉帧计数判断是否给降级建议。
     */
    fun allocate(request: FrameRequest): FrameBudgetVerdict {
        // 入参复制：清单另建容器，后续排序 / 筛选不碰调用方原集合。
        val tasks = request.tasks.map { it.copy() }

        // ① 帧时长非法：不是正有限值，预算上下限都无从比较。
        val target = request.targetFrameDurationMs
        if (!target.isFinite() || target <= 0.0) {
            return FrameBudgetVerdict.InvalidFrameDuration(
                targetFrameDurationMs = target,
                reason = "目标帧时长必须为正有限毫秒数",
            )
        }

        // ② 耗时非法：负耗时、NaN 或 ±Infinity 都不能参与欠账回收。
        val elapsed = request.previousFrameElapsedMs
        if (!elapsed.isFinite() || elapsed < 0.0) {
            return FrameBudgetVerdict.InvalidElapsed(
                previousFrameElapsedMs = elapsed,
                reason = "上一帧耗时必须为非负有限毫秒数",
            )
        }

        // ③ 无任务：待办清单为空，没有可分配对象。
        if (tasks.isEmpty()) {
            return FrameBudgetVerdict.NoTasks(
                reason = "本帧待办任务清单为空",
            )
        }

        // ④ 超量拒绝：任务数硬上限之上整帧拒分。
        if (tasks.size > MAX_TASKS) {
            return FrameBudgetVerdict.TooManyTasks(
                taskCount = tasks.size,
                reason = "任务数超过单帧硬上限 $MAX_TASKS，整帧拒分",
            )
        }

        // ⑤ 权重非法：负 / 非有限权重使比例无定义；全零权重使比例分母为 0。
        val badWeight = tasks.firstOrNull { !it.weight.isFinite() || it.weight < 0.0 }
        if (badWeight != null) {
            return FrameBudgetVerdict.InvalidWeights(
                reason = "任务 ${badWeight.id} 权重为负或非有限值",
            )
        }
        val totalWeight = tasks.sumOf { it.weight }
        if (totalWeight == 0.0) {
            return FrameBudgetVerdict.InvalidWeights(
                reason = "全部任务权重为 0，比例切分无分母",
            )
        }

        // 欠账回收：只回收上一帧超支部分的半额；未超支时回收为 0。
        val overrun = if (elapsed > target) elapsed - target else 0.0
        val debtRecovered = overrun * DEBT_RECOVERY_RATIO
        val rawBudget = target - debtRecovered
        // 钳位：下限保主任务余量，上限不预支下一帧预算。
        val availableBudget = rawBudget.coerceIn(BUDGET_FLOOR_MS, target)

        // 排序确定性：主任务在前、低优先在后；同档按权重降序，同权按 id 升序兜底。
        val ordered = tasks.sortedWith(
            compareBy(
                { it.kind.lowPriority },
                { -it.weight },
                { it.id },
            ),
        )

        val cap = availableBudget * SINGLE_TASK_CAP_RATIO
        val split = splitBudget(ordered, availableBudget, cap)

        val streak = if (request.consecutiveDroppedFrames < 0) 0 else request.consecutiveDroppedFrames
        if (streak >= DROP_STREAK_THRESHOLD) {
            return FrameBudgetVerdict.DegradationSuggestion(
                availableBudgetMs = availableBudget,
                debtRecoveredMs = debtRecovered,
                allocations = split.allocations,
                skipped = split.skipped,
                droppedStreak = streak,
                suggestedTierCode = tierCodeFor(streak),
                reason = "连续 $streak 帧掉帧达阈值 $DROP_STREAK_THRESHOLD，建议按文案码降档",
            )
        }

        return FrameBudgetVerdict.Allocated(
            availableBudgetMs = availableBudget,
            debtRecoveredMs = debtRecovered,
            allocations = split.allocations,
            skipped = split.skipped,
            note = if (split.skipped.isEmpty()) "预算充足，全部任务已分配" else "低优先任务预算见底，本轮跳过",
        )
    }

    /** 切分结果内部载体：已分配清单 + 跳过清单，纯局部数据，不对外暴露。 */
    private data class SplitResult(
        val allocations: List<TaskAllocation>,
        val skipped: List<FrameTask>,
    )

    /**
     * 两段式切分：先在主任务间按权重比例切（压单任务上限），残量达到门槛后才分给低
     * 优先任务；主任务承压时低优先全部跳过。切完的尾差回流最高权重任务。
     */
    private fun splitBudget(
        ordered: List<FrameTask>,
        budget: Double,
        cap: Double,
    ): SplitResult {
        val high = ordered.filter { !it.kind.lowPriority }
        val low = ordered.filter { it.kind.lowPriority }

        val allocations = mutableListOf<TaskAllocation>()
        val skipped = mutableListOf<FrameTask>()
        var residual = budget

        // 第一段：主任务。按权重比例切当前预算，单任务压到上限；承压时按顺序逐个切。
        if (high.isNotEmpty()) {
            val highWeight = high.sumOf { it.weight }
            val highDesired = high.associateWith { budget * it.weight / highWeight }
            val highCapped = highDesired.mapValues { (task, share) -> minOf(share, cap) }
            val highSum = highCapped.values.sum()

            if (highSum <= budget) {
                high.forEach { task ->
                    allocations += TaskAllocation(
                        taskId = task.id,
                        kind = task.kind,
                        weight = task.weight,
                        budgetMs = highCapped.getValue(task),
                    )
                }
                residual = budget - highSum
            } else {
                // 承压：主任务之间也分不满，按剩余权重逐个切，见底的主任务记入跳过。
                var remaining = budget
                var remainingWeight = highWeight
                for (task in high) {
                    if (remaining <= 0.0 || remainingWeight <= 0.0) {
                        skipped += task
                        continue
                    }
                    val share = remaining * task.weight / remainingWeight
                    val give = minOf(share, cap)
                    if (give <= 0.0) {
                        skipped += task
                        remainingWeight -= task.weight
                        continue
                    }
                    allocations += TaskAllocation(
                        taskId = task.id,
                        kind = task.kind,
                        weight = task.weight,
                        budgetMs = give,
                    )
                    remaining -= give
                    remainingWeight -= task.weight
                }
                residual = 0.0
            }
        }

        // 第二段：低优先。残量低于门槛整只跳过；达到门槛才在低优先间按权重分残量。
        if (low.isNotEmpty()) {
            if (residual < LOW_PRIORITY_RESIDUAL_FLOOR_MS) {
                skipped += low
            } else {
                val lowWeight = low.sumOf { it.weight }
                val lowDesired = low.associateWith { residual * it.weight / lowWeight }
                var lowSum = 0.0
                low.forEach { task ->
                    val share = minOf(lowDesired.getValue(task), cap)
                    allocations += TaskAllocation(
                        taskId = task.id,
                        kind = task.kind,
                        weight = task.weight,
                        budgetMs = share,
                    )
                    lowSum += share
                }
                residual -= lowSum
            }
        }

        // 尾差回流：给最高权重任务（有序表首项；主任务为空时首项即最高权重低优先）。
        if (residual > 0.0 && allocations.isNotEmpty()) {
            val head = allocations.first()
            allocations[0] = head.copy(budgetMs = head.budgetMs + residual)
        }
        return SplitResult(allocations = allocations.toList(), skipped = skipped.toList())
    }

    /**
     * 按掉帧连续长度给建议降档文案码：越长档位越深；只作标签，与 motion 档位枚举解耦。
     */
    private fun tierCodeFor(streak: Int): String = when {
        streak >= 6 -> "PERF_DROP_TIER_3"
        streak >= 4 -> "PERF_DROP_TIER_2"
        else -> "PERF_DROP_TIER_1"
    }
}
