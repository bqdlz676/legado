package io.legado.app.core.text.layout.notefall

/**
 * 单注各档可用容量。
 *
 * @property inlineWidthPx 行内可注宽（px）。
 * @property footLines 本页脚注区剩余可占行。
 * @property endnoteLines 章末注池剩余可占行。
 * @property charPx 单字宽（px），交 [Need] 折算需求。
 */
data class FallCapacity(
    val inlineWidthPx: Double,
    val footLines: Int,
    val endnoteLines: Int,
    val charPx: Double,
)

/**
 * 降级开关：哪些档允许尝试。
 *
 * 为什么档级开关外置：禁页脚（排版体例不设脚注）、禁行内（竖排 / 夹注体例）是上层体例决定，
 * 裁决层只按开关跳过，不把体例分支写死在阶梯里。
 */
data class FallSpec(
    val allowInline: Boolean = true,
    val allowFoot: Boolean = true,
    val allowEndnote: Boolean = true,
) {
    /** 某档是否允许尝试；[Tier.DROP] 是末档兜底，不受开关约束。 */
    fun allowed(tier: Tier): Boolean = when (tier) {
        Tier.INLINE -> allowInline
        Tier.FOOT -> allowFoot
        Tier.ENDNOTE -> allowEndnote
        Tier.DROP -> true
    }
}

/**
 * 被拒档位回执：档位 + 缺口。
 *
 * @property gap 缺口 = 需求 − 容量，必须为正数；为负说明本该放得下，属口径错误，直接断言拦掉。
 */
data class RejectedTier(
    val tier: Tier,
    val gap: Double,
)

/**
 * 单注降级裁决回执。
 *
 * @property tier 最终落位档；全拒时为 [Tier.DROP]，绝不返 null 让注消失得无声。
 * @property accepted 落在 INLINE / FOOT / ENDNOTE 某一可争取档。
 * @property dropped 四档（含被跳过档）都未接住，落到末档 DROP。
 * @property invalid 规格全禁或几何口径不可信，按无效口径兜底。
 * @property empty 注文为空。
 * @property rejected 依次被拒的档与缺口。
 * @property skipped 规格禁掉、未参与比较的档。
 * @property need 折算出的分档需求，回执留档供上层复核。
 */
data class FallResult(
    val tier: Tier,
    val accepted: Boolean,
    val dropped: Boolean,
    val invalid: Boolean,
    val empty: Boolean,
    val rejected: List<RejectedTier>,
    val skipped: List<Tier>,
    val need: NoteNeed,
)

/**
 * 沿降级阶梯裁决：从 [Tier.INLINE] 起逐档试，第一个放得下的档接住；
 * 放不下的档记缺口，全拒才回 [Tier.DROP]。
 *
 * 为什么阶梯顺序固定：所见最近优先——行内 > 页脚 > 章末，读者对照距离依次让渡；
 * 顺序由档位枚举序定，接线层不可调换。
 */
class Fall(private val need: Need = Need()) {

    private val epsilon = 1e-9

    /**
     * 裁决一条注文落哪一档。
     *
     * @param note 注文原文。
     * @param capacity 各档剩余容量。
     * @param spec 档级开关；三档可争取档全禁时判 invalid 回 DROP。
     */
    fun fall(note: String, capacity: FallCapacity, spec: FallSpec): FallResult {
        val need = this.need.need(note, capacity.inlineWidthPx, capacity.charPx)

        val skippable = listOf(Tier.INLINE, Tier.FOOT, Tier.ENDNOTE)
        if (skippable.none(spec::allowed)) {
            // 体例把可争取档全禁了：没有合法落位，回 DROP 并标 invalid，不假装放得下。
            return FallResult(
                tier = Tier.DROP,
                accepted = false,
                dropped = false,
                invalid = true,
                empty = need.empty,
                rejected = emptyList(),
                skipped = skippable,
                need = need,
            )
        }

        if (need.invalid) {
            // 几何口径不可信：零需求不能当真放得下，兜底 DROP 并标 invalid。
            return FallResult(
                tier = Tier.DROP,
                accepted = false,
                dropped = false,
                invalid = true,
                empty = need.empty,
                rejected = emptyList(),
                skipped = emptyList(),
                need = need,
            )
        }

        val rejected = mutableListOf<RejectedTier>()
        // 规格禁掉的档先全部记入 skipped：即便更早的可争取档接住，禁档仍须留痕。
        val skipped = skippable.filter { !spec.allowed(it) }.toMutableList()

        for (tier in skippable) {
            if (!spec.allowed(tier)) continue
            val fit = fits(tier, need, capacity)
            if (fit.fits) {
                return FallResult(
                    tier = tier,
                    accepted = true,
                    dropped = false,
                    invalid = false,
                    empty = need.empty,
                    rejected = rejected.toList(),
                    skipped = skipped.toList(),
                    need = need,
                )
            }
            check(fit.gap > 0.0) { "缺口必须为正：$tier gap=${fit.gap}" }
            rejected += RejectedTier(tier, fit.gap)
        }

        // 三档可争取档全拒：末档 DROP 兜底，回执留 dropped，注不静默消失。
        return FallResult(
            tier = Tier.DROP,
            accepted = false,
            dropped = true,
            invalid = false,
            empty = need.empty,
            rejected = rejected.toList(),
            skipped = skipped.toList(),
            need = need,
        )
    }

    /** 单档容量比较：放得下与否 + 缺口；缺口只在放不下时取正。 */
    private fun fits(tier: Tier, need: NoteNeed, capacity: FallCapacity): FitCheck = when (tier) {
        Tier.INLINE -> {
            val gap = need.inlineWidthPx - capacity.inlineWidthPx
            FitCheck(gap <= epsilon, gap)
        }
        Tier.FOOT -> {
            val gap = (need.footLines - capacity.footLines).toDouble()
            FitCheck(gap <= 0.0, gap)
        }
        Tier.ENDNOTE -> {
            val gap = (need.footLines - capacity.endnoteLines).toDouble()
            FitCheck(gap <= 0.0, gap)
        }
        Tier.DROP -> FitCheck(false, 0.0)
    }

    private data class FitCheck(val fits: Boolean, val gap: Double)
}
