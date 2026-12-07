package io.legado.app.core.host.courierform

/**
 * 驿程模型：把一条驿路拆成“站名序列”与“站间里程序列”两张并列的表。
 * 为什么不把里程挂在站点上：驿路是链式结构，n 个站对应 n-1 段边，
 * 边数与站数天然差一；并列两张表可以让首末站都不带出边语义，求和只取边表。
 */

/**
 * 一条驿路输入：stops 为途经站名，gaps 为相邻两站之间的里程（里）。
 * 适用条件：gaps 的长度必须等于 stops 长度减一；结构不符由 Host 判 MISMATCH。
 */
data class FormRoute(
    val stops: List<String>,
    val gaps: List<Double>
)

/**
 * 驿程错误码；按规约越界一律回错误码，不抛异常。
 * 取值顺序即 Host 的校验短路顺序：先结构后数值，最后名称合法性。
 * description 给上层一句可读原因，避免把错误码裸抛给界面。
 */
enum class FormErrorCode(
    val description: String
) {
    OK("校验通过"),
    EMPTY("节点序列为空"),
    SINGLE_STOP("仅一站无相邻边"),
    MISMATCH("边数与站数不匹配"),
    BLANK_LABEL("站名存在空白"),
    NEGATIVE_MILES("里程为负"),
    NON_FINITE_MILES("里程为 NaN 或无穷")
}

/**
 * 单段边记录：index 为边序号，fromLabel/toLabel 为两端站名，
 * share 为该段占总程的比例（0 到 1）。供明细回查与分段着色使用。
 */
data class GapRecord(
    val index: Int,
    val fromLabel: String,
    val toLabel: String,
    val miles: Double,
    val share: Double
)

/** 结构校验边界常量集中放置，Host 与测试共用同一套口径。 */
object FormLimits {
    /** 单条边里程上限（里）：超过视为录入异常，交由 Host 之外的业务层复核。 */
    const val MAX_GAP_MILES = 100000.0
    /** 站名允许的最大字符长度，超长不阻断计算，仅作提示位保留。 */
    const val MAX_LABEL_LENGTH = 32
}

/**
 * 驿程一阶汇总结果。
 * 即使 code 非 OK，数值字段也给出确定兜底值：总程、站距、间隙全部置 0，
 * 节点表原样保留以便回查；调用方永远拿到非空对象，不做 null 解引用。
 */
data class CourierFormResult(
    val code: FormErrorCode,
    val totalMiles: Double,
    val gapCount: Int,
    val avgGap: Double,
    val maxGap: Double,
    val minGap: Double,
    val stops: List<String>,
    val gaps: List<Double>
) {
    /** 校验是否通过；只有 OK 时数值字段才可作为业务依据。 */
    val isOk: Boolean
        get() = code == FormErrorCode.OK
}
