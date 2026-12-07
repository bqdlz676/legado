package io.legado.app.core.host.paibanblank

/**
 * 空态兜底（拍板层）模型层。
 * 口径：空舞姿 / 零袖长 / 负步距 / 全 NaN / 极巨 / 极微 六种输入，
 * 各返回确定对象，不允许 null、不允许崩溃。本层定枚举、回落默认值与结果结构。
 */

/** 六种空态类别：code 与类别一一绑定，统计层按类别分桶。 */
enum class PaibanBlankKind(val label: String, val code: Int) {
    /** 空舞姿：姿态数据整体缺失，三项全部回落默认值。 */
    EMPTY_POSE("空舞姿", 101),

    /** 零袖长：袖长为 0，按默认袖长兜底。 */
    ZERO_SLEEVE("零袖长", 102),

    /** 负步距：步距为负，步距回落 0。 */
    NEGATIVE_STEP("负步距", 103),

    /** 全 NaN：三项均为缺失值，整体回落默认值。 */
    ALL_NAN("全NaN", 104),

    /** 极巨：单项超过极巨阈值，夹取到上限。 */
    HUGE("极巨", 105),

    /** 极微：非零但小于极微阈值，按 0 处理。 */
    TINY("极微", 106);

    companion object {
        /** 按 code 反查；未知 code 返回 null，由 Host 决定兜底。 */
        fun byCode(code: Int): PaibanBlankKind? = entries.firstOrNull { it.code == code }
    }
}

/** 兜底结果：归一化后的三项实数 + 命中类别 + 是否完成回落修复。 */
data class PaibanBlankOutcome(
    val kind: PaibanBlankKind,
    val sleeveLen: Double,
    val tiltDeg: Double,
    val step: Double,
    val code: Int,
    val message: String,
    val recovered: Boolean
) {
    /** 是否为有效输入：只有未命中任何空态类别才记有效。 */
    val ok: Boolean get() = code == PaibanBlankCode.OK
}

/** 错误码表：0 为有效，其余与 [PaibanBlankKind] 对齐。 */
object PaibanBlankCode {
    /** 有效输入，未触发兜底。 */
    const val OK = 0
}

/** 单条兜底报告行：记录命中类别、归一化三项与是否修复，便于留痕排查。 */
data class PaibanBlankReport(
    val kind: PaibanBlankKind,
    val code: Int,
    val recovered: Boolean,
    val normalized: Triple<Double, Double, Double>
) {
    /** 报告是否对应有效输入。 */
    val ok: Boolean get() = code == PaibanBlankCode.OK
}

/** 空态判定谓词表：Host 路由与外部预检共用同一套判定口径。 */
object PaibanBlankPredicates {
    /** 三项是否全部缺失。 */
    fun allNaN(s: Double, t: Double, step: Double): Boolean =
        s.isNaN() && t.isNaN() && step.isNaN()

    /** 是否存在极巨值（NaN 不计入极巨）。 */
    fun anyHuge(s: Double, t: Double, step: Double): Boolean =
        listOf(s, t, step).any { !it.isNaN() && kotlin.math.abs(it) > PaibanBlankDefaults.EXTREME }

    /** 步距是否为负。 */
    fun negativeStep(step: Double): Boolean = step < 0.0

    /** 袖长是否为零。 */
    fun zeroSleeve(sleeveLen: Double): Boolean = sleeveLen == 0.0

    /** 是否存在极微非零值。 */
    fun anyTiny(s: Double, t: Double, step: Double): Boolean =
        listOf(s, t, step).any { !it.isNaN() && it != 0.0 && kotlin.math.abs(it) < PaibanBlankDefaults.TINY }
}

/** 兜底默认值与阈值：单点维护，改口径只动这里。 */
object PaibanBlankDefaults {
    /** 默认袖长（厘米）。 */
    const val SLEEVE = 120.0

    /** 默认倾角（度）。 */
    const val TILT = 0.0

    /** 默认步距（厘米）。 */
    const val STEP = 30.0

    /** 极巨阈值：绝对值超过即按极巨处理。 */
    const val EXTREME = 1.0E9

    /** 极巨夹取上限（厘米 / 度）。 */
    const val CLAMP_MAX = 5000.0

    /** 极微阈值：绝对值小于此值且非零即按极微处理。 */
    const val TINY = 1.0E-9
}
