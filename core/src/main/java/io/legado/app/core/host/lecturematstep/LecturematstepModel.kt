// 文件：LecturematstepModel.kt
// 职责：讲学层级输入模型、五阶口径常量与别名归属表；只承载称谓与规模，不做落阶判定。
package io.legado.app.core.host.lecturematstep

/**
 * 讲学层级原始输入。
 * 为什么同时收称谓与序号：史料记载或写学名、或写序号，两者可交叉印证；
 * 适用条件：序号 0 表示未给序号，称谓为空时才以序号落阶；负数与超界序号由 Host 判错。
 */
data class LecturematstepModel(
    val tierName: String,   // 层级称谓：标准名、别名或非标准称谓均可
    val tierNo: Int,        // 层级序号：1 至 5 为标准阶次，0 为未给
    val seats: Int          // 讲堂座席规模：用于规模落阶交叉判定，0 表示未记规模
) {
    // 仅给称谓的便捷构造：序号与规模留空，由 Host 按称谓落阶
    constructor(tierName: String) : this(tierName, 0, 0)

    // 称谓是否为空白：纯空格与空串都视为未给称谓，不能参与名称映射
    val nameBlank: Boolean get() = tierName.isBlank()

    // 称谓去空白后的写法：映射前统一 trim，避免全角空格与首尾空格造成别名漏配
    val trimmedName: String get() = tierName.trim()

    // 序号是否落在合法区间：0 为未给，1 至 5 为标准阶次，其余为讹录
    val tierNoInRange: Boolean get() = tierNo in 0..LecturematstepTier.MAX_TIER

    // 座席规模是否非负：负数属讹录，0 为未记规模，不参与规模落阶
    val seatsNonNegative: Boolean get() = seats >= 0

    // 是否给了序号：序号为 0 表示缺省，落阶只能走称谓依据
    val tierNoGiven: Boolean get() = tierNo != 0

    // 称谓是否在标准五阶正名内：仅精确比对，不含别名与非标准称谓
    fun isStandardName(): Boolean = trimmedName in STANDARD_NAMES

    // 规模是否已记：席数大于零才参与规模落阶印证，零值视为未记
    fun seatsRecorded(): Boolean = seats > 0

    companion object {
        // 规模未记的阶次标记：sizeTierNo 为 0 表示未记规模，不参与阶间印证
        const val TIER_UNRECORDED = 0

        // 标准称谓表：五阶正名，映射时逐一精确比对，不收模糊包含
        val STANDARD_NAMES: List<String> = listOf("蒙馆", "社学", "书院", "府学", "国子监")

        // 别名表：别称与标准阶次的对应。为什么单列别名表：别名属可识别的旧称，
        // 落阶结果与标准名一致，但 attributed 标真，注记层可看出原文用的是旧称。
        val ALIAS_TO_TIER: Map<String, Int> = mapOf(
            "乡塾" to LecturematstepTier.MENGGUAN,
            "私塾" to LecturematstepTier.MENGGUAN,
            "村塾" to LecturematstepTier.MENGGUAN,
            "家塾" to LecturematstepTier.MENGGUAN,
            "义学" to LecturematstepTier.SHEXUE,
            "乡学" to LecturematstepTier.SHEXUE,
            "精舍" to LecturematstepTier.SHUYUAN,
            "书屋" to LecturematstepTier.SHUYUAN,
            "山房" to LecturematstepTier.SHUYUAN,
            "州学" to LecturematstepTier.FUXUE,
            "郡学" to LecturematstepTier.FUXUE,
            "太学" to LecturematstepTier.GUOZIJIAN,
            "国子学" to LecturematstepTier.GUOZIJIAN,
            "辟雍" to LecturematstepTier.GUOZIJIAN
        )

        // 非标准称谓的低阶归属表：县学品级介于书院与府学之间，不在标准五阶内；
        // 按"归最近低阶"规则定死归书院，注释在此说明依据，Host 不临时推断。
        val LOWER_ATTRIBUTION: Map<String, Int> = mapOf(
            "县学" to LecturematstepTier.SHUYUAN
        )
    }
}

/**
 * 五阶常量与阶名。
 * 为什么阶次从 1 起编：蒙馆为启蒙最低阶，国子监为最高阶，序号大小即品级高低，便于阶间比较。
 */
object LecturematstepTier {
    const val MENGGUAN = 1       // 蒙馆：乡塾启蒙，识字发蒙
    const val SHEXUE = 2         // 社学：乡里教化，童生课业
    const val SHUYUAN = 3        // 书院：藏书讲学，士子研习
    const val FUXUE = 4          // 府学：州府官学，生员肄业
    const val GUOZIJIAN = 5      // 国子监：太学最高学府，贡监就读

    const val MIN_TIER = 1       // 最低阶次边界
    const val MAX_TIER = 5       // 最高阶次边界

    // 阶名对照：序号到标准称谓，落阶结果统一回标准名，不保留别称写法
    fun nameOf(tier: Int): String = when (tier) {
        MENGGUAN -> "蒙馆"
        SHEXUE -> "社学"
        SHUYUAN -> "书院"
        FUXUE -> "府学"
        GUOZIJIAN -> "国子监"
        else -> "未知层级"
    }

    // 位次说法：序号转"第某阶"注记，汉字序次便于史料行文引用
    fun sequenceLabel(tier: Int): String = when (tier) {
        MENGGUAN -> "第一阶"
        SHEXUE -> "第二阶"
        SHUYUAN -> "第三阶"
        FUXUE -> "第四阶"
        GUOZIJIAN -> "第五阶"
        else -> "未分阶"
    }
}

/**
 * 落阶判定错误码。
 * 为什么用码位不用异常：批量梳理史料时，一条称谓讹录不应打断整批；
 * 适用条件：所有非法输入都收束到下列码位，Host 不另抛异常。
 */
object LecturematstepIssue {
    const val OK = 0                  // 称谓与序号口径均通过
    const val EMPTY_NAME = 1         // 称谓空白且未给序号，无从落阶
    const val TIER_NO_OUT_OF_RANGE = 2 // 序号超出 1 至 5 的标准区间
    const val SEATS_NEGATIVE = 3       // 座席规模为负，属讹录
}
