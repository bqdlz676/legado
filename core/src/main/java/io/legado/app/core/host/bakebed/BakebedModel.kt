package io.legado.app.core.host.bakebed

import kotlin.math.PI

/**
 * 空态兜底模型：六种异常输入各自落到确定对象，字段全部非空、派生量归零。
 *
 * 设计约束：
 * - 本层禁止返回 null、禁止抛异常；任何坏入口都先归一化成安全默认值再标注 case。
 * - 派生量（体积/受热面积/效率）在兜底分支一律为 0，避免坏几何进入批次统计。
 */
data class BakebedModel(
    val diameter: Double,
    val thickness: Double,
    val patternCount: Int,
    val volume: Double,
    val heatedArea: Double,
    val efficiency: Double,
    val caseCode: Int,
    val caseName: String,
    val isFallback: Boolean,
    val note: String
) {

    companion object {
        // case 口径：0 为正常；1..6 对应六种兜底输入。
        const val CASE_OK = 0
        const val CASE_EMPTY = 1
        const val CASE_ZERO_THICKNESS = 2
        const val CASE_NEG_PATTERN = 3
        const val CASE_ALL_NAN = 4
        const val CASE_OVERSIZE = 5
        const val CASE_TINY = 6

        const val MAX_DIAMETER = 500.0
        const val MAX_THICKNESS = 100.0
        const val MAX_PATTERN = 1000
        const val EPS = 1e-9

        /** 按 case 码取名：未知码归为“未分类兜底”，保证展示层永远有文案。 */
        fun caseNameOf(code: Int): String = when (code) {
            CASE_OK -> "正常"
            CASE_EMPTY -> "空饼形"
            CASE_ZERO_THICKNESS -> "零厚度"
            CASE_NEG_PATTERN -> "负模纹数"
            CASE_ALL_NAN -> "参数全 NaN"
            CASE_OVERSIZE -> "极巨越限"
            CASE_TINY -> "极微低于下限"
            else -> "未分类兜底"
        }

        /** 兜底构造：输入归一化为零，派生量归零，标注对应 case。 */
        fun fallback(caseCode: Int, note: String): BakebedModel = BakebedModel(
            diameter = 0.0,
            thickness = 0.0,
            patternCount = 0,
            volume = 0.0,
            heatedArea = 0.0,
            efficiency = 0.0,
            caseCode = caseCode,
            caseName = caseNameOf(caseCode),
            isFallback = true,
            note = note
        )

        /** 正常分支构造：仅在输入全部合法时由 Host 调用。 */
        fun ok(
            diameter: Double,
            thickness: Double,
            patternCount: Int,
            volume: Double,
            heatedArea: Double,
            efficiency: Double
        ): BakebedModel = BakebedModel(
            diameter = diameter,
            thickness = thickness,
            patternCount = patternCount,
            volume = volume,
            heatedArea = heatedArea,
            efficiency = efficiency,
            caseCode = CASE_OK,
            caseName = caseNameOf(CASE_OK),
            isFallback = false,
            note = "ok"
        )

        /** 正常分支的体积折算：πr²h，与饼形口径一致；调用前须保证输入合法。 */
        fun volumeOf(diameter: Double, thickness: Double): Double {
            val radius = diameter / 2.0
            return PI * radius * radius * thickness
        }
    }
}
