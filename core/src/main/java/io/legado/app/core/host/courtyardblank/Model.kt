package io.legado.app.core.host.courtyardblank

/**
 * 六种兜底（courtyardblank）模型层。
 * 覆盖空围墙、零墙厚、负楼数、参数全 NaN、极巨、极微六类非法输入；
 * 每类都返回确定对象，禁止 null、禁止抛异常。口径常量与结果形状集中在此。
 */

/** 兜底案例枚举：六种非法态加正常态。 */
enum class BlankCase(val label: String) {
    /** 正常输入，未触发兜底。 */
    NORMAL("正常"),

    /** 空围墙：墙长为 0，围不出轮廓。 */
    EMPTY_WALL("空围墙"),

    /** 零墙厚：墙厚为 0，墙身不成立。 */
    ZERO_THICKNESS("零墙厚"),

    /** 负楼数：角楼数为负。 */
    NEGATIVE_TOWERS("负楼数"),

    /** 参数全 NaN：入参不是有限数值。 */
    ALL_NAN("参数全 NaN"),

    /** 极巨：任一参数超过上限。 */
    EXTREME_HUGE("极巨"),

    /** 极微：任一参数低于下限但为正。 */
    EXTREME_TINY("极微");
}

/** 兜底口径常量：上下限与默认回退值。 */
object BlankSpec {
    /** 墙长下限（米）。 */
    const val LENGTH_MIN = 0.5
    /** 墙长上限（米）。 */
    const val LENGTH_MAX = 500.0
    /** 墙厚下限（米）。 */
    const val THICK_MIN = 0.05
    /** 墙厚上限（米）。 */
    const val THICK_MAX = 20.0
    /** 角楼数下限。 */
    const val TOWER_MIN = 0
    /** 角楼数上限。 */
    const val TOWER_MAX = 8

    /** 兜底默认墙长（米）：取常见小围屋尺寸。 */
    const val DEFAULT_LENGTH = 10.0
    /** 兜底默认墙厚（米）。 */
    const val DEFAULT_THICKNESS = 0.3
    /** 兜底默认角楼数。 */
    const val DEFAULT_TOWERS = 4
}

/** 兜底处理错误码；0 表示正常或已安全兜底。 */
object BlankCode {
    /** 正常或兜底完成。 */
    const val OK = 0
    /** 输入触发了非法案例，已按口径回退。 */
    const val FALLBACK_APPLIED = 1
}

/** 兜底输入：楼数用 Double 承载，以便接收 NaN 与小数录入。 */
data class BlankInput(
    val length: Double,
    val thickness: Double,
    val towers: Double,
)

/** 兜底结果：案例标记、归一化后的安全值与处理说明；字段永不为 null。 */
data class BlankResult(
    val case: BlankCase,
    val length: Double,
    val thickness: Double,
    val towers: Int,
    /** 是否发生过数值钳制或回退。 */
    val clamped: Boolean,
    val code: Int,
    val reason: String,
)

/** 单字段审计：字段名、原始值、是否越界、归一化后的值，供回查钳制轨迹。 */
data class FieldAudit(
    val field: String,
    val raw: String,
    val outOfRange: Boolean,
    val normalized: String,
)

/** 一批兜底输入的审计汇总：分案例计数与字段越界清单。 */
data class BatchAudit(
    val total: Int,
    val fallbackCount: Int,
    val audits: List<FieldAudit>,
)
