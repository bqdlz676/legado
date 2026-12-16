package io.legado.app.core.text.layout.budget

/**
 * 排版降级档位。
 *
 * 〔档位顺序〕枚举序即降级方向：[FULL] 功能最全，逐档削减附加层，
 * 到 [PAGE_ONLY] 只剩正文直出。顺序固定为预取 → 动效 → 质检与专名线 → 注区与图版，
 * 削减先后按附加成本高低排，接线层不得自行调换。
 *
 * 端点不自越：[lower] 已在 [PAGE_ONLY] 时返回自身，[raise] 已在 [FULL] 时返回自身，
 * 决策层据此判断档位是否还能动，不靠越界异常兜底。
 */
enum class Tier {

    /** 满档：预取、动效、质检、专名线、注区、图版全开。 */
    FULL,

    /** 关预取窗口：不做前翻页预排，其余附加层保留。 */
    NO_PREFETCH,

    /** 再关浮层动效：预取关闭，浮层 / 翻页动效停掉，其余保留。 */
    NO_MOTION,

    /** 简排版：预取、动效、质检、专名线关闭；注区与图版仍挂。 */
    MINIMAL,

    /** 单页直出：除正文外全部附加层关闭。 */
    PAGE_ONLY;

    /** 降一档；已在最低档则停在 [PAGE_ONLY]，不越界。 */
    fun lower(): Tier {
        val nextOrdinal = ordinal + 1
        return if (nextOrdinal <= PAGE_ONLY.ordinal) values()[nextOrdinal] else this
    }

    /** 升一档；已在最高档则停在 [FULL]，不越界。 */
    fun raise(): Tier {
        val prevOrdinal = ordinal - 1
        return if (prevOrdinal >= 0) values()[prevOrdinal] else this
    }
}
