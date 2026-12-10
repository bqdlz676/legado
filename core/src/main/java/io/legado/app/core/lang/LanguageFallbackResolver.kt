package io.legado.app.core.lang

/**
 * 语言标签判定与逐级回退裁决纯 JVM 内核（纯规则、零平台依赖、确定性；不调
 * `java.util.Locale` 隐式解析，不读文件 / 网络 / 时钟，同输入两次调用逐字段一致）。
 *
 * 〔本件定位〕给定一个 BCP-47 风格语言标签（如 `zh-Hant-TW`）与可选的支持语言集，
 * 完成：结构解析 → 大小写规范化 → 逐级父语言下探 → 命中或显式回退默认。只出标签结构、
 * 回退链与 sealed 结论；不做文案翻译、不查候选资源、不替上层选最终语种音色。
 *
 * 〔规范化口径〕主语言恒小写；脚本子标签首字母大写其余小写（`hant` → `Hant`）；
 * 地区子标签恒大写（`tw` → `TW`）；变体 / 扩展子标签小写；下划线 `_` 归一为连字符 `-`。
 *
 * 〔回退链〕完整标签 → 去地区（语言-脚本）→ 去脚本（仅主语言）→ 默认标签；命中即停，
 * 禁止完整标签直跳默认。链上无祖先命中支持集时回退 [DEFAULT_FALLBACK_TAG]，并标记
 * unknown；标签非法（空 / 全空白 / 超长 / 非法字符 / 主语言非法）落
 * [LanguageFallbackState.Unparseable]，不猜默认。
 *
 * 〔与相邻件分工〕`core/i18n/LocaleMessageResolver.kt` 在候选文案键表上做「键 → 语言 →
 * 文案」四级匹配，本件不碰键表与文案；`core/font/FontFallbackResolver.kt` 按缺字选字体链，
 * `core/voice/TtsFallbackResolver.kt` 按引擎池选 TTS 链，二者语种判定只消费本件结论。
 *
 * 〔规格锚点〕回退层级（完整 → 去地区 → 去脚本 → 主语言 → 默认）与默认语言取值在
 * `docs/落文-规格切片/` 与 `docs/落文-规矩总纲.md` 中未单列条目（已实读 grep 无命中），
 * 属本件兜底口径：默认标签 `en` 与 `core/i18n/LocaleMessageResolver.kt` 既有
 * `DEFAULT_FALLBACK_LANGUAGE = "en"` 对齐，避免两套缺省语种漂移；层级序按 BCP-47
 * 常规匹配顺序（区域 → 脚本 → 语言基干）取定。阈值集中在本件常量表，别处不另造魔法数。
 */
object LanguageFallbackResolver {

    // ---- 集中阈值：改口径只改这里，KDoc 依据见上 ----

    /** 缺省兜底语言：候选链全空或全未命中时落到此标签；与 i18n 既有缺省语种同值。 */
    const val DEFAULT_FALLBACK_TAG: String = "en"

    /** 标签整体长度上限（含连字符）；超出显式拒绝，不截断。 */
    const val MAX_TAG_LENGTH: Int = 35

    /** 主语言段长度上限；下限 [PRIMARY_MIN_LENGTH]，主语言须全字母。 */
    const val MAX_PRIMARY_LENGTH: Int = 8

    /** 单个子标签（脚本 / 地区 / 变体）长度上限。 */
    const val MAX_SUBTAG_LENGTH: Int = 8

    /** 子标签个数上限（不含主语言段）；超出显式拒绝。 */
    const val MAX_SUBTAG_COUNT: Int = 6

    /** 主语言段长度下限；短于该值判主语言非法。 */
    private const val PRIMARY_MIN_LENGTH: Int = 2

    /** 脚本子标签长度（BCP-47 四字母脚本码，如 Hant / Hans / Latn）。 */
    private const val SCRIPT_SUBTAG_LENGTH: Int = 4

    /** 字母地区码长度（两位字母，如 TW / US）。 */
    private const val REGION_ALPHA_LENGTH: Int = 2

    /** 数字地区码长度（三位数字，如 419）。 */
    private const val REGION_DIGIT_LENGTH: Int = 3

    /** 合法标签字符集：字母 / 数字 / 连字符 / 下划线；其余字符（空格、斜杠、点等）判非法。 */
    private val LEGAL_TAG_REGEX: Regex = Regex("^[A-Za-z0-9][A-Za-z0-9_-]*$")

    /**
     * 解析入口：纯函数裁决语言标签与可选支持集，返回四态封闭结论。
     *
     * @param raw 请求语言标签，如 `zh-Hant-TW` / `en-us` / `zh_Hans`；非法落 [LanguageFallbackState.Unparseable]。
     * @param supported 上层可用语言标签集；`null` 表示不做命中校验，结构合法即判已判定。
     * @param defaultTag 链上全未命中时的兜底标签，默认 [DEFAULT_FALLBACK_TAG]。
     */
    fun resolve(
        raw: String,
        supported: Set<String>? = null,
        defaultTag: String = DEFAULT_FALLBACK_TAG,
    ): LanguageFallbackState {
        val events = mutableListOf<FallbackEvent>()
        val tag = parseOrNull(raw, events)
            ?: return LanguageFallbackState.Unparseable(
                raw = raw,
                reason = reasonOf(raw),
                events = events.toList(),
            )

        val chain = canonicalChain(tag, events)
        events.add(FallbackEvent.TagAccepted(tag.canonical()))

        if (supported == null) {
            return LanguageFallbackState.Determined(
                tag = tag,
                canonical = tag.canonical(),
                fallbackChain = chain,
                events = events.toList(),
            )
        }

        val known = supported.mapNotNull { parseOrNull(it, null) }
        val knownByCanonical: Map<String, LanguageTag> =
            known.associateBy { it.canonical() }
        val knownPrimaries: Set<String> = known.map { it.primary }.toSet()

        knownByCanonical[tag.canonical()]?.let {
            return LanguageFallbackState.Determined(
                tag = tag,
                canonical = tag.canonical(),
                fallbackChain = chain,
                events = events.toList(),
            )
        }

        for ((dropIdx, ancestor) in chain.drop(1).withIndex()) {
            val ancestorTag = knownByCanonical[ancestor] ?: continue
            events.add(FallbackEvent.MatchedParent(ancestor))
            // 回退链截到命中祖先为止：二级命中不带出更下一级主语言，三级命中才含去地区那一级。
            val matchedChain = chain.subList(0, dropIdx + 2)
            return LanguageFallbackState.FallbackToParent(
                requested = tag,
                parentTag = ancestorTag,
                parentCanonical = ancestor,
                fallbackChain = matchedChain,
                events = events.toList(),
            )
        }

        val unknown = tag.primary !in knownPrimaries
        events.add(FallbackEvent.SwitchedToDefault(defaultTag, unknown))
        return LanguageFallbackState.FallbackToDefault(
            requestedCanonical = tag.canonical(),
            defaultTag = defaultTag,
            unknown = unknown,
            attemptedChain = chain,
            reason = "候选链 ${chain} 均未命中支持集，回退默认标签 $defaultTag",
            events = events.toList(),
        )
    }

    /**
     * 解析为结构化标签：不做命中校验；非法返回 `null`。对外只读解析口径，
     * 上层需要单独规范化标签时使用；事件轨迹只在内部裁决入口留痕。
     */
    fun parseOrNull(raw: String): LanguageTag? = parseOrNull(raw, null)

    /**
     * 构造逐级回退候选链：完整标签 → 去地区（语言-脚本）→ 去脚本（仅主语言），
     * 相邻重复项去重，主语言恒为链尾；[events] 非空时每下探一级记一条 [FallbackEvent.DroppedSubtag]。
     */
    fun canonicalChain(
        tag: LanguageTag,
        events: MutableList<FallbackEvent>? = null,
    ): List<String> {
        val full = tag.canonical()
        val withoutRegion = listOfNotNull(tag.primary, tag.script)
            .joinToString("-")
        val chain = mutableListOf(full)
        if (tag.region != null && withoutRegion != full) {
            events?.add(FallbackEvent.DroppedSubtag(DropLevel.REGION, full, withoutRegion))
            chain.add(withoutRegion)
        } else if (withoutRegion != full) {
            chain.add(withoutRegion)
        }
        if (tag.script != null && tag.primary != withoutRegion) {
            events?.add(FallbackEvent.DroppedSubtag(DropLevel.SCRIPT, withoutRegion, tag.primary))
            chain.add(tag.primary)
        }
        return chain.distinct()
    }

    /** 内部解析：[events] 非空时拒绝末位补 [FallbackEvent.Rejected]；非法返回 `null`。 */
    private fun parseOrNull(
        raw: String,
        events: MutableList<FallbackEvent>?,
    ): LanguageTag? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            reject(events, "语言标签为空或全空白")
            return null
        }
        if (trimmed.length > MAX_TAG_LENGTH) {
            reject(events, "语言标签长度 ${trimmed.length} 超过上限 $MAX_TAG_LENGTH")
            return null
        }
        if (!LEGAL_TAG_REGEX.matches(trimmed)) {
            reject(events, "语言标签「$trimmed」含非法字符（允许字母、数字、连字符、下划线）")
            return null
        }

        val segments = trimmed.replace('_', '-').split('-')
        if (segments.any { it.isEmpty() }) {
            reject(events, "语言标签「$trimmed」含空段（连续 / 首尾连字符）")
            return null
        }
        if (segments.size - 1 > MAX_SUBTAG_COUNT) {
            reject(events, "语言标签子标签数超过上限 $MAX_SUBTAG_COUNT")
            return null
        }
        if (segments.any { it.length > MAX_SUBTAG_LENGTH }) {
            val over = segments.first { it.length > MAX_SUBTAG_LENGTH }
            reject(events, "子标签「$over」长度超过上限 $MAX_SUBTAG_LENGTH")
            return null
        }

        val primaryRaw = segments.first()
        if (!primaryRaw.all(Char::isLetter) ||
            primaryRaw.length < PRIMARY_MIN_LENGTH ||
            primaryRaw.length > MAX_PRIMARY_LENGTH
        ) {
            reject(events, "主语言段「$primaryRaw」非法（须为 $PRIMARY_MIN_LENGTH–$MAX_PRIMARY_LENGTH 位字母）")
            return null
        }
        val primary = primaryRaw.lowercase()

        var script: String? = null
        var region: String? = null
        val variants = mutableListOf<String>()
        for (segment in segments.drop(1)) {
            when {
                script == null && segment.length == SCRIPT_SUBTAG_LENGTH &&
                    segment.all(Char::isLetter) -> script = titleCase(segment)
                region == null && segment.isRegionCode() -> region = segment.uppercase()
                else -> variants.add(segment.lowercase())
            }
        }
        return LanguageTag(
            primary = primary,
            script = script,
            region = region,
            variants = variants,
        )
    }

    /** 地区子标签判定：两位字母码或三位数字码；其余形态归变体。 */
    private fun String.isRegionCode(): Boolean =
        (length == REGION_ALPHA_LENGTH && all(Char::isLetter)) ||
            (length == REGION_DIGIT_LENGTH && all(Char::isDigit))

    /** 脚本子标签规范化：首字母大写、其余小写（`hant` / `HANT` → `Hant`）。 */
    private fun titleCase(segment: String): String =
        segment.substring(0, 1).uppercase() + segment.substring(1).lowercase()

    /** 拒绝留痕：事件表非空时补 Rejected 末位；原因文案与返回分支保持同一口径。 */
    private fun reject(events: MutableList<FallbackEvent>?, reason: String) {
        events?.add(FallbackEvent.Rejected(reason))
    }

    /** 非法原因回读：与 [parseOrNull] 同一套文案，供 Unparseable 分支原样带出。 */
    private fun reasonOf(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> "语言标签为空或全空白"
            trimmed.length > MAX_TAG_LENGTH ->
                "语言标签长度 ${trimmed.length} 超过上限 $MAX_TAG_LENGTH"
            !LEGAL_TAG_REGEX.matches(trimmed) ->
                "语言标签「$trimmed」含非法字符（允许字母、数字、连字符、下划线）"
            trimmed.replace('_', '-').split('-').any { it.isEmpty() } ->
                "语言标签「$trimmed」含空段（连续 / 首尾连字符）"
            trimmed.replace('_', '-').split('-').size - 1 > MAX_SUBTAG_COUNT ->
                "语言标签子标签数超过上限 $MAX_SUBTAG_COUNT"
            trimmed.replace('_', '-').split('-').any { it.length > MAX_SUBTAG_LENGTH } ->
                "子标签长度超过上限 $MAX_SUBTAG_LENGTH"
            else -> "主语言段非法（须为 $PRIMARY_MIN_LENGTH–$MAX_PRIMARY_LENGTH 位字母）"
        }
    }
}
