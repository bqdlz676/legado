package io.legado.app.core.a2.i18n2

/** 取值落点档位；供上层统计各档命中占比。 */
enum class ResolveTier {
    /** 请求语言直接命中。 */
    DIRECT,

    /** 经中文回退命中。 */
    ZH_FALLBACK,

    /** 经英文回退命中。 */
    EN_FALLBACK,

    /** 回退链走完仍缺，收口到键名。 */
    KEY_FALLBACK,

    /** 语言标识非法，收口到键名并记非法。 */
    INVALID_LOCALE,
}

/**
 * 文案解析回执。
 *
 * @param text 最终展示文案；缺键时为键名本身
 * @param tier 取值落点档位
 * @param tag 三态标记，供上层统计消费
 */
data class ResolveResult(
    val text: String,
    val tier: ResolveTier,
    val tag: EntryTag,
)

/**
 * 多语文案解析器：键→多语值，缺键回退链 zh → en → key，非法 locale 收口到键名。
 *
 * 为什么回退链写死 zh → en：上层语言包未必全量，回退顺序是产品口径而不是数据口径；
 * 本层按固定顺序逐级试，任一级命中即返回，避免每次解析重排回退表。
 */
object I18nResolver {

    /** 回退链顺序：先中文后英文，最后落键名。 */
    private val FALLBACK_ORDER = listOf("zh", "en")

    /**
     * 解析 [bundles] 中 [key] 在 [locale] 下的文案。
     * 语言标识先去空白、转小写归一；空标识按非法 locale 收口。
     */
    fun resolve(bundles: Map<String, LocalizedBundle>, key: String, locale: String): ResolveResult {
        val normalized = LocaleTag.normalize(locale)
        if (LocaleTag.classify(normalized) == LocaleClass.EMPTY) {
            return ResolveResult(key, ResolveTier.INVALID_LOCALE, EntryTag.INVALID)
        }
        val bundle = bundles[key]
            ?: return ResolveResult(key, ResolveTier.KEY_FALLBACK, EntryTag.INVALID)
        bundle.values[normalized]?.let {
            return ResolveResult(it, ResolveTier.DIRECT, EntryTag.ASSUMED)
        }
        FALLBACK_ORDER.forEachIndexed { index, fallback ->
            bundle.values[fallback]?.let {
                val tier = if (index == 0) ResolveTier.ZH_FALLBACK else ResolveTier.EN_FALLBACK
                return ResolveResult(it, tier, EntryTag.CLAMPED)
            }
        }
        return ResolveResult(key, ResolveTier.KEY_FALLBACK, EntryTag.INVALID)
    }

    /**
     * 在可用语言集合里挑最接近请求语言的标识；精确相等优先，其次同语言不同地区。
     * 标识非法或无相近项返回 null，由调用方决定回退。
     */
    fun bestMatch(requested: String, available: Set<String>): String? {
        if (!LocaleTag.isValid(requested)) return null
        available.firstOrNull { it == requested }?.let { return it }
        val requestedLang = requested.substringBefore('-')
        return available.firstOrNull { it.substringBefore('-') == requestedLang }
    }

    /**
     * 文案包叠加：[override] 同键文案覆盖 [base]，同键内 override 缺的语言沿用 base。
     * 为什么按键合并而不是整体替换：分层语言包（基础包 + 定制包）通常只改部分键，
     * 整包替换会丢掉基础包其余键；逐键补值保留两侧。
     */
    fun overlay(
        base: Map<String, LocalizedBundle>,
        override: Map<String, LocalizedBundle>,
    ): Map<String, LocalizedBundle> {
        val merged = base.toMutableMap()
        override.forEach { (key, bundle) ->
            val existing = merged[key]
            merged[key] = if (existing == null) {
                bundle
            } else {
                existing.copy(values = existing.values + bundle.values)
            }
        }
        return merged
    }
}
