package io.legado.app.core.host.warpcheckblank

/**
 * 案面兜底模型（案作工艺注记，纯 JVM，不读系统钟、不做 IO）。
 *
 * 口径：六种异常输入各返回一个确定对象——空案面、零板厚、负案长、参数全 NaN、
 * 极巨（超上限）、极微（低于下限）。任何兜底都不返回 null、不抛异常，
 * 并给出一套确定的默认尺寸供壳层先渲染占位，待录入修正后再重算。
 * 为什么兜底值写死常量：默认尺寸必须两次探测完全一致，不能随输入漂移，
 * 否则占位画面会跳变；常量取常案 1200×600×25 mm。
 */

/** 兜底归因：READY 正常；EMPTY_SURFACE 空案面；ZERO_THICK 零板厚；
 *  NEGATIVE_LENGTH 负案长；ALL_NAN 参数全 NaN；OVERSIZE 极巨；TINY 极微。 */
enum class BlankReason {
    READY,
    EMPTY_SURFACE,
    ZERO_THICK,
    NEGATIVE_LENGTH,
    ALL_NAN,
    OVERSIZE,
    TINY,
}

/** 收口标记，与归因一一对应。 */
enum class BlankMark {
    READY,
    EMPTY_SURFACE,
    ZERO_THICK,
    NEGATIVE_LENGTH,
    ALL_NAN,
    OVERSIZE,
    TINY,
}

/** 宿主显式三态：Ready 正常；Blank 已兜底；Empty 未探测。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Blank : BlankStage

    data object Empty : BlankStage
}

/**
 * 兜底结论（全部字段非空，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 输入是否正常收口；兜底态恒为 false。
 * @property recovered 是否已兜回确定对象；兜底态恒为 true（对象确定，只是不可算）。
 * @property lengthIn 案长原值。
 * @property widthIn 案宽原值。
 * @property thickIn 板厚原值。
 * @property fallbackLengthMm 兜底案长（mm）。
 * @property fallbackWidthMm 兜底案宽（mm）。
 * @property fallbackThickMm 兜底板厚（mm）。
 * @property safeDefaults 是否套用兜底默认值。
 * @property caseLabel 兜底情形中文标注，供界面直显。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val recovered: Boolean,
    val lengthIn: Double,
    val widthIn: Double,
    val thickIn: Double,
    val fallbackLengthMm: Double,
    val fallbackWidthMm: Double,
    val fallbackThickMm: Double,
    val safeDefaults: Boolean,
    val caseLabel: String,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [WarpcheckblankHost]。 */
sealed interface BlankEvent {

    /** 探测案面三围；nowMs 仅透传，不取系统时钟。 */
    data class Probe(
        val lengthMm: Double,
        val widthMm: Double,
        val thickMm: Double,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}
