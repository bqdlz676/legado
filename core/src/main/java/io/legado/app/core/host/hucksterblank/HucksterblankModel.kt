package io.legado.app.core.host.hucksterblank

/**
 * 空态兜底（市肆口径：六种异常摊面输入各返回确定对象）。
 *
 * 本模块不允许出现 null、不允许抛异常：无论输入多离谱，
 * Host 都返回一份字段齐全的 [BlankReport]，由展示层按 kind 分流。
 */

/** 兜底输入：宽、进深、档位数均按双精度接收，便于覆盖 NaN 与无穷边界。 */
data class BlankInput(
    val width: Double,
    val depth: Double,
    val stalls: Double
)

/**
 * 异常归类。
 * 六种兜底类对应题面口径，NORMAL 表示通过全部异常检查的常规输入。
 */
enum class BlankKind(val code: String, val label: String) {
    /** 空摊面：宽为 0，摊面不存在。 */
    EMPTY_SURFACE("empty_surface", "空摊面"),

    /** 零进深：进深为 0，临街巷皮不构成铺位。 */
    ZERO_DEPTH("zero_depth", "零进深"),

    /** 负档位：档位数为负，与摊位计数语义冲突。 */
    NEGATIVE_STALL("negative_stall", "负档位"),

    /** 参数全 NaN：三项输入全部缺值，无法参与任何几何计算。 */
    ALL_NAN("all_nan", "参数全NaN"),

    /** 极巨：任一指标超过物理规模上界。 */
    OVERSIZE("oversize", "极巨"),

    /** 极微：任一有限正值低于可计量粒度。 */
    TINY("tiny", "极微"),

    /** 常规输入：不命中任何兜底类。 */
    NORMAL("normal", "正常")
}

/**
 * 兜底报告：字段全部非空、数值全部有限。
 * @param kind 归类结果
 * @param normalizedWidth 规整后的宽（NaN→0，无穷→钳制到规模上界）
 * @param normalizedDepth 规整后的进深
 * @param normalizedStalls 规整后的档位数
 * @param note 归类说明，供界面注记，不参与计算
 */
data class BlankReport(
    val kind: BlankKind,
    val normalizedWidth: Double,
    val normalizedDepth: Double,
    val normalizedStalls: Double,
    val note: String
)

/** 单字段异常类型：与兜底大类分开，便于逐字段定位是哪一维喂数出错。 */
enum class FieldIssue(val label: String) {
    OK("正常"),
    NAN("缺值"),
    INFINITE("无穷"),
    OVERSIZE("超界"),
    TINY("极微"),
    NEGATIVE("负值"),
    ZERO("零值")
}

/**
 * 单字段诊断：原始值、规整值与异常类型。
 * 原始值保留在诊断里供回源核对，报告侧只留规整值。
 */
data class FieldReport(
    val field: String,
    val issue: FieldIssue,
    val raw: Double,
    val normalized: Double
)

/** 整份诊断：总体兜底报告加宽/进深/档位三份字段诊断。 */
data class BlankDiagnosis(
    val overall: BlankReport,
    val width: FieldReport,
    val depth: FieldReport,
    val stalls: FieldReport
)
