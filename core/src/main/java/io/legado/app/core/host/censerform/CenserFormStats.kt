package io.legado.app.core.host.censerform

import kotlin.math.max
import kotlin.math.min

/**
 * 炉形口径的运行统计。
 * 为什么做成不可变累加：每次 record 返回一份新快照，调用方拿到的都是当时截面，
 * 不会被后续调用改写，便于在多入口下核对历史结果。
 */
data class CenserFormStats(
    /** 累计 compute 调用次数。 */
    val totalCalls: Long = 0,
    /** 计算成功（errorCode == OK）的次数。 */
    val successCalls: Long = 0,
    /** 落在错误码上的次数。 */
    val errorCalls: Long = 0,
    /** 成功调用的通风比之和，用于求平均，不在此处保留逐条序列。 */
    val ratioSum: Double = 0.0,
    /** 历史最大散香半径，零初值表示尚无成功样本。 */
    val maxRadius: Double = 0.0,
    /** 历史最小散香半径，初值取正无穷由首次成功样本落定。 */
    val minRadius: Double = Double.POSITIVE_INFINITY,
    /** 成功调用的开孔总面积之和，用于核对通风口径。 */
    val areaSum: Double = 0.0,
    /** 按通风档位计数。 */
    val ventByBand: Map<VentBand, Long> = emptyMap(),
    /** 按燃速档位计数。 */
    val burnByBand: Map<BurnBand, Long> = emptyMap(),
    /** 按错误码分别计数，便于定位是容积、孔径还是孔数出问题。 */
    val errorByCode: Map<CenserFormError, Long> = emptyMap()
) {

    /**
     * 把一次输出并入统计，返回新快照。
     * 适用条件：只收录有限数值进求和与极值；错误样本只计次数，不污染均值口径。
     */
    fun record(out: CenserFormOutput): CenserFormStats {
        val nextTotal = totalCalls + 1
        val isOk = out.errorCode == CenserFormError.OK
        val nextSuccess = if (isOk) successCalls + 1 else successCalls
        val nextError = if (isOk) errorCalls else errorCalls + 1

        val nextRatioSum = if (isOk && out.ventilationRatio.isFinite()) {
            ratioSum + out.ventilationRatio
        } else {
            ratioSum
        }
        val nextAreaSum = if (isOk && out.totalArea.isFinite()) {
            areaSum + out.totalArea
        } else {
            areaSum
        }
        val nextMaxRadius = if (isOk && out.spreadRadius.isFinite()) {
            max(maxRadius, out.spreadRadius)
        } else {
            maxRadius
        }
        val nextMinRadius = if (isOk && out.spreadRadius.isFinite()) {
            min(minRadius, out.spreadRadius)
        } else {
            minRadius
        }

        val nextVentBand = if (isOk) {
            val key = out.ventBand
            ventByBand + (key to (ventByBand[key] ?: 0L) + 1L)
        } else {
            ventByBand
        }
        val nextBurnBand = if (isOk) {
            val key = out.burnBand
            burnByBand + (key to (burnByBand[key] ?: 0L) + 1L)
        } else {
            burnByBand
        }

        val codeBucket = out.errorCode
        val nextBucket = errorByCode + (codeBucket to (errorByCode[codeBucket] ?: 0L) + 1L)

        return copy(
            totalCalls = nextTotal,
            successCalls = nextSuccess,
            errorCalls = nextError,
            ratioSum = nextRatioSum,
            maxRadius = nextMaxRadius,
            minRadius = nextMinRadius,
            areaSum = nextAreaSum,
            ventByBand = nextVentBand,
            burnByBand = nextBurnBand,
            errorByCode = nextBucket
        )
    }

    /** 成功样本的平均通风比；尚无成功样本时返回 0，不抛除零异常。 */
    fun averageRatio(): Double {
        if (successCalls == 0L) return 0.0
        return ratioSum / successCalls
    }

    /** 成功样本的平均开孔面积；无样本返回 0。 */
    fun averageArea(): Double {
        if (successCalls == 0L) return 0.0
        return areaSum / successCalls
    }

    /** 成功率：成功次数占总调用的比例，总调用为零时取 0。 */
    fun successRate(): Double {
        if (totalCalls == 0L) return 0.0
        return successCalls.toDouble() / totalCalls
    }

    /** 指定错误码的累计次数；未出现过返回 0，统计调用方不必判空。 */
    fun countOf(code: CenserFormError): Long = errorByCode[code] ?: 0L

    /** 指定通风档位的命中次数；未出现过返回 0。 */
    fun countOf(band: VentBand): Long = ventByBand[band] ?: 0L

    /** 指定燃速档位的命中次数；未出现过返回 0。 */
    fun countOf(band: BurnBand): Long = burnByBand[band] ?: 0L

    /** 散香半径跨度：最大减最小；尚无两个成功样本时返回 0。 */
    fun radiusSpan(): Double {
        if (successCalls < 2L || !minRadius.isFinite()) return 0.0
        return maxRadius - minRadius
    }
}
