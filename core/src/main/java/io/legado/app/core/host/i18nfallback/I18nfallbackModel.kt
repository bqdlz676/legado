package io.legado.app.core.host.i18nfallback

/** 单条回退输入：文案键、请求语种标签、各语种文案包；空键在 Host 侧判 Failed。 */
data class LocaleRequest(
    val key: String,
    val locale: String,
    val bundles: Map<String, Map<String, String>>,
)

/** 单条回退结论：命中档、成文串、逐级尝试过的语种链。 */
data class FallbackEntry(
    val key: String,
    val resolved: String,
    val tier: String,
    val chain: List<String>,
)

/** 回退只读快照；entry 为空档时取 [EMPTY_ENTRY]，不使用 null 兜底。 */
data class FallbackState(
    val entry: FallbackEntry,
    val nowMs: Long,
) {
    companion object {
        /** 空档哨兵：全空，供 Empty/Failed 态占位。 */
        val EMPTY_ENTRY: FallbackEntry = FallbackEntry("", "", "", emptyList())
    }
}

/** 事件封闭集合：逐级回退 / 复位，回退规则收口在 I18nfallbackHost。 */
sealed interface I18nfallbackEvent {
    /** 按 语言-地区 → 语言 → 简中 → 原文 逐级查找。 */
    data class Resolve(val request: LocaleRequest, val nowMs: Long) : I18nfallbackEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : I18nfallbackEvent
}

/** 命中档常量：EXACT 精确；LANGUAGE 语言级；ZH_CN 简中兜底；ORIGINAL 原文兜底。 */
object FallbackTier {
    const val EXACT = "exact"
    const val LANGUAGE = "language"
    const val ZH_CN = "zh-cn"
    const val ORIGINAL = "original"
}

/** 宿主显式四态：Ready（精确命中）/ Degraded（兜底命中）/ Empty（无文案包）/ Failed（非法输入）。 */
enum class FallbackStage { Ready, Degraded, Empty, Failed }
