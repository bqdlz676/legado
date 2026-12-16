package io.legado.app.core.text.layout.autofit

/**
 * 自适应预算生效标记（不可变）。
 *
 * 〔口径〕
 *  - [VALID]：注入参数全部落在合法域，原样生效。
 *  - [ASSUMED]：任一参数非法，整组回落缺省值；不做半套非法参数混搭，避免下限与降幅互相打架。
 *  - [CLAMPED]：降幅上限越过微调域，钳到 [AutoFitBudget.SCALE_DROP_CAP]；再降已是换版，应交断字 / 换列。
 */
enum class BudgetStatus { VALID, ASSUMED, CLAMPED }

/**
 * 单行字号微降预算（不可变）：限制最多降几档、最多回缩多少、字号下限倍率。
 *
 * @property status 生效标记；非法回落缺省标 [ASSUMED]，越幅钳制标 [CLAMPED]。
 * @property maxStepDown 生效最多降档数。
 * @property maxScaleDrop 生效降幅上限（相对正文字号的回缩比例）。
 * @property minScale 生效字号下限倍率。
 */
data class AutoFitBudget(
    val status: BudgetStatus,
    val maxStepDown: Int,
    val maxScaleDrop: Double,
    val minScale: Double,
) {

    companion object {
        /** 缺省最多一档：微降只给一次余地，反复降档属于换版。 */
        const val DEFAULT_MAX_STEP_DOWN: Int = 1

        /** 缺省降幅上限：回缩一成以内肉眼仍属同一字号观感。 */
        const val DEFAULT_MAX_SCALE_DROP: Double = 0.08

        /** 缺省字号下限倍率：低于此值不再视为微调。 */
        const val DEFAULT_MIN_SCALE: Double = 0.92

        /** 降幅硬顶：越过即不是微调而是换版，必须交给断字 / 换列层。 */
        const val SCALE_DROP_CAP: Double = 0.2

        /** 全缺省预算，状态合法。 */
        val Default: AutoFitBudget =
            AutoFitBudget(BudgetStatus.VALID, DEFAULT_MAX_STEP_DOWN, DEFAULT_MAX_SCALE_DROP, DEFAULT_MIN_SCALE)

        /**
         * 装配预算：先查非法域，再查越幅钳制。
         *
         * 档数必须为正；两项倍率必须落在 (0, 1]。任一不满足，整组回落缺省并标 [ASSUMED]；
         * 降幅在合法域内但超过 [SCALE_DROP_CAP]，只钳降幅、其余参数保留，标 [CLAMPED]。
         */
        fun build(
            maxStepDown: Int = DEFAULT_MAX_STEP_DOWN,
            maxScaleDrop: Double = DEFAULT_MAX_SCALE_DROP,
            minScale: Double = DEFAULT_MIN_SCALE,
        ): AutoFitBudget {
            val stepIllegal = maxStepDown <= 0
            val dropIllegal = maxScaleDrop <= 0.0 || maxScaleDrop > 1.0
            val minIllegal = minScale <= 0.0 || minScale > 1.0
            if (stepIllegal || dropIllegal || minIllegal) {
                return Default.copy(status = BudgetStatus.ASSUMED)
            }
            if (maxScaleDrop > SCALE_DROP_CAP) {
                return AutoFitBudget(BudgetStatus.CLAMPED, maxStepDown, SCALE_DROP_CAP, minScale)
            }
            return AutoFitBudget(BudgetStatus.VALID, maxStepDown, maxScaleDrop, minScale)
        }
    }
}
