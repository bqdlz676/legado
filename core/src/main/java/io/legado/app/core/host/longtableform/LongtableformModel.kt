package io.legado.app.core.host.longtableform

/**
 * 案面形制模型（案作工艺注记，纯 JVM，不读系统钟、不做 IO）。
 *
 * 口径：输入案长、案宽、板厚（单位 mm），推台面面积、跨中挠度估算与所需木材体积。
 * 为什么把几何量定为 Double：案长×案宽×板厚在大尺寸下可达十亿立方毫米量级，
 * 整数商会溢出，故体积与挠度一律用 Double 承接；入参原值仍按 Double 保存便于回显。
 * 越界只返回错误码与确定对象，不抛异常；除法前先判分母为零，杜绝除零崩溃。
 */

/** 形制归因：READY 形制正常；NEGATIVE_INPUT 有负值；LENGTH_ZERO 案长为零；
 *  WIDTH_ZERO 案宽为零；THICK_ZERO 板厚为零；OVER_LIMIT 超上限；NAN_INPUT 含 NaN。 */
enum class FormReason {
    READY,
    NEGATIVE_INPUT,
    LENGTH_ZERO,
    WIDTH_ZERO,
    THICK_ZERO,
    OVER_LIMIT,
    NAN_INPUT,
}

/** 收口标记，与归因一一对应，供壳层打点与文案分流。 */
enum class FormMark {
    READY,
    NEGATIVE_INPUT,
    LENGTH_ZERO,
    WIDTH_ZERO,
    THICK_ZERO,
    OVER_LIMIT,
    NAN_INPUT,
}

/** 宿主显式四态：Ready 正常；Degraded 几何合法但挠度超允许限值；
 *  Empty 缺零值；Failed 入参非法（负、NaN、超上限）。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}

/**
 * 形制结论（全部字段非空，禁 null 兜底）。
 *
 * @property reason 形制归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落案面形制。
 * @property lengthMm 案长原值（mm）。
 * @property widthMm 案宽原值（mm）。
 * @property thickMm 板厚原值（mm）。
 * @property areaMm2 台面面积 = 案长 × 案宽（mm²）。
 * @property volumeMm3 需木材体积 = 案长 × 案宽 × 板厚（mm³）。
 * @property momentInertia 截面惯性矩 I = 案宽 × 板厚³ / 12（mm⁴）；板厚为零时记 0。
 * @property deflectionMm 跨中挠度估算值（mm）；惯性矩为零记 0，不做除法。
 * @property deflectionRatio 挠度比 = 挠度 / 案长（百分比），供肉眼判断起拱余量。
 * @property spanThickRatio 跨厚比 = 案长 / 板厚；板厚为零记 0。
 * @property allowableDeflectionMm 传统案面挠度允许限值 = 案长 / 250（mm）。
 * @property withinLimit 估算挠度是否在允许限值内。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val lengthMm: Double,
    val widthMm: Double,
    val thickMm: Double,
    val areaMm2: Double,
    val volumeMm3: Double,
    val momentInertia: Double,
    val deflectionMm: Double,
    val deflectionRatio: Double,
    val spanThickRatio: Double,
    val allowableDeflectionMm: Double,
    val withinLimit: Boolean,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [LongtableformHost]。 */
sealed interface FormEvent {

    /** 按案长、案宽、板厚核算形制；nowMs 仅透传，不取系统时钟。 */
    data class Inspect(
        val lengthMm: Double,
        val widthMm: Double,
        val thickMm: Double,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形制结论（累计统计不清零）。 */
    data object Reset : FormEvent
}
