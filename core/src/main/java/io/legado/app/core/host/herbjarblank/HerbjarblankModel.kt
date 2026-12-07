package io.legado.app.core.host.herbjarblank

// 六种兜底：空圃畦、零株距、负畦宽、参数全 NaN、极巨超上限、极微低于下限。
// 本包只做种植层异常输入的安全回落，不作任何医学建议；每种输入都返回确定对象，禁止 null、禁止抛异常。

/** 六类兜底情形：code 与情形一一对应，label 为中文说明。 */
enum class BlankKind(val code: Int, val label: String) {
    EMPTY_BED(1, "空圃畦"),
    ZERO_SPACING(2, "零株距"),
    NEGATIVE_WIDTH(3, "负畦宽"),
    ALL_NAN(4, "参数全 NaN"),
    OVERSIZE(5, "极巨超上限"),
    UNDERSIZE(6, "极微低于下限"),
}

/** 兜底误差码：与六类情形对齐，便于上层按码分流。 */
object BlankErr {
    const val OK = 0
    const val ERR_EMPTY = 1
    const val ERR_ZERO = 2
    const val ERR_NEGATIVE = 3
    const val ERR_NAN = 4
    const val ERR_OVER = 5
    const val ERR_UNDER = 6
}

/** 尺寸上限（米）：超过即按极巨兜底。 */
const val BLANK_MAX = 100000.0

/** 尺寸下限（米）：低于即按极微兜底。 */
const val BLANK_MIN = 1e-6

/** 兜底规格：上下限可注入，默认值与包内常量一致。 */
data class BlankSpec(
    val maxDim: Double = BLANK_MAX,
    val minDim: Double = BLANK_MIN,
)

/** 兜底问题记录：kind 标明情形，code 对齐 BlankErr，detail 为人读说明。 */
data class BlankIssue(
    val kind: BlankKind,
    val code: Int,
    val detail: String,
)

/** 六类情形目录：固定顺序排列，统计与展示统一取这里，避免手抄列表漂移。 */
object BlankCatalog {
    val ordered: List<BlankKind> = listOf(
        BlankKind.EMPTY_BED,
        BlankKind.ZERO_SPACING,
        BlankKind.NEGATIVE_WIDTH,
        BlankKind.ALL_NAN,
        BlankKind.OVERSIZE,
        BlankKind.UNDERSIZE,
    )
}

/**
 * 兜底结果：recovered 表示是否已把危险参数回落为安全值；
 * safePlantCount / safeUtilization 恒为确定零值，rawSnapshot 保留原始参数供复核。
 */
data class BlankFallback(
    val kind: BlankKind,
    val recovered: Boolean,
    val errorCode: Int,
    val message: String,
    val safePlantCount: Long,
    val safeUtilization: Double,
    val rawSnapshot: List<Double>,
) {
    companion object {
        /** 空态工厂：未识别到具体情形时使用，字段全部确定。 */
        fun unknown(raw: List<Double>): BlankFallback = BlankFallback(
            kind = BlankKind.EMPTY_BED,
            recovered = false,
            errorCode = BlankErr.ERR_EMPTY,
            message = "未识别的兜底情形",
            safePlantCount = 0L,
            safeUtilization = 0.0,
            rawSnapshot = raw,
        )
    }
}

/** 单类情形汇总：情形、条数与占比，供上层按类展示兜底分布。 */
data class BlankSummary(
    val kind: BlankKind,
    val count: Int,
    val ratio: Double,
)

/** 宿主动作 sealed：上层把兜底意图封装成动作，宿主只消费动作并回结果。 */
sealed class BlankAction {
    /** 解析一组原始参数。 */
    data class Resolve(val raw: List<Double>) : BlankAction()

    /** 批量解析参数列表。 */
    data class ResolveAll(val rows: List<List<Double>>) : BlankAction()

    /** 重置到空态：无参 data object，不带括号。 */
    data object Reset : BlankAction()
}
