package io.legado.app.ui.book.read.ink

/**
 * 首屏预算与降级阶梯（长计划 N-049 / N-024 的同一套开关）——**全阅读页唯一降级决策源**。
 *
 * 为什么不用「低端机」一票判定：低端机也可能只差一点，把粒子一次全砍掉并不省时间；
 * 真正的信号是**这一帧用了多久**。本件按帧耗时分档，逐级剥装饰，剥到只剩纸与字为止。
 *
 * 阶梯顺序（先剥最贵且最不影响读的）：
 *  Full → NoParticles（墨爆粒子 + 章节氛围点云，最贵）→ NoGrain（颗粒叠层，次贵）
 *  → NoCandle（烛光 + 暗角）→ PlainText（只剩纸底与字）。
 *
 * 两条硬约束（各自的反例）：
 *  1. **阶梯只升不降**：降级后再回升会让纸面明暗反复跳，比一直简单更难受；
 *  2. **任何档都不许改翻页时长**：掉帧时缩短动画等于把掀角变成硬切，手感先崩。
 *
 * 收敛记录（budget2）：原先本阶梯与 InkSpec 的「连续超预算 streak → degraded 布尔标志」
 * 是同一语义的两套并行判定，阈值 / 状态机 / 输出都重叠，必然漂移。现已收口到本件：
 * streak 防抖保留为推进阶梯的触发条件，degraded 布尔路径删除，全仓不再有第二套降级判定。
 */
object OpenBudget {

    /** 首屏出页预算：超过它就该剥一层装饰，而不是让用户继续看白屏。 */
    const val FIRST_SCREEN_BUDGET_MS = 300.0

    enum class Stage {
        Full,
        NoParticles,
        NoGrain,
        NoCandle,
        PlainText,
    }

    /** 下一档；已到 [Stage.PlainText] 就停在原地（不再剥，纸和字必须留）。 */
    fun nextStage(stage: Stage): Stage = when (stage) {
        Stage.Full -> Stage.NoParticles
        Stage.NoParticles -> Stage.NoGrain
        Stage.NoGrain -> Stage.NoCandle
        Stage.NoCandle, Stage.PlainText -> Stage.PlainText
    }

    /** 单次决策结果：新档位 + 更新后的连续超预算计数；streak 状态由调用方持有，本件只做纯函数更新。 */
    data class Decision(val stage: Stage, val streak: Int)

    /**
     * 记录一帧耗时，返回新的连续超预算计数；回到预算内归零。
     * 为什么并入本件：streak 只是阶梯的防抖输入，不再独立产出降级标志；纯函数便于离线单测。
     * 边界：负 streak 先夹到 0，杜绝计数回绕成负；预算非正 / 非有限按 [FIRST_SCREEN_BUDGET_MS] 兜底；
     * 耗时非有限视作贴预算（不主动累加），脏数据不能把计数顶上去。
     */
    fun recordStreak(streak: Int, elapsedMs: Double, budgetMs: Double): Int {
        val budget = if (budgetMs.isFinite() && budgetMs > 0.0) budgetMs else FIRST_SCREEN_BUDGET_MS
        val cost = if (elapsedMs.isFinite()) elapsedMs else budget
        return if (cost > budget) streak.coerceAtLeast(0) + 1 else 0
    }

    /** 连续超预算帧数达到阈值才允许推进一档；阈值夹到至少 1，杜绝 0 / 负阈值恒降级。 */
    fun atThreshold(streak: Int, threshold: Int): Boolean =
        streak.coerceAtLeast(0) >= threshold.coerceAtLeast(1)

    /**
     * 按本次耗时决定是否降一档（唯一判定入口）。
     *
     * 为什么要 streak 防抖：单帧尖刺（GC 停顿 / 着色器首编 / 瓦片重建）不该立刻剥装饰——
     * 阶梯只升不降，误降回不来；连续 [threshold] 帧都超预算才说明是真卡顿，推进一档。
     * 边界：未达阈值档位原样保留；到 [Stage.PlainText] 后原地停住；预算 / 耗时脏值口径同 [recordStreak]。
     *
     * @param stage 当前档
     * @param streak 进入本帧前的连续超预算计数
     * @param elapsedMs 本次「首屏出页 + 首帧绘制」耗时
     * @param budgetMs 本帧预算（首屏暖机帧用宽容预算，稳态帧用帧预算）
     * @param threshold 连续超预算帧数阈值，取 [InkTokens.OVER_BUDGET_STREAK]
     */
    fun decide(
        stage: Stage,
        streak: Int,
        elapsedMs: Double,
        budgetMs: Double,
        threshold: Int,
    ): Decision {
        val nextStreak = recordStreak(streak, elapsedMs, budgetMs)
        val nextStage = if (atThreshold(nextStreak, threshold)) nextStage(stage) else stage
        return Decision(nextStage, nextStreak)
    }

    fun showParticles(stage: Stage): Boolean = stage == Stage.Full

    fun showGrain(stage: Stage): Boolean = stage == Stage.Full || stage == Stage.NoParticles

    fun showCandlelight(stage: Stage): Boolean =
        stage == Stage.Full || stage == Stage.NoParticles || stage == Stage.NoGrain

    /** 档位 → 面板上那句人话（设置里给用户看，避免「降级」被理解成「坏了」）。 */
    fun describe(stage: Stage): String = when (stage) {
        Stage.Full -> "完整纸感"
        Stage.NoParticles -> "已省墨爆粒子"
        Stage.NoGrain -> "已省颗粒与粒子"
        Stage.NoCandle -> "已省烛光与暗角"
        Stage.PlainText -> "仅纸底与正文"
    }

    /**
     * 停顿判据延伸：档位越低，允许的静置暂停越短也无所谓——但**翻页时长永不随之变化**。
     * 本常量被测试钉住，任何人想「降级时把 400ms 调成 200ms」都会先红在这里。
     */
    const val TURN_DURATION_MS_FROZEN = 400
}
