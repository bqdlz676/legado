package io.legado.app.core.host.bamboohateform

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 笠面形制（bamboohateform）数据模型。
 * 本模块只做工藝注記式的几何推算：把斗笠近似成正圆锥面，
 * 由笠径、笠高、竹骨数推算弧面积、篾料总长与遮蔽半径，
 * 不依赖任何平台类型，便于在纯 JVM 单测里逐值核对。
 */

/** 输入：笠径（cm，正圆锥底面直径）、笠高（cm，锥顶到檐口垂直高度）、竹骨数（放射纵骨根数）。 */
data class FormInput(
    val diameter: Double,
    val height: Double,
    val ribs: Int
)

/** 输出：推算结果；非法入参时 ok=false，errorCode 给出定位，数值字段退回 0.0 / 0，不抛异常。 */
data class FormResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val diameter: Double,
    val height: Double,
    val ribs: Int,
    val slantLength: Double,
    val arcArea: Double,
    val stripLength: Double,
    val shieldRadius: Double
)

/** 形制常量与错误码集中在此，Host 与 Stats 共用，避免阈值散落两处后改漏。 */
object FormLimits {
    // 笠径合理区间（cm）：低于此值不成笠，高于此值已超出头戴斗笠的常规尺度。
    const val DIAMETER_MIN: Double = 10.0
    const val DIAMETER_MAX: Double = 200.0

    // 笠高合理区间（cm）：过矮贴顶不蔽日，过高则成尖锥不切实用。
    const val HEIGHT_MIN: Double = 2.0
    const val HEIGHT_MAX: Double = 60.0

    // 竹骨数合理区间：少于四根撑不起锥面，多于六十四根篾条拥挤且无必要。
    const val RIBS_MIN: Int = 4
    const val RIBS_MAX: Int = 64

    // 横篾环圈道数：沿锥面由尖到檐均分的横向编篾道数，用于估算横篾用料。
    const val WEAVE_RINGS: Int = 12

    // 错误码：0 合法；1 笠径非有限值；2 笠径越界；3 笠高非法；4 竹骨数非法。
    const val CODE_OK: Int = 0
    const val CODE_DIAMETER_NOT_FINITE: Int = 1
    const val CODE_DIAMETER_OUT_OF_RANGE: Int = 2
    const val CODE_HEIGHT_INVALID: Int = 3
    const val CODE_RIBS_INVALID: Int = 4
}

/** 笠面大小档：按笠径分大/中/小三档，供编排与下料分组使用。 */
enum class FormSizeClass(val label: String) {
    LARGE("大笠"),
    MEDIUM("中笠"),
    SMALL("小笠");

    companion object {
        /** 大笠笠径下限（cm）：≥60cm 归大笠。 */
        const val LARGE_MIN_DIAMETER: Double = 60.0

        /** 中笠笠径下限（cm）：30–60cm 归中笠，低于 30cm 归小笠。 */
        const val MEDIUM_MIN_DIAMETER: Double = 30.0

        /** 按笠径落档：≥60cm 为大笠，30–60cm 为中笠，低于 30cm 为小笠；区间外由 Host 先挡。 */
        fun byDiameter(diameter: Double): FormSizeClass {
            return when {
                diameter >= LARGE_MIN_DIAMETER -> LARGE
                diameter >= MEDIUM_MIN_DIAMETER -> MEDIUM
                else -> SMALL
            }
        }
    }
}

/** 两笠对照结论：面积差、用料差与胜者标识，供榜单并列时二次比较。 */
data class FormComparison(
    val firstId: String,
    val secondId: String,
    val areaGap: Double,
    val stripGap: Double,
    val winnerId: String
)

/** 几何推算的纯函数集合：Host 调用，Stats 不直接碰，保证算法只有一处实现。 */
object FormGeometry {

    /** 锥面母线长（锥顶到檐口任一骨梢的斜长）：勾股定理 sqrt(r²+h²)，r 为檐口半径。 */
    fun slantLength(radius: Double, height: Double): Double {
        return sqrt(radius * radius + height * height)
    }

    /** 圆锥侧面积（笠面弧面积）：π·r·l，l 为母线长；斗笠顶面可当作无底面的锥面折算。 */
    fun arcArea(radius: Double, slant: Double): Double {
        return PI * radius * slant
    }

    /**
     * 需竹篾总长：纵骨 + 横篾两段。
     * 纵骨＝根数 × 母线长；横篾按 WEAVE_RINGS 道环圈估算，环圈半径自尖向檐线性增大，
     * 各道周长平均为整檐周长的一半，故横篾总长 ≈ 道数 × π·r（线性均值折半）。
     * 这里只做用料量级注记，不等同于下料单；乘法路径上不做除法，天然规避除零。
     */
    fun stripLength(ribs: Int, slant: Double, radius: Double, rings: Int): Double {
        val longitudinal = ribs * slant
        val ringAverageRadius = radius / 2.0
        val transverse = rings * 2.0 * PI * ringAverageRadius
        return longitudinal + transverse
    }
}
