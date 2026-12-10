package io.legado.app.core.host.frayedgeblank

/**
 * 六种兜底工况的识别结果。无论入参多坏，Host 都返回本对象，禁止 null、禁止抛异常。
 * [recovered] 为 true 表示已把坏值纠正到安全默认值；纠正后的数值见三个字段。
 */
data class FrayEdgeBlankResult(
    val caseKey: String,
    val caseLabel: String,
    val recovered: Boolean,
    val diameterCm: Double,
    val thicknessCm: Double,
    val ropeDiameterCm: Double,
    val note: String,
    val errorCode: Int
) {
    companion object {
        // 六种兜底工况键名；外加 NORMAL 表示入参正常。
        const val CASE_EMPTY = "EMPTY"                       // 空蒲团：整条记录缺失
        const val CASE_ZERO_THICKNESS = "ZERO_THICKNESS"     // 零厚度：坐面压不成层
        const val CASE_NEGATIVE_DIAMETER = "NEGATIVE_DIAMETER" // 负直径：方位反向
        const val CASE_ALL_NAN = "ALL_NAN"                   // 参数全 NaN：计算失稳
        const val CASE_HUGE = "HUGE"                         // 极巨：超上限
        const val CASE_TINY = "TINY"                         // 极微：低于下限
        const val CASE_NORMAL = "NORMAL"                     // 正常入参

        const val CODE_OK = 0
        const val CODE_RECOVERED = 1

        // 安全默认值：坏值无法反推工艺时，回到常规手作蒲团尺寸。
        const val DEFAULT_DIAMETER = 30.0
        const val DEFAULT_THICKNESS = 5.0
        const val DEFAULT_ROPE = 0.8

        // 可成型区间（厘米）：与形制模块口径对齐，越界即触发兜底。
        const val DIAMETER_MIN = 1.0
        const val DIAMETER_MAX = 200.0
        const val THICKNESS_MIN = 0.5
        const val THICKNESS_MAX = 30.0
        const val ROPE_MIN = 0.05
        const val ROPE_MAX = 3.0
    }
}
