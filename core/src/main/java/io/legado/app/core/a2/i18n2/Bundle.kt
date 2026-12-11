package io.legado.app.core.a2.i18n2

/**
 * 文案取值 / 回退标记三态：供上层按档统计消费，本层不据此改判回退结论。
 *
 * 为什么本地各包自带一份枚举：包间约定互不 import，不能跨包共用标记件；
 * 三态口径与同族裁决件一致，命名对齐便于上层统一聚合。
 */
enum class EntryTag {
    /** 取值按请求语言直接命中，未走回退。 */
    ASSUMED,

    /** 取值经回退链补齐（zh / en / key）。 */
    CLAMPED,

    /** 语言标识非法或整表缺键，收口到键名本身并留痕。 */
    INVALID,
}

/**
 * 单键多语文案包。
 *
 * @param key 文案键，整表缺键时回退到的最终标识
 * @param values 语言标识到文案；键取归一后的小写 locale
 */
data class LocalizedBundle(
    val key: String,
    val values: Map<String, String>,
)

/** 语言标识校验分类：合法 / 空标识 / 格式非法。 */
enum class LocaleClass {
    VALID,
    EMPTY,
    MALFORMED,
}

/** 语言标识归一与校验工具；纯函数，解析前先判定标识是否可解析。 */
object LocaleTag {

    /** 合法形态：两位语言字母，可选 `-地区/脚本` 段；整体小写归一。 */
    private val VALID_PATTERN = Regex("^[a-z]{2}(-[a-z0-9]+)*$")

    /** 归一：去空白、转小写；不做语言别名映射，别名归上层语言包维护。 */
    fun normalize(raw: String): String = raw.trim().lowercase()

    /** 分类：空标识、格式非法、合法三态。 */
    fun classify(raw: String): LocaleClass {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return LocaleClass.EMPTY
        return if (VALID_PATTERN.matches(normalized)) LocaleClass.VALID else LocaleClass.MALFORMED
    }

    /** 是否可参与直接命中；非法标识不进可用语言匹配。 */
    fun isValid(raw: String): Boolean = classify(raw) == LocaleClass.VALID
}

/** 复数 / 量词类别；中文量词多落在 OTHER，ONE 供英语类语言一计数用。 */
enum class PluralCategory {
    ONE,
    OTHER,
}

/**
 * 复数规则接口：把数量映射到类别。
 *
 * 为什么留接口而不是写死计数规则：不同语言复数类别数量不同（英语两类、俄语三类），
 * 本层只定义类别判定入口，具体规则由上层语言包注入。
 */
interface PluralRule {

    /** 按数量 [count] 判定复数类别。 */
    fun select(count: Long): PluralCategory
}

/** 默认规则：恰为 1 归 ONE，其余归 OTHER。 */
object DefaultPluralRule : PluralRule {
    override fun select(count: Long): PluralCategory =
        if (count == 1L) PluralCategory.ONE else PluralCategory.OTHER
}

/**
 * 按类别取文案表单；缺该类别表单时回落 OTHER，再缺返回空串。
 *
 * 为什么缺类别兜底 OTHER：表单表通常只写最常用的一类，逐类别补齐成本高；
 * 回退到 OTHER 比直接显示类别名更接近可用文案。
 */
fun pluralForm(forms: Map<PluralCategory, String>, category: PluralCategory): String =
    forms[category] ?: forms[PluralCategory.OTHER].orEmpty()
