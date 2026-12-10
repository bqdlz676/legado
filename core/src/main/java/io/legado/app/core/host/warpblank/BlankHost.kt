package io.legado.app.core.host.warpblank

import kotlin.math.abs
import kotlin.math.min

/**
 * 批量兜底汇总：一组输入归一化后的情形分布与兜底规模。
 *
 * 口径：
 * - [totalCount] 输入总条数，[normalCount] 未命中任何兜底的条数。
 * - [fallbackCount] 命中空尺寸/全 NaN/极巨/极微/负尺寸/零角的条数。
 * - [clampedCount] 做过截断、抬升或钳零的条数。
 * - [distribution] 各情形命中条数，七类齐全便于直接画分布。
 * - [filledFieldTotal] 被默认值替换的字段总数，衡量缺数据面。
 */
data class BlankSummary(
    val totalCount: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val clampedCount: Int,
    val distribution: Map<BlankModel.BlankStatus, Int>,
    val filledFieldTotal: Int,
    val fallbackRatio: Double,
    val clampedRatio: Double,
    val entireFallbackCount: Int
)

/**
 * 兜底归一化 Host：六种异常输入各返回确定对象，不返回 null、不崩溃。
 *
 * 命中优先级（从强到弱，先命中先记录，避免多标签互相覆盖）：
 * 全 NaN → 空尺寸(null) → 极巨 → 极微 → 负尺寸 → 零角 → 正常。
 *
 * 各情形兜底口径：
 * - 空尺寸：null 字段补默认长度/宽度/角度，已提供的数值保留并继续过巨微守卫。
 * - 全 NaN：三个值整体取默认值，不保留任何 NaN。
 * - 极巨：尺寸截断到上限，角度收敛到 ±90°，防止下游几何与排序溢出。
 * - 极微：介于 0 与下限之间的正尺寸抬升到下限，避免除零与浮点退化。
 * - 负尺寸：钳制到 0，角度负值属于合法安装偏角，不按负尺寸处理。
 * - 零角：角度为 0，顺冲程方向，单独标记便于界面区分。
 *
 * 本类为纯函数：无状态，同入参归一化结果一致（幂等）。
 */
class BlankHost {

    /** 主入口：接收可空模型，返回归一化确定对象。 */
    fun normalize(model: BlankModel): BlankStats {
        val rawL = model.lengthMm
        val rawW = model.widthMm
        val rawA = model.angleDeg

        // 空尺寸判定：任一字段为 null 即命中，null 位先补默认值并记填充标记。
        val hasNull = rawL == null || rawW == null || rawA == null
        var length = rawL ?: BlankModel.DEFAULT_LENGTH
        var width = rawW ?: BlankModel.DEFAULT_WIDTH
        var angle = rawA ?: BlankModel.DEFAULT_ANGLE
        var lenFilled = rawL == null
        var widFilled = rawW == null
        var angFilled = rawA == null

        // 全 NaN 判定：非 null 但三个值都是 NaN，整体回默认值并直接返回。
        if (!hasNull && rawL?.isNaN() == true && rawW?.isNaN() == true && rawA?.isNaN() == true) {
            return BlankStats.build(
                lengthMm = BlankModel.DEFAULT_LENGTH,
                widthMm = BlankModel.DEFAULT_WIDTH,
                angleDeg = BlankModel.DEFAULT_ANGLE,
                status = BlankModel.BlankStatus.ALL_NAN,
                note = "三项数值全为 NaN，已取默认构件参数",
                wasClamped = false,
                lengthFilled = true,
                widthFilled = true,
                angleFilled = true
            )
        }

        // 部分 NaN：单点缺失同样补默认，不让 NaN 流到后续守卫。
        if (length.isNaN()) {
            length = BlankModel.DEFAULT_LENGTH
            lenFilled = true
        }
        if (width.isNaN()) {
            width = BlankModel.DEFAULT_WIDTH
            widFilled = true
        }
        if (angle.isNaN()) {
            angle = BlankModel.DEFAULT_ANGLE
            angFilled = true
        }

        var status = if (hasNull) {
            BlankModel.BlankStatus.EMPTY_DIMENSION
        } else {
            BlankModel.BlankStatus.NORMAL
        }
        var clamped = false

        // 极巨守卫：尺寸超上限截断，角度超 ±90° 收敛；先于微值与负值判定。
        val huge = length > BlankModel.HUGE_LIMIT ||
            width > BlankModel.HUGE_LIMIT ||
            abs(angle) > BlankModel.ANGLE_LIMIT_DEG
        if (huge) {
            length = min(length, BlankModel.CAP_DIM)
            width = min(width, BlankModel.CAP_DIM)
            angle = when {
                angle > BlankModel.ANGLE_LIMIT_DEG -> BlankModel.ANGLE_LIMIT_DEG
                angle < -BlankModel.ANGLE_LIMIT_DEG -> -BlankModel.ANGLE_LIMIT_DEG
                else -> angle
            }
            status = BlankModel.BlankStatus.HUGE
            clamped = true
        }

        // 极微守卫：0 到下限之间的正尺寸抬升到下限；零与负值不在此处理。
        val tiny = !huge && (
            (length > 0.0 && length < BlankModel.TINY_LIMIT) ||
                (width > 0.0 && width < BlankModel.TINY_LIMIT)
            )
        if (tiny) {
            if (length in 0.0..BlankModel.TINY_LIMIT) length = BlankModel.FLOOR_DIM
            if (width in 0.0..BlankModel.TINY_LIMIT) width = BlankModel.FLOOR_DIM
            status = BlankModel.BlankStatus.TINY
            clamped = true
        }

        // 负尺寸守卫：长度或宽度为负时钳到零；角度偏负不属本情形。
        val negative = !huge && !tiny && (length < 0.0 || width < 0.0)
        if (negative) {
            if (length < 0.0) length = 0.0
            if (width < 0.0) width = 0.0
            status = BlankModel.BlankStatus.NEGATIVE_SIZE
            clamped = true
        }

        // 零角标记：仅当前面没有更强兜底情形时才记为零角。
        if (status == BlankModel.BlankStatus.NORMAL && angle == 0.0) {
            status = BlankModel.BlankStatus.ZERO_ANGLE
        }

        return BlankStats.build(
            lengthMm = length,
            widthMm = width,
            angleDeg = angle,
            status = status,
            note = noteFor(status),
            wasClamped = clamped,
            lengthFilled = lenFilled,
            widthFilled = widFilled,
            angleFilled = angFilled
        )
    }

    /** 裸值入口：直接传三个数值，null 由调用方在模型层表达。 */
    fun normalizeRaw(lengthMm: Double?, widthMm: Double?, angleDeg: Double?): BlankStats =
        normalize(BlankModel(lengthMm, widthMm, angleDeg))

    /** 批量归一化：逐条独立兜底，顺序与入参一致。 */
    fun normalizeAll(models: List<BlankModel>): List<BlankStats> =
        models.map { normalize(it) }

    /**
     * 批量汇总：统计情形分布、钳制规模与字段填充面。
     *
     * 汇总在归一化结果上直接聚合，不二次改值；正常条数与兜底条数互斥，
     * 兜底计数排除 NORMAL，避免分布与总数对不上。
     */
    fun summarize(models: List<BlankModel>): BlankSummary {
        val stats = normalizeAll(models)
        val normal = stats.count { it.status == BlankModel.BlankStatus.NORMAL }
        val fallback = stats.size - normal
        val clamped = stats.count { it.wasClamped }
        val distribution = stats.groupingBy { it.status }.eachCount()
        val filledFields = stats.sumOf { it.fallbackFieldCount() }
        val entireFallback = stats.count { it.isEntirelyFallback() }
        val fallbackRatio = if (stats.isEmpty()) 0.0 else fallback.toDouble() / stats.size
        val clampedRatio = if (stats.isEmpty()) 0.0 else clamped.toDouble() / stats.size
        return BlankSummary(
            totalCount = stats.size,
            normalCount = normal,
            fallbackCount = fallback,
            clampedCount = clamped,
            distribution = distribution,
            filledFieldTotal = filledFields,
            fallbackRatio = fallbackRatio,
            clampedRatio = clampedRatio,
            entireFallbackCount = entireFallback
        )
    }

    /** 正常条目占比：未命中兜底的条数比例，0–1。 */
    fun normalRatio(summary: BlankSummary): Double {
        if (summary.totalCount == 0) return 0.0
        return summary.normalCount.toDouble() / summary.totalCount
    }

    /** 字段填充面：被兜底填入字段占全部字段的比例，0–1。 */
    fun fallbackFieldRatio(summary: BlankSummary): Double {
        if (summary.totalCount == 0) return 0.0
        return summary.filledFieldTotal.toDouble() / (summary.totalCount * 3)
    }

    /** 各情形的固定说明文字；口径集中在此，避免散落各处。 */
    private fun noteFor(status: BlankModel.BlankStatus): String = when (status) {
        BlankModel.BlankStatus.NORMAL -> "参数正常，无需兜底"
        BlankModel.BlankStatus.EMPTY_DIMENSION -> "存在空尺寸字段，已补默认值"
        BlankModel.BlankStatus.ZERO_ANGLE -> "安装角为零，无偏摆投影"
        BlankModel.BlankStatus.NEGATIVE_SIZE -> "尺寸为负，已钳制到零"
        BlankModel.BlankStatus.ALL_NAN -> "全 NaN 输入，已取默认构件参数"
        BlankModel.BlankStatus.HUGE -> "数值极巨，已截断到安全上限"
        BlankModel.BlankStatus.TINY -> "数值极微，已抬升到安全下限"
    }
}
