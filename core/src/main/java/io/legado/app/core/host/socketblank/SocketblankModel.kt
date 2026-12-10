package io.legado.app.core.host.socketblank

/**
 * 六种兜底情形的模型。
 *
 * 口径：空烛台、零座盘径、负立杆高、参数全 NaN、极巨、极微六种坏输入，
 * 各自返回确定对象；不允许 null、不允许抛异常，缺省字段给标准小烛台默认值。
 *
 * 适用条件：台账录入、接口对接等脏数据入口；兜底对象只保证字段可用，
 * 不代表形制推算有效，后续环节仍须按 kind 分流。
 */

/** 六种兜底情形标识。 */
enum class BlankKind(val label: String) {
    /** 空烛台：整记录为空，无任何尺寸。 */
    EMPTY("空烛台"),

    /** 座盘径为零，底盘无实体。 */
    ZERO_BASE("零座盘径"),

    /** 立杆高为负，杆身方向非法。 */
    NEGATIVE_SHAFT("负立杆高"),

    /** 参数全为 NaN，无法参与算术。 */
    ALL_NAN("参数全NaN"),

    /** 尺寸超上限，极巨件。 */
    HUGE("极巨"),

    /** 尺寸低于下限，极微件。 */
    TINY("极微"),

    /** 内部标记：resolve 收到正常尺寸，不属于六类兜底。 */
    NORMAL("正常")
}

/**
 * 兜底理由的固定文案。
 * 为什么文案集中存放：六类兜底的提示语要在台账、接口、界面三处一致，
 * 散落在工厂方法里容易改漏；这里作为唯一文案口径。
 */
object BlankReason {
    /** 空烛台记录的兜底理由。 */
    const val EMPTY = "空烛台记录，按标准小烛台缺省尺寸兜底"

    /** 零底盘的兜底理由。 */
    const val ZERO_BASE = "座盘径为零，底盘无实体，按缺省底盘径兜底"

    /** 负杆高的兜底理由。 */
    const val NEGATIVE_SHAFT = "立杆高为负，方向非法，按缺省杆高兜底"

    /** 全 NaN 的兜底理由。 */
    const val ALL_NAN = "参数全为 NaN，无法推算，按缺省尺寸兜底"

    /** 极巨件的兜底理由。 */
    const val HUGE = "尺寸超出上限，极巨件，按缺省尺寸兜底"

    /** 极微件的兜底理由。 */
    const val TINY = "尺寸低于下限，极微件，按缺省尺寸兜底"

    /** 正常尺寸的说明文字。 */
    const val NORMAL = "尺寸正常，未触发兜底"
}

/**
 * 兜底后的确定对象。
 *
 * recovered 表示是否由坏输入兜底而来：true 为六类兜底之一，
 * false 表示 resolve 收到的是正常尺寸；原始坏值不丢弃，留在 raw 字段便于回源。
 */
data class BlankFallback(
    /** 命中的兜底情形；正常输入记 NORMAL。 */
    val kind: BlankKind,
    /** 是否兜底恢复；正常输入为 false。 */
    val recovered: Boolean,
    /** 兜底后可用的座盘径（毫米）。 */
    val baseD: Double,
    /** 兜底后可用的立杆高（毫米）。 */
    val shaftH: Double,
    /** 兜底后可用的烛插座径（毫米）。 */
    val socketD: Double,
    /** 原始坏值留痕，逗号分隔；正常输入留空串。 */
    val raw: String,
    /** 兜底理由说明。 */
    val message: String
) {
    /** 是否属于六类坏输入；正常件为 false。 */
    val isBadInput: Boolean
        get() = recovered
}

/** 兜底判定用到的上下限与容差；与形制、分阶两包口径对齐，避免各包各设一套边界。 */
object BlankLimit {
    /** 座盘径上限，超此值判极巨。 */
    const val BASE_MAX = 500.0

    /** 立杆高上限，超此值判极巨。 */
    const val SHAFT_MAX = 800.0

    /** 插座径上限，超此值判极巨。 */
    const val SOCKET_MAX = 120.0

    /** 极微下限：正尺寸低于此值判极微。 */
    const val TINY_MIN = 1.0e-3

    /** 数值容差：贴零按零处理。 */
    const val EPS = 1.0e-6
}

/** 标准小烛台缺省尺寸：六类兜底统一回落到这组值，保证下游拿到可用几何量。 */
object BlankDefault {
    /** 缺省座盘径（毫米）。 */
    const val BASE = 40.0

    /** 缺省立杆高（毫米）。 */
    const val SHAFT = 120.0

    /** 缺省烛插座径（毫米）。 */
    const val SOCKET = 12.0
}
