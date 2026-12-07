package io.legado.app.core.host.bushelstep

/**
 * 量值五阶切分模型：忽 / 丝 / 毫 / 分 / 斗，由小到大。
 *
 * 口径：阶区间一律左闭右开 [lower, upper)；边界值归属写死为上一阶，
 * 等值归属不随浮点舍入漂移。负量值与非法浮点不属于任何阶，返回错误码。
 */

/** 五阶枚举：index 由小到大，lowerBound/upperBound 写死边界。
 *  最后一阶上界为正无穷，表示 >= 1.0 的量值都归入斗阶。 */
enum class BushelStepTier(
    val index: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double
) {
    /** 忽阶：[0, 1e-6)，最细微的量值。 */
    HU(0, "忽", 0.0, 1e-6),

    /** 丝阶：[1e-6, 1e-4)。 */
    SI(1, "丝", 1e-6, 1e-4),

    /** 毫阶：[1e-4, 1e-2)。 */
    HAO(2, "毫", 1e-4, 1e-2),

    /** 分阶：[1e-2, 1.0)。 */
    FEN(3, "分", 1e-2, 1.0),

    /** 斗阶：[1.0, +∞)，最大一档。 */
    DOU(4, "斗", 1.0, Double.POSITIVE_INFINITY);

    /** 阶宽：上界减下界；斗阶上界无穷，阶宽回落正无穷，供刻度轴判断。 */
    fun width(): Double = upperBound - lowerBound

    /** 是否为最细阶：序号 0 即忽阶。 */
    fun isFinest(): Boolean = index == 0

    /** 是否为最粗阶：序号 4 即斗阶。 */
    fun isCoarsest(): Boolean = index == BushelStepConstants.TIER_COUNT - 1

    companion object {
        /** 按序号取阶；越界回落 null，由 Host 转成错误码，不抛异常。 */
        fun byIndex(index: Int): BushelStepTier? {
            return values().firstOrNull { it.index == index }
        }

        /** 全部阶按序号排列，供统计层逐阶计数。 */
        fun ordered(): List<BushelStepTier> = values().toList()
    }
}

/** 边界视图：把阶的序号、阶名、上下界打包成不可变记录，供注记层画刻度轴。 */
data class BushelStepBoundaryView(
    val index: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double
) {
    companion object {
        /** 由阶枚举构造视图；字段直接拷贝，不持有枚举引用，避免外部回写。 */
        fun from(tier: BushelStepTier): BushelStepBoundaryView {
            return BushelStepBoundaryView(
                index = tier.index,
                label = tier.label,
                lowerBound = tier.lowerBound,
                upperBound = tier.upperBound
            )
        }
    }
}

/** 错误码：0 为落阶成功，其余为非法入参。 */
enum class BushelStepCode(val code: Int, val reason: String) {
    /** 量值合法并已落阶。 */
    OK(0, "量值合法并已落阶"),

    /** NaN 无法与边界比较，不能落阶。 */
    ERR_NAN(1, "量值为 NaN，无法与边界比较"),

    /** 无穷大超出五阶可注记范围，单独拦截，不并入斗阶。 */
    ERR_INFINITE(2, "量值为无穷大，超出五阶范围"),

    /** 度量衡量值非负；负值无对应阶。 */
    ERR_NEGATIVE(3, "量值为负，无对应阶"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(4, "内部兜底，不应到达");

    companion object {
        fun fromCode(code: Int): BushelStepCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 落阶结果：
 *  @param ok 是否成功落阶；
 *  @param code 错误码；
 *  @param message 人读说明；
 *  @param value 原始量值回显；
 *  @param tierIndex 落阶序号，非法时回落 -1；
 *  @param tierLabel 阶名，非法时回落空串；
 *  @param lowerBound 落阶下界；
 *  @param upperBound 落阶上界；
 *  @param onBoundary 是否正好压在某条边界上；
 *  @param boundarySide 压边界的方位：lower / upper / none。
 */
data class BushelStepResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val value: Double,
    val tierIndex: Int,
    val tierLabel: String,
    val lowerBound: Double,
    val upperBound: Double,
    val onBoundary: Boolean,
    val boundarySide: String
) {
    companion object {
        /** 错误工厂：阶字段回落 -1 / 空串 / 零边界，杜绝半初始化。 */
        fun error(code: BushelStepCode, value: Double): BushelStepResult {
            return BushelStepResult(
                ok = false,
                code = code.code,
                message = code.reason,
                value = value,
                tierIndex = -1,
                tierLabel = "",
                lowerBound = 0.0,
                upperBound = 0.0,
                onBoundary = false,
                boundarySide = "none"
            )
        }

        /** 成功工厂：由 Host 填入落阶阶位与边界标记。 */
        fun success(
            value: Double,
            tier: BushelStepTier,
            onBoundary: Boolean,
            boundarySide: String
        ): BushelStepResult {
            return BushelStepResult(
                ok = true,
                code = BushelStepCode.OK.code,
                message = BushelStepCode.OK.reason,
                value = value,
                tierIndex = tier.index,
                tierLabel = tier.label,
                lowerBound = tier.lowerBound,
                upperBound = tier.upperBound,
                onBoundary = onBoundary,
                boundarySide = boundarySide
            )
        }
    }

    /** 距下界的相对位置：量值在阶内的落点比例，供注记层画阶位刻度。
     *  适用条件：成功落阶且阶宽有限；斗阶上界无穷，位置比例回落 0。 */
    fun positionInTier(): Double {
        if (!ok) return 0.0
        val width = upperBound - lowerBound
        if (!width.isFinite() || width <= 0.0) return 0.0
        return ((value - lowerBound) / width).coerceIn(0.0, 1.0)
    }
}

/** 切分常量：边界阈值与阶数写死在此处，Host 与测试共用同一口径。 */
object BushelStepConstants {
    /** 阶总数：忽丝毫分斗共五阶。 */
    const val TIER_COUNT: Int = 5

    /** 负向判定阈值：量值小于该值即判负；零本身合法，归入忽阶。 */
    const val NEGATIVE_BOUND: Double = 0.0

    /** 边界比较是否用等值直判：本包写死等值直判，不做容差吸收。 */
    const val EXACT_BOUNDARY_MATCH: Boolean = true
}
