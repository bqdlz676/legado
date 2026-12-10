package io.legado.app.core.host.pugmillstep

/**
 * 装烧密度五阶判定的数据模型（窑具注记）。
 * 适用条件：密度为 [0,1] 闭区间内的装填率；超出区间由 Host 判错误码，不抛异常。
 * 五阶由疏到满：疏、松、匀、密、满；边界归属写死为左闭右开，满阶右端闭。
 */

/**
 * 错误码常量：与 Host 判定一一对应，统计层按码分拣。
 */
object StepCode {
    /** 落阶有效。 */
    const val OK: Int = 0

    /** 密度为负。 */
    const val NEGATIVE: Int = 1

    /** 密度大于一。 */
    const val OVER_ONE: Int = 2

    /** 含 NaN 或无穷大。 */
    const val NON_FINITE: Int = 3
}

/**
 * 密度分阶枚举。
 * @param key 机器可读标识；@param label 中文阶名；@param lower 下界（含）；@param upper 上界（不含，满阶除外）。
 */
enum class StepTier(
    val key: String,
    val label: String,
    val lower: Double,
    val upper: Double
) {
    /** 疏：0.00 含到 0.35 前；坯件间隙最大，适于怕压、怕粘的器物。 */
    SPARSE("sparse", "疏", 0.0, 0.35),

    /** 松：0.35 含到 0.50 前；恰等于 0.35 归本阶，不归疏阶。 */
    LOOSE("loose", "松", 0.35, 0.50),

    /** 匀：0.50 含到 0.65 前；恰等于 0.50 归本阶，不归松阶。 */
    EVEN("even", "匀", 0.50, 0.65),

    /** 密：0.65 含到 0.80 前；恰等于 0.65 归本阶，不归匀阶。 */
    DENSE("dense", "密", 0.65, 0.80),

    /** 满：0.80 含到 1.00 含；恰等于 0.80 归本阶，不归密阶，1.00 亦归本阶。 */
    PACKED("packed", "满", 0.80, 1.00);

    companion object {
        /** 按 key 反查枚举；查不到返回 null，由调用方给兜底阶，不抛异常。 */
        fun byKey(key: String): StepTier? = entries.firstOrNull { it.key == key }

        /** 按序取相邻阶；越界返回 null，便于标注批次升降档。 */
        fun atOrdinal(ordinal: Int): StepTier? = entries.getOrNull(ordinal)
    }

    /** 阶区间中点：用于注记该阶代表装填水平，不参与落阶判定。 */
    fun midpoint(): Double = (lower + upper) / 2.0

    /** 区间文字描述：左闭右开或满阶闭区间，便于回源核对边界。 */
    fun rangeText(): String = if (this == PACKED) "[$lower, $upper]" else "[$lower, $upper)"
}

/**
 * 阶目目录：固定五阶顺序，落阶、统计、注记共用同一序，避免枚举序与业务序错位。
 */
object StepCatalog {
    /** 由疏到满的有序列表，顺序即档位高低。 */
    val order: List<StepTier> = StepTier.entries.toList()

    /** 全部边界值：相邻阶分界点，供回源核对归属写死。 */
    val boundaries: List<Double> = listOf(0.0, 0.35, 0.50, 0.65, 0.80, 1.00)
}

/**
 * 边界记录：一个分界值及其归属阶，便于回源核对“恰在边界归谁”。
 * @param value 分界密度；@param owner 归属阶；@param note 归属说明。
 */
data class StepBoundary(
    val value: Double,
    val owner: StepTier,
    val note: String
)

/**
 * 边界归属表：四条内部边界写死在此，与 Host 落阶顺序互相印证。
 */
object StepBoundaryTable {
    /** 四条分界值及归属阶；左闭右开口径下，分界值归右侧阶。 */
    val entries: List<StepBoundary> = listOf(
        StepBoundary(0.35, StepTier.LOOSE, "0.35 归松"),
        StepBoundary(0.50, StepTier.EVEN, "0.50 归匀"),
        StepBoundary(0.65, StepTier.DENSE, "0.65 归密"),
        StepBoundary(0.80, StepTier.PACKED, "0.80 归满")
    )

    /** 按分界值查归属阶；非分界值返回 null。 */
    fun ownerOf(value: Double): StepTier? = entries.firstOrNull { it.value == value }?.owner
}

/**
 * 密度判定结果。
 * @param code 0 有效；1 密度为负；2 密度大于 1；3 含 NaN 或无穷大。
 * @param density 原始密度留痕；@param tier 命中阶，非法时为 null。
 * @param label 阶名或错误说明；@param boundaryNote 边界归属说明，便于回源核对。
 * @param lowerBound 命中阶下界；@param upperBound 命中阶上界；@param midpoint 命中阶中点。
 */
data class StepResult(
    val code: Int,
    val density: Double,
    val tier: StepTier?,
    val label: String,
    val boundaryNote: String,
    val lowerBound: Double,
    val upperBound: Double,
    val midpoint: Double
)
