package io.legado.app.core.text.layout.notefall

/**
 * 注文降级档位。
 *
 * 〔阶梯方向〕枚举序即降级方向：[INLINE] 行内小字最优（随文所见），放不下退到 [FOOT] 页脚，
 * 再退 [ENDNOTE] 章末，四档都放不下才落到 [DROP] 不显示。接线层不得自行调换先后。
 *
 * 端点：[DROP] 是末档兜底，不是可争取的落位档；降级遍历只试前三档，全拒才回 DROP。
 */
enum class Tier {

    /** 行内小字：注文紧跟锚点排在正文行内，占宽最省、所见最近。 */
    INLINE,

    /** 页脚：注文移到本页脚注区，按行占页脚行预算。 */
    FOOT,

    /** 章末：注文移到本章末尾注池，不占本页版面。 */
    ENDNOTE,

    /** 不显示：四档都放不下时的末档兜底；不许静默丢注，必须留 dropped 回执。 */
    DROP;

    companion object {

        /**
         * 档位优先级整数：[INLINE] 0 最优，逐级增大，[DROP] 3 最末。
         * 排序、平均降级档数都按这个口径，不直接读枚举序以外的隐式约定。
         */
        fun order(tier: Tier): Int = tier.ordinal

        /**
         * 按档位名解析；未识别（含空串、拼错、旧档名）归 [FOOT]，标 [ResolvedTier.assumed]
         * 并记 [ResolvedTier.invalid]。为什么兜底到 FOOT 而不是 DROP：未知档位只代表
         * 上层传了旧口径，注文本身仍应可见，先按最常见的页脚档落位，由回执暴露待修。
         */
        fun resolve(id: String?): ResolvedTier {
            val known = Tier.values().firstOrNull { it.name.equals(id, ignoreCase = true) }
            if (known != null) {
                return ResolvedTier(tier = known, assumed = false, invalid = false)
            }
            return ResolvedTier(tier = FOOT, assumed = true, invalid = true)
        }
    }
}

/**
 * 档位解析回执：解析出的档位 + 两个兜底标记。
 *
 * @property tier 解析（或兜底）后的档位。
 * @property assumed 档位是兜底猜的，不是调用方明确指定。
 * @property invalid 入参档位不可识别，按无效口径处理。
 */
data class ResolvedTier(
    val tier: Tier,
    val assumed: Boolean,
    val invalid: Boolean,
)
