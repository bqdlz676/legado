package io.legado.app.ui.book.read.ink

/**
 * 首屏预算与降级阶梯（长计划 N-049 / N-024 的同一套开关）。
 *
 * 为什么不用「低端机」一票判定：低端机也可能只差一点，把粒子一次全砍掉并不省时间；
 * 真正的信号是**这一帧用了多久**。本件按帧耗时分档，逐级剥装饰，剥到只剩纸与字为止。
 *
 * 阶梯顺序（先剥最贵且最不影响读的）：
 *  Full → NoParticles（墨爆粒子，最贵）→ NoGrain（颗粒叠层，次贵）→ NoCandle（烛光 + 暗角）
 *  → PlainText（只剩纸底与字）。
 *
 * 两条硬约束（各自的反例）：
 *  1. **阶梯只升不降**：降级后再回升会让纸面明暗反复跳，比一直简单更难受；
 *  2. **任何档都不许改翻页时长**：掉帧时缩短动画等于把掀角变成硬切，手感先崩。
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

    /**
     * 按本次耗时决定是否降一档。
     *
     * @param stage 当前档
     * @param elapsedMs 本次「首屏出页 + 首帧绘制」耗时
     * @param budgetMs 预算；非正数按 [FIRST_SCREEN_BUDGET_MS] 兜底（预算写错不能变成「永不降级」）
     */
    fun decide(stage: Stage, elapsedMs: Double, budgetMs: Double = FIRST_SCREEN_BUDGET_MS): Stage {
        val budget = if (budgetMs.isFinite() && budgetMs > 0.0) budgetMs else FIRST_SCREEN_BUDGET_MS
        val cost = if (elapsedMs.isFinite()) elapsedMs else budget
        return if (cost > budget) nextStage(stage) else stage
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
