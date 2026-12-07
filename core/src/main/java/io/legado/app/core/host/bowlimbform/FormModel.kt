package io.legado.app.core.host.bowlimbform

/**
 * 弓臂形制核算的数据契约（form 包）。
 * 口径：只做礼射与器物注记统计，不绑定任何平台类型，纯数值可离线复算。
 */

/**
 * 核算结果码。越界与脏数据一律走错误码，不抛异常，便于上层按码分流落档。
 */
enum class FormCode {
    /** 全部入参合法，数值已出 */
    OK,

    /** 弓臂长越界（短于下限或长于上限） */
    LIMB_OUT_OF_RANGE,

    /** 反曲量非法：非有限数或超出器物可承受区间 */
    REFLEX_INVALID,

    /** 弦长越界：弦过短张不开，弦过长卸力 */
    STRING_OUT_OF_RANGE,

    /** 入参含 NaN，无法参与四则运算 */
    INPUT_NAN,

    /** 入参含正负无穷，物理上不成立 */
    INPUT_INFINITE
}

/**
 * 原始形制输入。
 * @param limbLengthCm 弓臂单侧全长，单位厘米；适用区间见 [FormSpec]
 * @param reflexCm 反曲量，单位厘米；正值为向前反曲，负值为顺直余张
 * @param stringLengthCm 上弦后弦长，单位厘米；决定拉距余量
 */
data class FormInput(
    val limbLengthCm: Double,
    val reflexCm: Double,
    val stringLengthCm: Double
)

/**
 * 核算输出。任何分支都返回完整对象，字段不允许为 null；失败时数值回退为 0.0。
 * @param tensionKgf 估算张力，单位千克力（kgf），礼射口径非工程载荷
 * @param storedEnergyJ 估算蓄能，单位焦耳；由张力与等效拉距乘积折半
 * @param effectiveRangeM 有效射程，单位米；受张力与反曲共同放大，封顶在器物区间内
 * @param code 结果码，见 [FormCode]
 * @param note 人读注记，记录越界原因或核算口径，便于器物台账溯源
 */
data class FormResult(
    val tensionKgf: Double,
    val storedEnergyJ: Double,
    val effectiveRangeM: Double,
    val code: FormCode,
    val note: String
)

/**
 * 形制常量与校验区间。集中放这里是为了：调口径只改一处，散在公式里会到处漂移。
 * 区间取值参考传统角弓与竹木弓的常见器物尺寸，仅作注记统计用，不做鉴定结论。
 */
object FormSpec {

    /** 弓臂长下限（厘米）：短于此视为断弓或残件，不参与张力估算 */
    const val LIMB_MIN_CM = 45.0

    /** 弓臂长上限（厘米）：长于此超出单人弓臂形制，按越界处理 */
    const val LIMB_MAX_CM = 180.0

    /** 反曲量下限（厘米）：允许小幅顺直，再负说明装配失真 */
    const val REFLEX_MIN_CM = -15.0

    /** 反曲量上限（厘米）：反曲过大意味着储能夸张，封顶注记 */
    const val REFLEX_MAX_CM = 50.0

    /** 弦长下限（厘米）：短于弓臂合理余量，视为无弦或错弦 */
    const val STRING_MIN_CM = 30.0

    /** 弦长上限（厘米）：长于此弦松弛贴臂，张力近似归零 */
    const val STRING_MAX_CM = 160.0

    /** 张力换算系数：把弓臂长与几何余量折成千克力，经验量级常数 */
    const val TENSION_K = 0.085

    /** 蓄能折半系数：弹性蓄能近似 1/2·拉力·形变，此处取等效拉距代入 */
    const val ENERGY_K = 0.55

    /** 射程放大系数：张力到有效射程的礼射口径折算，不是弹道学解 */
    const val RANGE_K = 2.2

    /** 射程硬上限（米）：再大的张力也不越过器物注记区间 */
    const val RANGE_MAX_M = 150.0

    /** 射程硬下限（米）：兜底 0，不输出负射程 */
    const val RANGE_MIN_M = 0.0

    /** 弦臂比下限：短于该比值视为弦短绷死，张力公式内夹断 */
    const val RATIO_MIN = 0.4

    /** 弦臂比上限：长于该比值视为弦松卸力，张力公式内夹断 */
    const val RATIO_MAX = 1.2

    /** 反曲归一参照（厘米）：反曲量除以此值得增益系数，口径集中在此 */
    const val REFLEX_DIVISOR = 30.0
}

/**
 * 单字段校验注记。台账回查时按字段列出问题，不必整批重算。
 * @param field 字段名汉文注记
 * @param ok 是否通过区间与有限性校验
 * @param reason 未通过时的原因；通过记空串
 */
data class FormCheck(
    val field: String,
    val ok: Boolean,
    val reason: String
)
