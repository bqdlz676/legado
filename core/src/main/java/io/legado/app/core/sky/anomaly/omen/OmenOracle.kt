package io.legado.app.core.sky.anomaly.omen

/**
 * 谶语短句合成件（批号 W617 · 纯 JVM；恒非空、确定性可复现）。
 *
 * 本件只做定级文案组装：等级基调句 + 分野所犯 + 首条规则留痕；不重新打分，
 * 打分与留痕一律收口在 [OmenRules]。短句顺序固定，同输入逐字一致。
 */
object OmenOracle {

    /** 合成后的读法：归约结果 + 一句谶语式短句，均只读。 */
    data class OracleReading(
        val outcome: OmenOutcome,
        val phrase: String,
    )

    /**
     * 便捷入口：观测记录 → 归约结果 + 短句。
     */
    fun oracle(witness: OmenWitness): OracleReading {
        val outcome = OmenRules.evaluate(witness)
        return OracleReading(outcome, phrase(outcome, witness))
    }

    /**
     * 合成谶语式短句。
     *
     * @param outcome [OmenRules.evaluate] 产出的归约结果。
     * @param witness 原始观测记录（取所犯宿名分野）。
     * @return 恒非空短句；全缺记录返回「暂无星象记录」。
     */
    fun phrase(outcome: OmenOutcome, witness: OmenWitness): String {
        val base = when (outcome.level) {
            OmenLevel.NO_RECORD -> "暂无星象记录"
            OmenLevel.CALM -> "星汉明净，无咎无誉"
            OmenLevel.OMEN_MINOR -> "星芒微动，宜自省察"
            OmenLevel.OMEN_GRAVE -> "天象有警，慎之又慎"
            OmenLevel.OMEN_CRITICAL -> "星变非常，当戒于朝"
        }

        val parts = mutableListOf(base)
        // 分野所犯：宿名非空才缀上，空白不留下「在」字残句。
        val focus = witness.mansionFocus.trim()
        if (focus.isNotEmpty()) parts.add("所犯在$focus")
        // 首条留痕作旁证：只取规则序第一条，避免长串括号淹没基调句。
        if (outcome.trace.isNotEmpty()) parts.add("〔${outcome.trace.first()}〕")
        return parts.joinToString("，")
    }
}
