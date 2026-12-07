package io.legado.app.core.host.marketstallform

import kotlin.math.max
import kotlin.math.min

/**
 * 摊面测算 Host：把 [FormInput] 折算成单档面积、通道宽与可容人流。
 *
 * 口径边界：只服务普通零售摊位的城市生活注记；餐饮大铺、棚顶堆场、
 * 临时占道不在本类折算范围。所有越界输入返回 [FormOutcome.Fail]，
 * 方法签名不抛业务异常，也不返回 null。
 */
object MarketstallformHost {

    /** 摊面宽上限（米）：超过即视为把街区整体误填进了摊面字段，按极巨拦截。 */
    const val MAX_WIDTH = 500.0

    /** 进深上限（米）：与宽同档，避免长条巷道被当成单铺进深。 */
    const val MAX_DEPTH = 500.0

    /** 档位数上限：单市集通道内并列摊位的经验上限，超出转由街区层级模块处理。 */
    const val MAX_STALLS = 5000

    /** 尺寸下限（米）：小于该粒度的宽度或进深不构成可经营摊面，按极微拦截。 */
    const val MIN_DIM = 0.1

    /**
     * 通行密度（人/平方米）：室内集会通行折减后的常用取值，
     * 市集摊位间留有人流穿插，密度比纯厅堂场景再收一档。
     */
    const val CROWD_DENSITY = 0.6

    /**
     * 有效通行面积占比：摊位本体（货柜、摊位占地）约占摊面四成，
     * 余下六成才是顾客穿行与停留的可用面积；该比例只适用于普通零售摊。
     */
    const val WALKABLE_RATIO = 0.6

    /** 通道宽达标阈值（米）：单人侧身可过为 0.8m，双人错身的舒适过道取 1.2m。 */
    const val PASSABLE_AISLE = 1.2

    /**
     * 主入口：先做有限性校验，再做正负校验，最后做规模上下限校验。
     *
     * 校验顺序为什么这样排：NaN 与无穷大参与比较会全部失配，必须最先挡下；
     * 正负校验先于规模校验，让“零/负”与“超界”各自落到明确错误码，便于回源定位。
     */
    fun measure(input: FormInput): FormOutcome {
        if (!isFiniteNumber(input.width) || !isFiniteNumber(input.depth) || !isFiniteStalls(input.stalls)) {
            return FormErrorCode.NOT_A_FINITE_NUMBER.fail("宽、进深、档位数均须为有限数值")
        }
        if (input.width <= 0.0) {
            return FormErrorCode.WIDTH_NON_POSITIVE.fail("宽=${input.width}，须大于 0")
        }
        if (input.depth <= 0.0) {
            return FormErrorCode.DEPTH_NON_POSITIVE.fail("进深=${input.depth}，须大于 0")
        }
        if (input.stalls <= 0) {
            return FormErrorCode.STALLS_NON_POSITIVE.fail("档位数=${input.stalls}，须大于 0")
        }
        if (input.width > MAX_WIDTH || input.depth > MAX_DEPTH || input.stalls > MAX_STALLS) {
            return FormErrorCode.OVERSIZE.fail(
                "宽=${input.width}，进深=${input.depth}，档位=${input.stalls}，超出物理上限"
            )
        }
        if (input.width < MIN_DIM || input.depth < MIN_DIM) {
            return FormErrorCode.UNDERSIZE.fail(
                "宽=${input.width}，进深=${input.depth}，低于最小成立粒度 $MIN_DIM 米"
            )
        }
        return compute(input)
    }

    /** 有限性判定：NaN 与正负无穷都视为不可用数值。 */
    private fun isFiniteNumber(value: Double): Boolean =
        value.isFinite()

    /** 档位数是整数，额外排除 Kotlin 侧被填成异常整数值的情形（当前即普通有限整数）。 */
    private fun isFiniteStalls(stalls: Int): Boolean =
        stalls in Int.MIN_VALUE..Int.MAX_VALUE

    /** 校验通过后的纯计算步骤，不夹带分支错误处理，便于单测对照公式。 */
    private fun compute(input: FormInput): FormOutcome {
        val totalArea = input.width * input.depth
        val stallArea = totalArea / input.stalls
        val aisleWidth = aisleWidth(input.width, input.stalls)
        val walkableArea = totalArea * WALKABLE_RATIO
        val capacity = capacity(walkableArea, aisleWidth)
        val measure = FormMeasure(
            stalls = input.stalls,
            stallArea = stallArea,
            aisleWidth = aisleWidth,
            capacity = capacity,
            density = CROWD_DENSITY
        )
        return FormOutcome.Ok(measure)
    }

    /**
     * 通道宽：假设摊位沿宽向单排并列，档间与两端头共留出 stalls+1 条过道，
     * 总宽在过道间均分。为什么不单列“端头通道”：经验上城市场地端头过道与
     * 档间过道同宽，单列会高估可用过道宽度。
     */
    fun aisleWidth(width: Double, stalls: Int): Double =
        width / (stalls + 1)

    /**
     * 可容人流：有效通行面积乘通行密度，再按过道宽窄折减。
     * 过道窄于达标阈值时，折减系数等于过道宽与阈值之比（线性限流）；
     * 过道宽于阈值时不再加成——宽过道提高舒适度，但不无限堆高同时容纳人数。
     */
    fun capacity(walkableArea: Double, aisleWidth: Double): Double {
        val base = walkableArea * CROWD_DENSITY
        val factor = if (aisleWidth >= PASSABLE_AISLE) {
            1.0
        } else {
            aisleWidth / PASSABLE_AISLE
        }
        return base * factor
    }

    /** 单档面积区间裁剪：供汇总侧把异常偏小/偏大的单档面积归到可读区间。 */
    fun clampStallArea(area: Double): Double =
        min(max(area, 0.0), Double.MAX_VALUE)

    /** 达标判定：通道宽不低于 [PASSABLE_AISLE] 即视为可双人错身的合格过道。 */
    fun isPassable(measure: FormMeasure): Boolean =
        measure.aisleWidth >= PASSABLE_AISLE

    /** 小档面积上界（平方米）：低于此值视为仅摆一案的微型摊。 */
    const val SMALL_AREA = 4.0

    /** 标准档面积上界（平方米）：超过此值视为可陈列多组货品的大档。 */
    const val STANDARD_AREA = 8.0

    /** 宽松过道宽（米）：高于此值可两人并行仍留侧身余量。 */
    const val LOOSE_AISLE = 1.6

    /**
     * 单档面积分档。
     * 分档只描述摊面大小，不评价经营好坏；边界值归入上一档，避免临界面积被反复横跳。
     */
    fun stallTier(area: Double): StallTier = when {
        area < SMALL_AREA -> StallTier.SMALL
        area < STANDARD_AREA -> StallTier.STANDARD
        else -> StallTier.LARGE
    }

    /**
     * 通道体感分级：宽于宽松阈值记宽松，介于达标与宽松之间记适中，窄于达标记拥挤。
     * 分级阈值与 [PASSABLE_AISLE]、[LOOSE_AISLE] 对齐，不另立口径。
     */
    fun crowdLevel(measure: FormMeasure): CrowdLevel = when {
        measure.aisleWidth >= LOOSE_AISLE -> CrowdLevel.LOOSE
        measure.aisleWidth >= PASSABLE_AISLE -> CrowdLevel.COMFORTABLE
        else -> CrowdLevel.CROWDED
    }

    /**
     * 双排对面摊位的通道宽：摊位分两列背靠背，每列档数向上取整，
     * 通道数按列数加一计算。双排布局比单排省端头过道，故通道比单排略宽。
     */
    fun doubleRowAisleWidth(width: Double, stalls: Int): Double {
        val perRow = (stalls + 1) / 2
        return width / (perRow + 1)
    }

    /**
     * 距达标过道的缺口：过道已达标返回 0，未达标返回还差的米数。
     * 供改造建议直接引用，不在展示层再做一次差值计算。
     */
    fun gapToPassable(measure: FormMeasure): Double =
        if (measure.aisleWidth >= PASSABLE_AISLE) 0.0
        else PASSABLE_AISLE - measure.aisleWidth

    /** 实际通行密度：可容人流除以有效通行面积，用于核对密度假设是否失真。 */
    fun actualDensity(measure: FormMeasure, totalArea: Double): Double {
        val walkable = totalArea * WALKABLE_RATIO
        return if (walkable <= 0.0) 0.0 else measure.capacity / walkable
    }
}
