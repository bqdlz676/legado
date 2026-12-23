package io.legado.app.core.i18n.fallback

/**
 * 语言标签回退链生成件：`zh-Hans-CN → zh-Hans → zh → 默认(en)` 的候选链逐级剥段。
 *
 * 为什么归 core/i18n/fallback：外层只传请求标签与缺省标签，本件产出有序候选链；
 * 不读资源文件、不碰 `java.util.Locale` 隐式解析、不持全局状态。纯函数，可复现。
 *
 * 口径：trim 后小写、下划线归一为连字符；合法标签从完整标签起，逐次剥去最右 `-`
 * 后段（zh-Hans-CN → zh-Hans → zh），末尾追加缺省标签，链内去重保序；
 * 空标签 / 含非法字符标签不猜主语言，链只保留缺省标签并标 [FallbackChain.invalid]。
 */
object LocaleFallbackChain {

    /** 缺省兜底标签：第三级固定回退到此；调用方可在 [buildChain] 覆盖。 */
    const val DEFAULT_FALLBACK_TAG: String = "en"

    /** 合法标签字符集：字母 / 数字 / 连字符 / 下划线；与相邻解析件同口径，非法即拒收。 */
    private val LEGAL_TAG_REGEX: Regex = Regex("^[A-Za-z0-9][A-Za-z0-9_-]*$")

    /**
     * 回退链回执：[requested] 归一后的请求标签（非法时为原始串留痕）；
     * [ordered] 按探测序排列的候选标签；[invalid] 入参标签是否非法。
     */
    data class FallbackChain(
        val requested: String,
        val ordered: List<String>,
        val invalid: Boolean,
    )

    /** 标签归一：小写 + 下划线归一连字符；与链内候选比对同口径。 */
    private fun normalizeTag(raw: String): String =
        raw.trim().lowercase().replace('_', '-')

    /**
     * 生成入口：[localeTag] 请求标签；[defaultTag] 缺省兜底标签，空串时退回 [DEFAULT_FALLBACK_TAG]。
     * 非法标签不抛异常：链内只放缺省标签，invalid 位显式留痕。
     */
    fun buildChain(localeTag: String, defaultTag: String = DEFAULT_FALLBACK_TAG): FallbackChain {
        val trimmed = localeTag.trim()
        val normalizedDefault = normalizeTag(defaultTag).ifEmpty { DEFAULT_FALLBACK_TAG }

        if (trimmed.isEmpty() || !LEGAL_TAG_REGEX.matches(trimmed)) {
            return FallbackChain(
                requested = localeTag,
                ordered = listOf(normalizedDefault),
                invalid = true,
            )
        }

        val canonical = normalizeTag(trimmed)
        val ordered = LinkedHashMap<String, Unit>()
        var current = canonical
        while (current.isNotEmpty()) {
            ordered[current] = Unit
            val dash = current.lastIndexOf('-')
            if (dash < 0) break
            current = current.substring(0, dash)
        }
        ordered[normalizedDefault] = Unit
        return FallbackChain(
            requested = canonical,
            ordered = ordered.keys.toList(),
            invalid = false,
        )
    }
}
