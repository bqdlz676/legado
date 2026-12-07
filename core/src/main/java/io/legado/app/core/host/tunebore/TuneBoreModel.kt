package io.legado.app.core.host.tunebore

/**
 * 陶哨开音分阶模块 —— 数据模型与五阶边界表。
 * 口径：按腔壁厚度把坯件切到五道工序，边界归属写死为左闭右开。
 */

/** 五道工序：index 越小壁厚越厚，工序越靠前。 */
enum class Stage(
    val index: Int,
    val label: String,
    val description: String
) {
    /** 制坯：泥料成团，壁厚最大，尚未掏膛。 */
    BLANK(0, "制坯", "泥料成团，壁厚最大，尚未掏膛"),
    /** 掏腔：腔壁已掏薄，预留哨口余量。 */
    BORE(1, "掏腔", "腔壁已掏薄，预留哨口余量"),
    /** 挖哨口：哨口成形，腔壁继续修薄。 */
    MOUTH(2, "挖哨口", "哨口成形，腔壁继续修薄"),
    /** 开音孔：腔壁接近成品厚度，准备钻孔。 */
    HOLE(3, "开音孔", "腔壁接近成品厚度，准备钻孔"),
    /** 入窑：壁厚达标，待烧造。 */
    FIRING(4, "入窑", "壁厚达标，待烧造");

    /** 下一道工序；末道工序返回 null 表示已到终点。 */
    fun next(): Stage? {
        val target = index + 1
        return entries.firstOrNull { it.index == target }
    }

    /** 是否为可入窑的末道工序，供 Host 与 Stats 直接判读。 */
    val finished: Boolean
        get() = this == FIRING
}

/** 四档边界（mm）：相邻边界之间对应一道工序。 */
object BoreBounds {
    /** 入窑 / 开音孔分界：小于此值归入窑。 */
    const val EDGE_FIRING = 2.0
    /** 开音孔 / 挖哨口分界。 */
    const val EDGE_HOLE = 3.5
    /** 挖哨口 / 掏腔分界。 */
    const val EDGE_MOUTH = 5.0
    /** 掏腔 / 制坯分界。 */
    const val EDGE_BORE = 7.0
    /** 绝对厚度上限 mm：超过视为石坯而非哨料，判非法。 */
    const val ABSOLUTE_MAX_MM = 50.0

    /** 成品壁厚下限 mm：入窑前应落入的厚度带。 */
    const val FINISHED_MIN_MM = 1.5

    /** 成品壁厚上限 mm：与下限共同界定可烧厚度带。 */
    const val FINISHED_MAX_MM = 2.5

    /** 边界有序表，供按序扫描落阶。 */
    val BOUNDARIES: List<Double> = listOf(EDGE_FIRING, EDGE_HOLE, EDGE_MOUTH, EDGE_BORE)
}

/** 工序区间记录：供 Host 与 Stats 共用同一档上下界口径。 */
data class StageBand(
    val stage: Stage,
    val lower: Double,
    val upper: Double
)

/** 分阶错误码：非法厚度以码落位，不抛异常。 */
enum class StageCode {
    /** 合法落阶。 */
    OK,
    /** 壁厚非有限数（NaN 或无穷）。 */
    WALL_NAN,
    /** 壁厚为负，物理不成立。 */
    WALL_NEGATIVE,
    /** 壁厚超过绝对上限，超出陶哨料范畴。 */
    WALL_HIGH
}

/** 入参：当前腔壁厚度 mm，附记工序备忘。 */
data class BoreInput(
    val wallThicknessMm: Double,
    val memo: String
)

/**
 * 落阶结果。非法时 stage 为 null，上下界落零，
 * 上层仍拿到确定对象，不出现 null 引用以外的空态。
 */
data class StageResult(
    val code: StageCode,
    val stage: Stage?,
    val wallMm: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val nextStage: Stage?,
    val advice: String
) {
    /** 是否合法落阶，供统计层分流。 */
    val ok: Boolean
        get() = code == StageCode.OK
}
