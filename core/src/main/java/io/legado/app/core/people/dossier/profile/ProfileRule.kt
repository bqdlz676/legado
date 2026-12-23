package io.legado.app.core.people.dossier.profile

/**
 * 档案字段规则与基础归一纯函数（阈值／分隔符集中一处，调参只改本件）。
 *
 * 为什么规则单列：字段键、兜底标签、年份合法区间在校验与测试两侧都要引用；
 * 散落到处理器里会出现两处口径漂移，故收成单一来源。
 */
object ProfileRule {

    /** 字段键：姓名（主键，缺失即 Invalid）。 */
    const val FIELD_NAME: String = "name"

    /** 字段键：字号（软缺失，进 missingFields）。 */
    const val FIELD_COURTESY: String = "courtesy"

    /** 字段键：朝代（软缺失）。 */
    const val FIELD_DYNASTY: String = "dynasty"

    /** 字段键：生年（软缺失）。 */
    const val FIELD_BIRTH: String = "birthYear"

    /** 字段键：卒年（软缺失）。 */
    const val FIELD_DEATH: String = "deathYear"

    /** 字段键：来源出处（软缺失；无来源则人物线索不可交叉验证）。 */
    const val FIELD_SOURCE: String = "sourceRefs"

    /** 缺失兜底标签：年份／朝代查无实据时统一用「不详」，不崩、不猜。 */
    const val UNKNOWN_LABEL: String = "不详"

    /** 生年合法下限：兜底到上古传说纪年；早于此视为录入错（如把页码当年份）。 */
    const val YEAR_MIN: Int = -2200

    /** 生年合法上限：晚于当代可预见纪年视为录入错。 */
    const val YEAR_MAX: Int = 2100

    /** 字号分隔符集合：全角／半角顿号逗号斜杠分号空格混用，统一拆分。 */
    private val COURTESY_SEPARATORS: CharArray =
        charArrayOf('、', '，', ',', '/', '／', '；', ';', ' ')

    /** 文本归一：去首尾空白、内部连续空白压成单空格；空串返回空串。 */
    fun normalizeText(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /**
     * 字号拆分：按分隔符切开、逐项归一、丢空项、保序去重。
     * 为什么保序去重：同一字号在不同来源重复出现不应占两条目；先出现者保留。
     */
    fun splitCourtesy(raw: String): List<String> {
        val out = LinkedHashSet<String>()
        raw.split(*COURTESY_SEPARATORS).forEach { token ->
            val norm = normalizeText(token)
            if (norm.isNotEmpty()) out.add(norm)
        }
        return out.toList()
    }

    /**
     * 年份解析：从原文抽取首个整数纪年；「公元前／前」前缀取负；无可解析数字返 null。
     * 为什么不引历法时间库：core 纯 JVM 口径只做整数纪年比对，无需历法换算；
     * 解析失败由调用方落「不详」兜底，不抛异常。
     */
    fun parseYear(raw: String): Int? {
        val text = normalizeText(raw)
        if (text.isEmpty() || text.contains(UNKNOWN_LABEL) || text.contains("？") || text.contains("?")) {
            // 显式存疑字样不算可解析纪年；留 null 走兜底标签。
            return null
        }
        val isBCE = text.startsWith("公元前") || text.startsWith("前")
        val digits = Regex("-?\\d+").find(text)?.value ?: return null
        val year = digits.toIntOrNull() ?: return null
        return if (isBCE) -year else year
    }

    /** 来源清单归一：逐项去空白、丢空项、保序去重。 */
    fun normalizeSources(raw: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        raw.forEach { item ->
            val norm = normalizeText(item)
            if (norm.isNotEmpty()) out.add(norm)
        }
        return out.toList()
    }
}
