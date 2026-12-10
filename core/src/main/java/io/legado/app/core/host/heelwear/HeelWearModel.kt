package io.legado.app.core.host.heelwear


/**
 * 六种兜底模型：空屐板、零齿高、负屐长、参数全 NaN、极巨、极微六类异常输入，
 * 各返一个确定对象；禁止 null、禁止抛异常。
 * 本件只规约兜底类别、回执码与安全值口径，判定流程在宿主件。
 */

/** 兜底类别：前六类对应规格六种输入，NORMAL 为正常件对照。 */
enum class BlankKind {
    EMPTY_BOARD,     // 空屐板：三参全零，板上无可踏面
    ZERO_TOOTH,      // 零齿高：板长宽正常但齿高为零，退化为平板
    NEGATIVE_LENGTH, // 负屐长：长度为负，录入方向反了
    ALL_NAN,         // 参数全 NaN：三参皆非数字，浮点脏值
    OVERSIZE,        // 极巨：任一参数超上限，料过大
    TINY,            // 极微：任一参数低于下限，料过小
    NORMAL           // 正常件：不触发兜底，原值可采用
}

/** 兜底回执码：FALLBACK 表示已走兜底支路，OK 表示正常通过。 */
enum class BlankCode {
    OK,
    FALLBACK
}

/** 兜底结果：safe* 为钳位后的安全值，note 带类别说明，字段皆非空。 */
data class BlankOutcome(
    val kind: BlankKind,
    val safeLength: Double,
    val safeWidth: Double,
    val safeHeight: Double,
    val code: BlankCode,
    val note: String
)

/** 兜底口径阈值：与形制包同口径，避免两包边界判定打架。 */
object HeelWearSpec {
    const val MIN_DIM = 1.0
    const val MAX_LENGTH = 2000.0
    const val MAX_WIDTH = 800.0
    const val MAX_HEIGHT = 120.0
    /** 安全默认板长：兜底落料时取最小可作长度，不返 0 以免下游再除零。 */
    const val DEFAULT_LENGTH = 200.0
    /** 安全默认板宽：同上，取常用屐宽定值。 */
    const val DEFAULT_WIDTH = 80.0
    /** 安全默认齿高：兜底取低齿定值，保重心稳。 */
    const val DEFAULT_HEIGHT = 20.0
}

/** 类别转中文注记，随回执落工艺档。 */
object BlankNotes {
    fun noteOf(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_BOARD -> "空屐板：三参全零，按安全默认料出样"
        BlankKind.ZERO_TOOTH -> "零齿高：退化为平板，齿体体积不计"
        BlankKind.NEGATIVE_LENGTH -> "负屐长：长度反向，钳回最小可作长度"
        BlankKind.ALL_NAN -> "参数全 NaN：浮点脏值，按安全默认料出样"
        BlankKind.OVERSIZE -> "极巨：参数超上限，钳回上限内安全值"
        BlankKind.TINY -> "极微：参数低于下限，钳回下限内安全值"
        BlankKind.NORMAL -> "参数正常，原值可采用"
    }
}

/** 纯校验工具：判断一组浮点是否全为 NaN；不抛异常。 */
object BlankFinite {
    fun allNaN(length: Double, width: Double, height: Double): Boolean {
        return length.isNaN() && width.isNaN() && height.isNaN()
    }

    fun anyNonFinite(length: Double, width: Double, height: Double): Boolean {
        return !length.isFinite() || !width.isFinite() || !height.isFinite()
    }
}

/** 兜底类别汇总：六类异常加正常对照，顺序即报告落档顺序，供自检逐项核对不漏类。 */
object BlankCatalog {

    /** 全部兜底类别：前六类为规格要求的异常支路，NORMAL 为正常对照。 */
    fun allKinds(): List<BlankKind> = listOf(
        BlankKind.EMPTY_BOARD,
        BlankKind.ZERO_TOOTH,
        BlankKind.NEGATIVE_LENGTH,
        BlankKind.ALL_NAN,
        BlankKind.OVERSIZE,
        BlankKind.TINY,
        BlankKind.NORMAL
    )

    /** 异常兜底类：不含正常对照，命中率统计只数这六类。 */
    fun fallbackKinds(): List<BlankKind> = allKinds().filter { it != BlankKind.NORMAL }
}

/** 兜底结果摘要：只带类别与注记，不带安全值，供上层列表轻量展示。 */
data class BlankSummary(
    val kind: BlankKind,
    val code: BlankCode,
    val note: String
)

/** 类别阈值口径：逐类写明判定边界，供验收回源核对，不参与运行时判定。预留，尚未接线：当前主源与测试均未调用 describes。 */
object KindThreshold {

    /** 六类异常加正常对照，各类配一句边界说明。 */
    fun describes(): List<Pair<BlankKind, String>> = listOf(
        BlankKind.EMPTY_BOARD to "三参全零，板上无可踏面",
        BlankKind.ZERO_TOOTH to "板长宽为正而齿高为零，退化为平板",
        BlankKind.NEGATIVE_LENGTH to "任一尺寸为负，录入方向反向",
        BlankKind.ALL_NAN to "三参皆 NaN，浮点脏值",
        BlankKind.OVERSIZE to "任一参数超上限，料过大",
        BlankKind.TINY to "任一参数低于下限，料过小",
        BlankKind.NORMAL to "三参皆在有效区间"
    )
}

/** 批量解析报告：逐条回执与兜底总数打包，供上层一次性落档。 */
data class BatchReport(
    val outcomes: List<BlankOutcome>,
    val fallbackCount: Int,
    val normalCount: Int
)
