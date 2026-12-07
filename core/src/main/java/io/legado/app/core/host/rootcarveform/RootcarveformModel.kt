package io.legado.app.core.host.rootcarveform

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * 根材形制输入：根径、根长、节瘤数。
 * 为什么径长用 Double：根材实勘带皮厚与弯曲误差，浮点更贴近量测现场；
 * 节瘤是可数对象，单独用 Int，避免把"几颗瘤"当小数折算。
 */
data class RootcarveformInput(
    val rootDiameterMm: Double,
    val rootLengthMm: Double,
    val knotCount: Int
)

/**
 * 材积等级：按可用雕面面积分档，供排单时先分件再分工。
 * 阈值取常用根雕件尺寸折算；档位只做内部归组，不对外承诺尺寸规格。
 */
enum class RootcarveformGrade(val label: String, val minAreaMm2: Double) {
    SMALL("小件", 0.0),
    MIDDLE("中件", 1500.0),
    LARGE("大件", 6000.0)
}

/** 根材纵向分段：上段、中段、根兜；段是否可用取决于瘤密与位置。 */
data class RootcarveformSegment(
    val name: String,
    val lengthMm: Double,
    val usable: Boolean
)

/**
 * 形制分析结果。code=0 为有效，其余为错误码；
 * 调用方按错误码分流，禁止靠抛异常表达越界，这样批量跑料时单根脏数据不会炸掉整批。
 * 扩展字段给默认值，旧调用方不被迫一次性补齐全部口径。
 */
data class RootcarveformResult(
    val code: Int,
    val message: String,
    val carvableAreaMm2: Double,
    val removableVolumeMm3: Double,
    val curvatureRetention: Double,
    val knotCount: Int,
    val grade: String = "",
    val utilization: Double = 0.0,
    val peelThicknessMm: Double = 0.0,
    val endFaceAreaMm2: Double = 0.0,
    val eccentricity: Double = 0.0,
    val rootletEstimate: Int = 0,
    val segments: List<RootcarveformSegment> = emptyList(),
    val riskFlags: List<String> = emptyList()
) {
    /** 有效判定只看 code，字段全 0 时仍以 code 为准，避免拿数值猜状态。 */
    val isValid: Boolean
        get() = code == RootcarveformCode.OK
}

/** 错误码集中登记，散落在判定处的魔法数字后续无法对账。 */
object RootcarveformCode {
    const val OK = 0
    const val ERR_DIAMETER = 1001 // 根径非正、非有限（NaN / 无穷 / 零 / 负）
    const val ERR_LENGTH = 1002 // 根长非正、非有限
    const val ERR_KNOT = 1003 // 节瘤数为负或超过量测上限
}

/** 工艺常量集中在此，换根材档位时只改这一处，不复算散落系数。 */
object RootcarveformConst {
    /** 每颗节瘤折损雕面的比例：瘤面肌理翻卷、深浅不一，落刀易崩，整面让出。 */
    const val KNOT_LOSS_RATIO = 0.06

    /** 去皮与杂根占实体体积的估算比例：皮壳粗涩、须根分叉都在去料工序里走。 */
    const val PEEL_VOLUME_RATIO = 0.18

    /** 节瘤数上限；超过视为量测脏数据，不再参与几何折算。 */
    const val KNOT_MAX = 20

    /** 每颗随形瘤对曲面保留率的加成，瘤越多越要随形就势，但加成封顶。 */
    const val KNOT_CURVE_BONUS = 0.05

    /** 曲面加成封顶值：防止瘤多到把保留率抬成纯装饰件，脱离可雕基准。 */
    const val CURVE_BONUS_CAP = 0.25

    /** 纵向分段数：三等分便于分别判断上中下三段能不能下凿。 */
    const val SEGMENT_COUNT = 3

    /** 皮壳基准厚度：径粗皮厚同步增长，但厚度夹在常用刀路范围内。 */
    const val PEEL_THICKNESS_BASE = 1.2
    const val PEEL_THICKNESS_MIN = 0.6
    const val PEEL_THICKNESS_MAX = 3.0

    /** 瘤密警戒线：超过即标记根兜段风险，提示细凿前先清瘤。 */
    const val KNOT_DENSE = 8

    /** 细长比警戒线：根长超过根径三十倍视为偏细长，曲面利用受限。 */
    const val SLENDER_RATIO = 30.0
}

/** 校验工具：纯函数，不写状态，便于批量复算与单测逐条件命中。 */
internal object RootcarveformValidator {

    /** 根径必须有限且大于零；零径材无法成圆柱面，负径在几何上不成立。 */
    fun diameterOk(d: Double): Boolean = d.isFinite() && d > 0.0

    /** 根长必须有限且大于零；负长说明量测方向反了，不做绝对值回护。 */
    fun lengthOk(l: Double): Boolean = l.isFinite() && l > 0.0

    /** 节瘤数非负且不超上限；负数属于录入错误，超限属于脏数据。 */
    fun knotOk(k: Int): Boolean = k >= 0 && k <= RootcarveformConst.KNOT_MAX
}

/** 几何折算：纯函数集合，输入合法时才由 Host 调用，避免在脏数据上算面积。 */
internal object RootcarveformGeometry {

    /**
     * 可用雕面面积：先按根材圆柱侧面积 π·d·L 估整面，再按节瘤折损。
     * 为什么取侧面：根雕随形下刀走的是纵向弧面，端面小且短，不进雕面预算。
     * 折损比例随瘤数线性放大；结果压回非负，杜绝浮点误差把面积算成负零。
     */
    fun carvableArea(d: Double, l: Double, knots: Int): Double {
        val sideArea = PI * d * l
        val retainRatio = 1.0 - RootcarveformConst.KNOT_LOSS_RATIO * knots
        return max(0.0, sideArea * retainRatio)
    }

    /**
     * 可去料量：实体体积 π·(d/2)²·L 乘去皮杂根比例；
     * 瘤根处须盘交错，再按瘤数小幅扣减可去层厚度。d>0 时半径平方不为零，不触发除零。
     */
    fun removableVolume(d: Double, l: Double, knots: Int): Double {
        val radius = d / 2.0
        val bulk = PI * radius * radius * l
        val knotThin = 1.0 - 0.03 * knots
        return max(0.0, bulk * RootcarveformConst.PEEL_VOLUME_RATIO * knotThin)
    }

    /**
     * 保留曲面率：基础项 d/(L+d)，短粗根曲面占比高，细长根偏直；
     * 再叠加随形瘤加成并封顶，整体夹在 0..1 之间，供上蜡前判断留弧还是修直。
     */
    fun curvatureRetention(d: Double, l: Double, knots: Int): Double {
        val base = d / (l + d)
        val bonus = min(RootcarveformConst.CURVE_BONUS_CAP, RootcarveformConst.KNOT_CURVE_BONUS * knots)
        return min(1.0, max(0.0, base + bonus))
    }

    /** 端面基准面积：用于核对材积，不参与雕面排序。 */
    fun basalArea(d: Double): Double {
        val radius = d / 2.0
        return PI * radius * radius
    }

    /**
     * 皮壳厚度估算：随径粗线性加厚，但夹在刀路可去范围内。
     * 为什么不按瘤数加：瘤处皮壳随形起伏，单独交给风险标记，不进均匀去层厚度。
     */
    fun peelThickness(d: Double): Double {
        val raw = RootcarveformConst.PEEL_THICKNESS_BASE + d * 0.01
        return min(RootcarveformConst.PEEL_THICKNESS_MAX, max(RootcarveformConst.PEEL_THICKNESS_MIN, raw))
    }

    /**
     * 纵向三段切分：三等分根长；根兜段在瘤密时判为暂不可用，待清瘤后复核。
     * 段长取整毫米，避免后续统计出现重复小数位。
     */
    fun splitSegments(l: Double, knots: Int): List<RootcarveformSegment> {
        val segLen = l / RootcarveformConst.SEGMENT_COUNT
        val rootUsable = knots < RootcarveformConst.KNOT_DENSE
        return listOf(
            RootcarveformSegment("上段", segLen, true),
            RootcarveformSegment("中段", segLen, true),
            RootcarveformSegment("根兜", segLen, rootUsable)
        )
    }

    /**
     * 雕面利用率：可用雕面占整侧面积的比例；
     * 瘤越多利用率越低，结果夹 0..1，供判断这件是随形取面还是需要修直取面。
     */
    fun utilization(area: Double, d: Double, l: Double): Double {
        val sideArea = PI * d * l
        if (sideArea <= 0.0) return 0.0
        return min(1.0, max(0.0, area / sideArea))
    }

    /** 端面面积：根兜切口截面，供判断收尾能不能封住断面。 */
    fun endFaceArea(d: Double): Double = basalArea(d)

    /**
     * 偏心系数：瘤密与细长程度共同推偏根材轴心，0 为居中，1 为严重偏心。
     * 为什么用估算：实勘没有偏心仪，瘤多根细处走刀易偏，先给提示档。
     */
    fun eccentricity(d: Double, l: Double, knots: Int): Double {
        val knotBias = knots.toDouble() / RootcarveformConst.KNOT_MAX
        val slenderBias = min(1.0, (l / d) / RootcarveformConst.SLENDER_RATIO)
        return min(1.0, knotBias * 0.6 + slenderBias * 0.4)
    }

    /** 须根估算：瘤盘周边抽须，按瘤数与细长比粗估根数，供去皮工序排刀路。 */
    fun rootletEstimate(l: Double, d: Double, knots: Int): Int {
        val slenderParts = (l / d).toInt()
        return knots * 2 + slenderParts
    }
}
