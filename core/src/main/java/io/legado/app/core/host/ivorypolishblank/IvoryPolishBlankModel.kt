package io.legado.app.core.host.ivorypolishblank

/**
 * 六种兜底模型。
 * 口径：空坯料、零壁厚、负坯长、参数全 NaN、极巨、极微六种输入各返回确定对象，
 * 禁止 null、禁止抛异常；兜底后的尺寸一律夹紧在合法区间内。
 */

/** 兜底情形码：与六种边界一一对应，另加混合 NaN 与正常两种状态。 */
enum class IvoryBlankCode(val code: Int, val label: String) {
    OK(0, "参数正常"),
    EMPTY_BLANK(1, "空坯料"),
    ZERO_WALL(2, "零壁厚"),
    NEGATIVE_LENGTH(3, "负坯长"),
    ALL_NAN(4, "参数全 NaN"),
    OVERSIZE(5, "极巨超上限"),
    UNDERSIZE(6, "极微低于下限"),
    MIXED_NAN(7, "部分参数 NaN")
}

/**
 * 兜底阈值与默认坯集中处。
 * Host、Stats、测试回查同一套常量，改口径只改这一处，避免默认尺寸散落各处。
 */
object IvoryBlankLimits {
    /** 合法尺寸上限（毫米）：与形制包口径一致，超此值按极巨夹紧。 */
    const val MAX_DIM: Double = 1000.0
    /** 合法尺寸下限（毫米）：低于此值按极微夹紧到下限。 */
    const val MIN_DIM: Double = 1.0
    /** 空坯料 / 全 NaN 回补默认坯：长 60、宽 40、壁厚 5，为常见小件骨坯尺寸。 */
    const val DEFAULT_LENGTH: Double = 60.0
    const val DEFAULT_WIDTH: Double = 40.0
    const val DEFAULT_WALL: Double = 5.0
}

/**
 * 兜底结果。
 * in* 为原始入参留痕，out* 为夹紧/回补后的可用尺寸；recovered 标记是否经过兜底修正。
 */
data class IvoryBlankResult(
    val status: IvoryBlankCode,
    val inLength: Double,
    val inWidth: Double,
    val inWall: Double,
    val outLength: Double,
    val outWidth: Double,
    val outWall: Double,
    val recovered: Boolean,
    val note: String
) {
    /** 正常件为真；兜底件也带确定尺寸可用，但台账应标注 recovered。 */
    val isValid: Boolean get() = status == IvoryBlankCode.OK

    /** 兜底后三件尺寸的平均值：快速看回补料的整体大小，不替代单件明细。 */
    val outMean: Double
        get() = (outLength + outWidth + outWall) / 3.0

    companion object {
        /** 六种边界情形目录：与题目口径一一对应，供 Stats 遍历归档，不硬编码 switch。 */
        val FALLBACK_CASES: List<IvoryBlankCode> = listOf(
            IvoryBlankCode.EMPTY_BLANK,
            IvoryBlankCode.ZERO_WALL,
            IvoryBlankCode.NEGATIVE_LENGTH,
            IvoryBlankCode.ALL_NAN,
            IvoryBlankCode.OVERSIZE,
            IvoryBlankCode.UNDERSIZE
        )
    }
}

/** 兜底统计快照：各情形件数、兜底回收率、兜底后平均尺寸。 */
data class IvoryBlankSummary(
    val total: Int,
    val recoveredCount: Int,
    val recoverRatio: Double,
    val cleanCount: Int,
    val caseCounts: Map<IvoryBlankCode, Int>,
    val avgOutLength: Double,
    val avgOutWidth: Double,
    val avgOutWall: Double
)
