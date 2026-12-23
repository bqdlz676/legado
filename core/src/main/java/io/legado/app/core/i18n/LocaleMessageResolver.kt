package io.legado.app.core.i18n

/**
 * 界面文案「键 → 语言标签 → 候选文案 → 占位符替换」纯 JVM 选择器（纯规则、零平台依赖、确定性）。
 *
 * 为什么归 core/i18n：外层 UI 只传语言标签、键表与参数字典进来，本件按四级回退链
 * 选出最终文案并做 `{name}` 占位符替换；不读资源文件、不碰 `java.util.Locale` 的
 * 隐式解析、不持全局状态。本件不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径〕空键表 / 非法语言标签 / 缺键 / 空文案 / 缺参 / 未用参 / printf 风格
 * 各落 sealed 互斥分支或留痕，禁 `null`、禁默认值兜底、禁静默降级、禁空白态。
 */
object LocaleMessageResolver {

    /**
     * 四级回退链枚举：精确标签 → 同主语言 → 缺省语言 → 键内首条候选；
     * 枚举名即结果回源键，别处不许另造回退级别名。
     */
    enum class FallbackLevel {
        /** 第一级：请求标签归一后与某候选语言逐字相等。 */
        EXACT,

        /** 第二级：主语言段（首个 `-` 前）与某候选主语言相等，如 zh-Hans 回退 zh。 */
        PRIMARY_LANGUAGE,

        /** 第三级：请求标签与主语言都未命中，回退到 [DEFAULT_FALLBACK_LANGUAGE]。 */
        DEFAULT_LANGUAGE,

        /** 第四级：缺省语言也不在候选内，取该键候选表的首条（表序即兜底序）。 */
        FIRST_CANDIDATE,
    }

    /** 缺省兜底语言：第三级固定取此标签；键表无此标签时再走首条候选。 */
    const val DEFAULT_FALLBACK_LANGUAGE: String = "en"

    /** 占位符开口符：`{name}` 语法的左括号；占位符正则集中在 [PLACEHOLDER_REGEX] 一处定义。 */
    const val PLACEHOLDER_OPEN: Char = '{'

    /** 占位符闭口符：`{name}` 语法的右括号。 */
    const val PLACEHOLDER_CLOSE: Char = '}'

    /** 占位符名允许字符：字母 / 数字 / 下划线；空名 `{}` 不命中、原样保留。 */
    private const val PLACEHOLDER_NAME_CHARS: String = "A-Za-z0-9_"

    /** 占位符语法正则：`{name}`，name 取自 [PLACEHOLDER_NAME_CHARS]；别处不另造占位符正则。 */
    val PLACEHOLDER_REGEX: Regex = Regex("\\{([$PLACEHOLDER_NAME_CHARS]+)}")

    /** printf 风格探针：`%s` `%d` `%1$s` `%2$d` 等；命中只留痕「风格不支持」，不做格式化。 */
    val PRINTF_STYLE_REGEX: Regex =
        Regex("%[-#+ 0,(]*(\\d+\\$)?[sdiouxXeEfFgGaAc%pn]")

    /** 合法标签字符集：字母 / 数字 / 连字符 / 下划线；其余字符（空格、斜杠、点等）判非法。 */
    private val LEGAL_TAG_REGEX: Regex = Regex("^[A-Za-z0-9][A-Za-z0-9_-]*$")

    /** 语言标签归一中间结构：[canonical] 归一后标签，[primary] 主语言段（首个 `-` 前）。 */
    data class NormalizedTag(
        val canonical: String,
        val primary: String,
    )

    /**
     * 解析封闭结论：成品 / 空键表 / 语言非法 / 缺键 / 空文案，五态互斥，禁 `null` 兜底；
     * 残缺态不猜默认成品，只带原因与已尝试链路。
     */
    sealed interface ResolveResult {

        /**
         * 正常解析完成：[message] 为替换后成品；[matchedLanguage] 为实际命中的候选语言；
         * [fallbackLevel] 为命中时所处的回退级；[usedParams] 为实际用到的参数名（按首现序去重）；
         * [missingParams] 为文案引用但字典缺失的参数名；[unusedParams] 为字典提供但文案未引用的参数名；
         * [unsupportedStyle] 为是否检出 printf 风格（检出则不做 printf 格式化，原样保留）；
         * [rawTemplate] 为命中的原始候选文案（替换前）。
         */
        data class Resolved(
            val key: String,
            val message: String,
            val matchedLanguage: String,
            val fallbackLevel: FallbackLevel,
            val usedParams: List<String>,
            val missingParams: List<String>,
            val unusedParams: List<String>,
            val unsupportedStyle: Boolean,
            val rawTemplate: String,
        ) : ResolveResult

        /** 空键表态：入参键表为空；无可选候选，不补默认文案。 */
        data class EmptyTable(val reason: String) : ResolveResult

        /** 语言非法态：标签为空 / 全空白 / 含非法字符；不猜测主语言。 */
        data class InvalidLocale(val tag: String, val reason: String) : ResolveResult

        /** 缺键态：键表非空但无此键；[attemptedChain] 为已按序尝试过的语言标签。 */
        data class MissingKey(
            val key: String,
            val attemptedChain: List<String>,
            val reason: String,
        ) : ResolveResult

        /** 空文案态：命中候选值为空串；不把空串当成品返回。 */
        data class EmptyMessage(
            val key: String,
            val matchedLanguage: String,
            val reason: String,
        ) : ResolveResult
    }

    /**
     * 解析入口：纯函数，不读时钟 / 配置 / 资源文件 / 平台 API；同输入两次调用结果逐字一致。
     *
     * @param key 文案键；键表内不存在时落 [ResolveResult.MissingKey]。
     * @param localeTag 请求语言标签，如 `zh-Hans` / `zh_Hant` / `en`；非法时落 [ResolveResult.InvalidLocale]。
     * @param table 键表：键 →（候选语言 → 候选文案）；空表落 [ResolveResult.EmptyTable]。
     * @param params 参数字典：占位符名 → 替换值；值为 `null` 视同缺参。
     */
    fun resolve(
        key: String,
        localeTag: String,
        table: Map<String, Map<String, String>>,
        params: Map<String, Any?> = emptyMap(),
    ): ResolveResult {
        if (table.isEmpty()) {
            return ResolveResult.EmptyTable("键表为空，无可选候选文案")
        }

        val normalized = normalizeTag(localeTag)
            ?: return ResolveResult.InvalidLocale(
                tag = localeTag,
                reason = invalidReason(localeTag),
            )

        val candidates = table[key]
            ?: return ResolveResult.MissingKey(
                key = key,
                attemptedChain = attemptedChain(normalized),
                reason = "键「$key」不在键表内；已尝试链路 ${attemptedChain(normalized)}",
            )

        val matched = matchLanguage(normalized, candidates)
            ?: return ResolveResult.MissingKey(
                key = key,
                attemptedChain = attemptedChain(normalized),
                reason = "键「$key」候选表为空；已尝试链路 ${attemptedChain(normalized)}",
            )

        val matchedLanguage = matched.first
        val rawTemplate = candidates.getValue(matchedLanguage)
        if (rawTemplate.isEmpty()) {
            return ResolveResult.EmptyMessage(
                key = key,
                matchedLanguage = matchedLanguage,
                reason = "键「$key」在语言 $matchedLanguage 下候选值为空串",
            )
        }

        val substituted = substitute(rawTemplate, params)
        return ResolveResult.Resolved(
            key = key,
            message = substituted.message,
            matchedLanguage = matchedLanguage,
            fallbackLevel = matched.second,
            usedParams = substituted.usedParams,
            missingParams = substituted.missingParams,
            unusedParams = substituted.unusedParams,
            unsupportedStyle = substituted.unsupportedStyle,
            rawTemplate = rawTemplate,
        )
    }

    /** 标签归一：去空白、小写、下划线归一连字符；非法返回 null，主语言取首个 `-` 前段。 */
    private fun normalizeTag(raw: String): NormalizedTag? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!LEGAL_TAG_REGEX.matches(trimmed)) return null
        val canonical = trimmed.lowercase().replace('_', '-')
        val primary = canonical.substringBefore('-')
        return NormalizedTag(canonical = canonical, primary = primary)
    }

    /** 非法标签原因文案：空 / 空白与非法字符两种口径分开写，便于回源判读。 */
    private fun invalidReason(raw: String): String {
        if (raw.trim().isEmpty()) return "语言标签为空或全空白"
        return "语言标签「$raw」含非法字符（允许字母、数字、连字符、下划线）"
    }

    /** 已尝试链路：归一标签 → 主语言段 → 缺省语言；缺键结果原样带回，便于上层解释。 */
    private fun attemptedChain(tag: NormalizedTag): List<String> =
        listOf(tag.canonical, tag.primary, DEFAULT_FALLBACK_LANGUAGE)

    /** 候选语言键归一：与请求标签同口径小写 + 下划线归一，避免大小写 / 分隔符差异误判未命中。 */
    private fun normalizeLanguageKey(language: String): String =
        language.trim().lowercase().replace('_', '-')

    /** 候选语言主语言段：与请求标签同口径取首个 `-` 前段。 */
    private fun primaryOf(language: String): String =
        normalizeLanguageKey(language).substringBefore('-')

    /** 四级回退匹配：按 [FallbackLevel] 顺序逐级探测，命中即返回候选语言键与回退级。 */
    private fun matchLanguage(
        tag: NormalizedTag,
        candidates: Map<String, String>,
    ): Pair<String, FallbackLevel>? {
        candidates.entries.firstOrNull { normalizeLanguageKey(it.key) == tag.canonical }?.let {
            return it.key to FallbackLevel.EXACT
        }
        candidates.entries.firstOrNull { normalizeLanguageKey(it.key) == tag.primary }?.let {
            return it.key to FallbackLevel.PRIMARY_LANGUAGE
        }
        candidates.entries.firstOrNull { primaryOf(it.key) == tag.primary }?.let {
            return it.key to FallbackLevel.PRIMARY_LANGUAGE
        }
        candidates.entries.firstOrNull {
            normalizeLanguageKey(it.key) == DEFAULT_FALLBACK_LANGUAGE
        }?.let {
            return it.key to FallbackLevel.DEFAULT_LANGUAGE
        }
        candidates.entries.firstOrNull()?.let {
            return it.key to FallbackLevel.FIRST_CANDIDATE
        }
        return null
    }

    /** 占位符替换中间结构：成品文案 + 三类参数留痕 + printf 风格标记。 */
    private data class Substitution(
        val message: String,
        val usedParams: List<String>,
        val missingParams: List<String>,
        val unusedParams: List<String>,
        val unsupportedStyle: Boolean,
    )

    /**
     * `{name}` 替换：同名重复占位符全部替换；缺参保留原占位符；未引用参数记未用参。
     * printf 风格只探针留痕，不调用任何格式化 API。
     */
    private fun substitute(
        template: String,
        params: Map<String, Any?>,
    ): Substitution {
        val referenced = linkedSetOf<String>()
        val missing = linkedSetOf<String>()
        val used = linkedSetOf<String>()

        val message = PLACEHOLDER_REGEX.replace(template) { match ->
            val name = match.groupValues[1]
            referenced.add(name)
            val value = params[name]
            if (value == null) {
                missing.add(name)
                match.value
            } else {
                used.add(name)
                value.toString()
            }
        }

        val unused = params.keys.filter { it !in referenced }
        val unsupportedStyle = PRINTF_STYLE_REGEX.containsMatchIn(template)
        return Substitution(
            message = message,
            usedParams = used.toList(),
            missingParams = missing.toList(),
            unusedParams = unused,
            unsupportedStyle = unsupportedStyle,
        )
    }
}
