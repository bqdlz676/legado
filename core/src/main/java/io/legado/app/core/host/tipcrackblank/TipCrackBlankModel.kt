package io.legado.app.core.host.tipcrackblank

import kotlin.math.abs

/**
 * 六种兜底注记：空梭身、零膛径、负梭长、参数全 NaN、极巨、极微各返回确定对象。
 * 为什么单独成包：兜底是输入防线，与形制、分阶、排序解耦，包间互不 import；
 * 硬约束：任何分支都不许返回 null，也不许抛异常，坏参数一律修成确定值再出对象。
 */

/** 兜底区间常量：与形制包同口径但本包自持一份，避免包间反向依赖。 */
object TipCrackBounds {
    const val MIN_LENGTH_MM = 60.0
    const val MAX_LENGTH_MM = 220.0
    const val MIN_WIDTH_MM = 12.0
    const val MAX_WIDTH_MM = 40.0
    const val MIN_BORE_MM = 3.0
    const val MAX_BORE_MM = 22.0

    /** 标准梭件默认尺寸：缺坯或全 NaN 时补全到这一组，保证对象尺寸确定。 */
    const val DEFAULT_LENGTH_MM = 100.0
    const val DEFAULT_WIDTH_MM = 20.0
    const val DEFAULT_BORE_MM = 8.0
}

/** 六类兜底情形加一个未知占位；UNKNOWN 只用于入参识别失败，不对外承诺工艺含义。 */
enum class BlankKind {
    EMPTY_BODY,
    ZERO_BORE,
    NEG_LENGTH,
    ALL_NAN,
    HUGE,
    TINY,
    UNKNOWN
}

/** 修复码：标明确定对象是原样合法、补默认、抬下限、压上限还是取绝对值。 */
enum class BlankCode {
    OK,
    REPAIRED_DEFAULT,
    REPAIRED_CLAMP_LOW,
    REPAIRED_CLAMP_HIGH,
    REPAIRED_ABS,
    FAILED_NAN
}

/** 兜底请求：情形标签加三个原始量；原始量可以是脏值，由修复层负责清洗。 */
data class BlankRequest(
    val kind: BlankKind,
    val rawLengthMm: Double,
    val rawWidthMm: Double,
    val rawBoreMm: Double
)

/** 兜底结果：修复后三个确定尺寸、修复码与说明；字段全非空，禁止 null 出参。 */
data class BlankResolution(
    val kind: BlankKind,
    val repairedLengthMm: Double,
    val repairedWidthMm: Double,
    val repairedBoreMm: Double,
    val code: BlankCode,
    val note: String
)

/** 边界四态：Ready 合法出参，Degraded 修复后可用，Empty 未请求，Failed 也带确定修复对象。 */
sealed interface TipCrackBlankState {
    data class Ready(val resolution: BlankResolution) : TipCrackBlankState
    data class Degraded(val resolution: BlankResolution, val reason: String) : TipCrackBlankState
    object Empty : TipCrackBlankState
    data class Failed(
        val code: BlankCode,
        val reason: String,
        val resolution: BlankResolution
    ) : TipCrackBlankState
}

/** 纯修复层：脏值清洗与区间钳制都在此完成，不碰宿主状态。 */
object TipCrackBlankMath {

    /**
     * 钳制到区间；非有限值回退默认值。
     * 为什么先判有限性：NaN 与任何区间比较都为 false，直接 clamp 会把 NaN 留在结果里，
     * 下游量度拿到 NaN 会污染整条链路，所以脏值先换成默认再钳。
     */
    private fun clampOrDefault(v: Double, min: Double, max: Double, default: Double): Double {
        if (!v.isFinite()) return default
        if (v < min) return min
        if (v > max) return max
        return v
    }

    /** 按情形生成确定修复对象；每个分支都给出具体尺寸，不留空对象。 */
    fun resolve(request: BlankRequest): BlankResolution = when (request.kind) {
        BlankKind.EMPTY_BODY -> BlankResolution(
            kind = request.kind,
            repairedLengthMm = TipCrackBounds.DEFAULT_LENGTH_MM,
            repairedWidthMm = TipCrackBounds.DEFAULT_WIDTH_MM,
            repairedBoreMm = TipCrackBounds.DEFAULT_BORE_MM,
            code = BlankCode.REPAIRED_DEFAULT,
            note = "空梭身缺坯，按标准梭件补全默认形制"
        )
        BlankKind.ZERO_BORE -> {
            val len = clampOrDefault(
                request.rawLengthMm,
                TipCrackBounds.MIN_LENGTH_MM,
                TipCrackBounds.MAX_LENGTH_MM,
                TipCrackBounds.DEFAULT_LENGTH_MM
            )
            val wid = clampOrDefault(
                request.rawWidthMm,
                TipCrackBounds.MIN_WIDTH_MM,
                TipCrackBounds.MAX_WIDTH_MM,
                TipCrackBounds.DEFAULT_WIDTH_MM
            )
            BlankResolution(
                kind = request.kind,
                repairedLengthMm = len,
                repairedWidthMm = wid,
                repairedBoreMm = TipCrackBounds.MIN_BORE_MM,
                code = BlankCode.REPAIRED_CLAMP_LOW,
                note = "零膛径抬到最小膛径下限，避免直膛容积公式拿到零半径"
            )
        }
        BlankKind.NEG_LENGTH -> {
            // 负梭长先取绝对值还原方向，再按区间钳制；绝对值仍越界时交给上下限收口。
            val absLen = if (request.rawLengthMm.isFinite()) {
                abs(request.rawLengthMm)
            } else {
                TipCrackBounds.DEFAULT_LENGTH_MM
            }
            val len = clampOrDefault(absLen, TipCrackBounds.MIN_LENGTH_MM, TipCrackBounds.MAX_LENGTH_MM, TipCrackBounds.DEFAULT_LENGTH_MM)
            val wid = clampOrDefault(request.rawWidthMm, TipCrackBounds.MIN_WIDTH_MM, TipCrackBounds.MAX_WIDTH_MM, TipCrackBounds.DEFAULT_WIDTH_MM)
            val bore = clampOrDefault(request.rawBoreMm, TipCrackBounds.MIN_BORE_MM, TipCrackBounds.MAX_BORE_MM, TipCrackBounds.DEFAULT_BORE_MM)
            BlankResolution(
                kind = request.kind,
                repairedLengthMm = len,
                repairedWidthMm = wid,
                repairedBoreMm = bore,
                code = BlankCode.REPAIRED_ABS,
                note = "负梭长取绝对值后钳制到合法区间"
            )
        }
        BlankKind.ALL_NAN -> BlankResolution(
            kind = request.kind,
            repairedLengthMm = TipCrackBounds.DEFAULT_LENGTH_MM,
            repairedWidthMm = TipCrackBounds.DEFAULT_WIDTH_MM,
            repairedBoreMm = TipCrackBounds.DEFAULT_BORE_MM,
            code = BlankCode.FAILED_NAN,
            note = "三个参数全为 NaN，无法还原原始形制，补默认值并标记失败"
        )
        BlankKind.HUGE -> {
            val len = clampOrDefault(request.rawLengthMm, TipCrackBounds.MIN_LENGTH_MM, TipCrackBounds.MAX_LENGTH_MM, TipCrackBounds.DEFAULT_LENGTH_MM)
            val wid = clampOrDefault(request.rawWidthMm, TipCrackBounds.MIN_WIDTH_MM, TipCrackBounds.MAX_WIDTH_MM, TipCrackBounds.DEFAULT_WIDTH_MM)
            val bore = clampOrDefault(request.rawBoreMm, TipCrackBounds.MIN_BORE_MM, TipCrackBounds.MAX_BORE_MM, TipCrackBounds.DEFAULT_BORE_MM)
            BlankResolution(
                kind = request.kind,
                repairedLengthMm = len,
                repairedWidthMm = wid,
                repairedBoreMm = bore,
                code = BlankCode.REPAIRED_CLAMP_HIGH,
                note = "极巨尺寸压到各维上限，防止超量程量度进入下游"
            )
        }
        BlankKind.TINY -> {
            val len = clampOrDefault(request.rawLengthMm, TipCrackBounds.MIN_LENGTH_MM, TipCrackBounds.MAX_LENGTH_MM, TipCrackBounds.DEFAULT_LENGTH_MM)
            val wid = clampOrDefault(request.rawWidthMm, TipCrackBounds.MIN_WIDTH_MM, TipCrackBounds.MAX_WIDTH_MM, TipCrackBounds.DEFAULT_WIDTH_MM)
            val bore = clampOrDefault(request.rawBoreMm, TipCrackBounds.MIN_BORE_MM, TipCrackBounds.MAX_BORE_MM, TipCrackBounds.DEFAULT_BORE_MM)
            BlankResolution(
                kind = request.kind,
                repairedLengthMm = len,
                repairedWidthMm = wid,
                repairedBoreMm = bore,
                code = BlankCode.REPAIRED_CLAMP_LOW,
                note = "极微尺寸抬到各维下限，防止小到无法掏膛"
            )
        }
        BlankKind.UNKNOWN -> BlankResolution(
            kind = request.kind,
            repairedLengthMm = TipCrackBounds.DEFAULT_LENGTH_MM,
            repairedWidthMm = TipCrackBounds.DEFAULT_WIDTH_MM,
            repairedBoreMm = TipCrackBounds.DEFAULT_BORE_MM,
            code = BlankCode.REPAIRED_DEFAULT,
            note = "情形无法识别，按默认梭件兜底"
        )
    }

    /** 对外暴露的全维钳制：合法入参走此路径，返回钳制后的三元组，不补默认情形标签。 */
    fun clampAll(length: Double, width: Double, bore: Double): Triple<Double, Double, Double> = Triple(
        clampOrDefault(length, TipCrackBounds.MIN_LENGTH_MM, TipCrackBounds.MAX_LENGTH_MM, TipCrackBounds.DEFAULT_LENGTH_MM),
        clampOrDefault(width, TipCrackBounds.MIN_WIDTH_MM, TipCrackBounds.MAX_WIDTH_MM, TipCrackBounds.DEFAULT_WIDTH_MM),
        clampOrDefault(bore, TipCrackBounds.MIN_BORE_MM, TipCrackBounds.MAX_BORE_MM, TipCrackBounds.DEFAULT_BORE_MM)
    )

    /**
     * 从原始三量推断兜底情形：全 NaN 优先，其次负长、零膛径、超上限、低于下限。
     * 推断顺序为什么这样排：全 NaN 无法做任何比较，必须最先判；负长与零膛径是硬错误，
     * 先于量程判断；极巨与极微是软越界，最后归并。
     */
    fun inferKind(length: Double, width: Double, bore: Double): BlankKind {
        val finite = length.isFinite() && width.isFinite() && bore.isFinite()
        if (!finite) return BlankKind.ALL_NAN
        if (length < 0.0) return BlankKind.NEG_LENGTH
        if (bore == 0.0) return BlankKind.ZERO_BORE
        val over = length > TipCrackBounds.MAX_LENGTH_MM ||
            width > TipCrackBounds.MAX_WIDTH_MM ||
            bore > TipCrackBounds.MAX_BORE_MM
        if (over) return BlankKind.HUGE
        val under = length < TipCrackBounds.MIN_LENGTH_MM ||
            width < TipCrackBounds.MIN_WIDTH_MM ||
            bore < TipCrackBounds.MIN_BORE_MM
        if (under) return BlankKind.TINY
        return BlankKind.UNKNOWN
    }
}
