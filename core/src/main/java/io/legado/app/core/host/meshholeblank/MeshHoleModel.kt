package io.legado.app.core.host.meshholeblank

import kotlin.math.abs

/**
 * 兜底入参：直径/深度毫米、目数每英寸孔数。
 * 适用条件：六种异常输入的确定性兜底注记；任何异常都回落确定对象，禁止 null 与抛异常。
 */
data class MeshHoleInput(
    val diameterMm: Double,
    val depthMm: Double,
    val meshPerInch: Double
) {
    /** 是否全 NaN：三参均为 NaN 才归入全缺类，单参 NaN 走各自兜底。 */
    fun allNaN(): Boolean =
        diameterMm.isNaN() && depthMm.isNaN() && meshPerInch.isNaN()

    /** 是否含无穷值：极巨/极微之外的 Inf 一并归入越界兜底。 */
    fun hasInfinite(): Boolean =
        !diameterMm.isFinite() || !depthMm.isFinite() || !meshPerInch.isFinite()

    /** 入参等值：供幂等复核复用。 */
    fun sameAs(other: MeshHoleInput, tolerance: Double = 1e-9): Boolean =
        abs(diameterMm - other.diameterMm) <= tolerance &&
            abs(depthMm - other.depthMm) <= tolerance &&
            abs(meshPerInch - other.meshPerInch) <= tolerance
}

/** 六类兜底情形：枚举顺序即兜底分类优先级，命中先者先归。 */
enum class MeshHoleKind(val label: String, val reason: String) {
    NORMAL("正常", "参数在容许区间内"),
    EMPTY_FRAME("空筛框", "直径深度同时为零，筛框未成型"),
    ZERO_MESH("零目数", "目数为零，筛面无孔"),
    NEGATIVE_DIAMETER("负筛径", "直径为负，几何不成立"),
    ALL_NAN("全缺数值", "三参均为 NaN，参数整体缺失"),
    OVER_LIMIT("超上限", "任一参数超过工艺上限"),
    UNDER_LIMIT("低于下限", "任一正参数低于工艺下限")
}

/** 兜底常量：与筛框形制口径对齐，上限下限集中声明便于复核。 */
object MeshHoleSpec {
    const val DIAMETER_MIN_MM = 60.0
    const val DIAMETER_MAX_MM = 1200.0
    const val DEPTH_MIN_MM = 15.0
    const val DEPTH_MAX_MM = 160.0
    const val MESH_MIN = 4.0
    const val MESH_MAX = 200.0
    const val FALLBACK_DIAMETER_MM = 300.0
    const val FALLBACK_DEPTH_MM = 45.0
    const val FALLBACK_MESH = 24.0
}

/** 字段修补标记：记录哪些字段被兜底值替换，便于追溯参数来源。 */
data class PatchFlags(
    val diameterPatched: Boolean,
    val depthPatched: Boolean,
    val meshPatched: Boolean
) {
    /** 修补字段计数：供统计层汇总兜底介入次数。 */
    val patchedCount: Int
        get() = listOf(diameterPatched, depthPatched, meshPatched).count { it }
}

/** 兜底结果：原始入参、归类、规范化值与修补标记并存，对象永不为 null。 */
data class MeshHoleResult(
    val input: MeshHoleInput,
    val kind: MeshHoleKind,
    val normalizedDiameterMm: Double,
    val normalizedDepthMm: Double,
    val normalizedMesh: Double,
    val patches: PatchFlags
) {
    /** 是否兜底介入：非 NORMAL 即视为走了兜底分支。 */
    val isPatched: Boolean get() = kind != MeshHoleKind.NORMAL

    /** 规范化筛面面积：兜底直径参与估算；直径非正时回落零值。 */
    val areaMm2: Double
        get() {
            if (normalizedDiameterMm <= 0.0) return 0.0
            val radius = normalizedDiameterMm / 2.0
            return kotlin.math.PI * radius * radius
        }
}
