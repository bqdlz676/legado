package io.legado.app.core.text.layout.rhythm

/**
 * 呼吸松紧档：[SPARSE] 疏（卷首 / 章首 / 章末留呼吸）、[NORMAL] 常（正文基准）、[DENSE] 密（注图拥挤章收紧）。
 *
 * 〔档位顺序〕枚举序即收紧方向：疏 → 常 → 密，留白与行距逐档收窄；[looser] / [tighter] 端点不自越。
 */
enum class Breathing {

    /** 疏档：行距、段前距、版心外留白整体放大，给卷首与章末留气势。 */
    SPARSE,

    /** 常档：基准倍数，正文默认节奏。 */
    NORMAL,

    /** 密档：行距与留白收窄，容纳注图密集段。 */
    DENSE;

    /** 松一档；已在疏档返回自身，不越上界。 */
    fun looser(): Breathing {
        val prevOrdinal = ordinal - 1
        return if (prevOrdinal >= 0) values()[prevOrdinal] else this
    }

    /** 紧一档；已在密档返回自身，不越下界。 */
    fun tighter(): Breathing {
        val nextOrdinal = ordinal + 1
        return if (nextOrdinal <= DENSE.ordinal) values()[nextOrdinal] else this
    }
}

/**
 * 一档节奏对应的倍数集：行距 / 段前距 / 四周留白相对基准的倍数。
 *
 * 〔口径〕倍数而非百分比，基准常档全为 1.00；疏档放大呼吸，密档收窄。倍数只乘基准度量，
 * 本件不碰 px、不读字号；默认集三项系数均为正，不出现 0 或负值。
 */
data class RhythmProfile(
    val breathing: Breathing,
    val lineGapScale: Double,
    val spaceBeforeScale: Double,
    val marginScale: Double,
) {

    companion object {

        /** 疏档默认倍数：行距 1.20、段前距 1.30、留白 1.20。 */
        val SPARSE_PROFILE = RhythmProfile(Breathing.SPARSE, 1.20, 1.30, 1.20)

        /** 常档默认倍数：三项均为基准 1.00。 */
        val NORMAL_PROFILE = RhythmProfile(Breathing.NORMAL, 1.00, 1.00, 1.00)

        /** 密档默认倍数：行距 0.85、段前距 0.80、留白 0.90。 */
        val DENSE_PROFILE = RhythmProfile(Breathing.DENSE, 0.85, 0.80, 0.90)

        /** 取某档默认倍数集；同档两次取集一致。 */
        fun defaultsFor(tier: Breathing): RhythmProfile = when (tier) {
            Breathing.SPARSE -> SPARSE_PROFILE
            Breathing.NORMAL -> NORMAL_PROFILE
            Breathing.DENSE -> DENSE_PROFILE
        }
    }
}
