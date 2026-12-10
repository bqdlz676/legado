package io.legado.app.core.host.winecupform

/** 器量档位：按估算容积划分四档，仅作注记分类，档位边界写死便于跨样本对照。 */
enum class WinecupFormSize(val label: String) {
    /** 100 ml 以下：小盏量级。 */
    SMALL("小盏"),

    /** 100–500 ml：常杯量级。 */
    MEDIUM("常杯"),

    /** 500–1000 ml：大爵量级。 */
    LARGE("大爵"),

    /** 1000 ml 以上：巨樽量级。 */
    HUGE("巨樽");

    companion object {
        /** 档位边界（毫升）：左闭右开；100.0 归常杯，500.0 归大爵，1000.0 归巨樽。 */
        const val BOUND_SMALL: Double = 100.0
        const val BOUND_MEDIUM: Double = 500.0
        const val BOUND_LARGE: Double = 1000.0
    }
}

/** 汇总后的形制注记：档位 + 三项估算 + 满器倾倒时长估算。 */
data class WinecupFormSummary(
    val size: WinecupFormSize,
    val volumeMl: Double,
    val flowMlPerSec: Double,
    val pouringAngleDeg: Double,
    /** 按满器流速估算的倒空秒数；流速不可用时回落 0。 */
    val pourSeconds: Double,
    val note: String
)

/**
 * 形制 Stats：档位归类、样本对照、汇总统计。
 * 所有函数纯计算、无外部状态，同一输入重复调用结果一致（幂等）。
 */
class WinecupFormStats {

    /** 按容积落档；非法输出（容积 0）归入小盏并在注记标明，不抛异常。 */
    fun sizeOf(volumeMl: Double): WinecupFormSize = when {
        volumeMl < WinecupFormSize.BOUND_SMALL -> WinecupFormSize.SMALL
        volumeMl < WinecupFormSize.BOUND_MEDIUM -> WinecupFormSize.MEDIUM
        volumeMl < WinecupFormSize.BOUND_LARGE -> WinecupFormSize.LARGE
        else -> WinecupFormSize.HUGE
    }

    /** 生成单样本汇总：倒空时长 = 容积 / 流速；流速为 0 或负值时不做除法，回落 0。 */
    fun summarize(output: WinecupFormOutput): WinecupFormSummary {
        val size = sizeOf(output.volumeMl)
        val pourSeconds = if (output.flowMlPerSec > 0.0) output.volumeMl / output.flowMlPerSec else 0.0
        val note = if (output.errorCode == WinecupFormErrorCode.OK) output.note else output.note
        return WinecupFormSummary(
            size = size,
            volumeMl = output.volumeMl,
            flowMlPerSec = output.flowMlPerSec,
            pouringAngleDeg = output.pouringAngleDeg,
            pourSeconds = pourSeconds,
            note = note
        )
    }

    /** 按容积对照两件器物：a 大于 b 返回正序差值的符号，相等返回 0；不修改入参。 */
    fun compareByVolume(a: WinecupFormOutput, b: WinecupFormOutput): Int {
        return when {
            a.volumeMl > b.volumeMl -> 1
            a.volumeMl < b.volumeMl -> -1
            else -> 0
        }
    }

    /** 样本平均容积；空列表回落 0.0，避免除零。 */
    fun averageVolume(outputs: List<WinecupFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        var sum = 0.0
        for (item in outputs) sum += item.volumeMl
        return sum / outputs.size
    }

    /** 样本中最大容积；空列表回落 0.0。 */
    fun maxVolume(outputs: List<WinecupFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        return outputs.maxByOrNull { it.volumeMl }?.volumeMl ?: 0.0
    }

    /** 按档位计数，返回四档固定顺序的计数列表，便于注记表对照。 */
    fun countBySize(outputs: List<WinecupFormOutput>): Map<WinecupFormSize, Int> {
        val counter = HashMap<WinecupFormSize, Int>()
        for (size in WinecupFormSize.values()) counter[size] = 0
        for (item in outputs) {
            val size = sizeOf(item.volumeMl)
            counter[size] = (counter[size] ?: 0) + 1
        }
        return counter
    }

    /** 档位边界行：一档一行，标注上下界，与 [sizeOf] 同口径，供注记表逐行对照。 */
    data class WinecupFormSizeRow(
        val size: WinecupFormSize,
        val label: String,
        val lowerMl: Double,
        val upperMl: Double
    )

    /** 生成四档固定顺序的边界表；巨樽上界取无穷大，以正无穷表示。 */
    fun sizeTable(): List<WinecupFormSizeRow> = listOf(
        WinecupFormSizeRow(WinecupFormSize.SMALL, WinecupFormSize.SMALL.label, 0.0, WinecupFormSize.BOUND_SMALL),
        WinecupFormSizeRow(WinecupFormSize.MEDIUM, WinecupFormSize.MEDIUM.label, WinecupFormSize.BOUND_SMALL, WinecupFormSize.BOUND_MEDIUM),
        WinecupFormSizeRow(WinecupFormSize.LARGE, WinecupFormSize.LARGE.label, WinecupFormSize.BOUND_MEDIUM, WinecupFormSize.BOUND_LARGE),
        WinecupFormSizeRow(WinecupFormSize.HUGE, WinecupFormSize.HUGE.label, WinecupFormSize.BOUND_LARGE, Double.POSITIVE_INFINITY)
    )

    /** 样本容积中位数；空列表回落 0.0。偶数样本取中间两值均值，避免偏向某一侧。 */
    fun medianVolume(outputs: List<WinecupFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        val sorted = outputs.sortedBy { it.volumeMl }
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid].volumeMl
        else (sorted[mid - 1].volumeMl + sorted[mid].volumeMl) / 2.0
    }

    /** 样本最小容积；空列表回落 0.0。 */
    fun minVolume(outputs: List<WinecupFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        return outputs.minByOrNull { it.volumeMl }?.volumeMl ?: 0.0
    }

    /** 样本平均倒空时长；流速不可用的条目不计入，全不可用时回落 0.0。 */
    fun averagePourSeconds(outputs: List<WinecupFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        var sum = 0.0
        var counted = 0
        for (item in outputs) {
            if (item.flowMlPerSec > 0.0) {
                sum += item.volumeMl / item.flowMlPerSec
                counted += 1
            }
        }
        return if (counted == 0) 0.0 else sum / counted
    }

    /** 按器型计数：两种有效形态各占一项，便于看整批样本的器型分布。 */
    fun countByShape(outputs: List<WinecupFormOutput>): Map<WinecupFormShape, Int> {
        val counter = HashMap<WinecupFormShape, Int>()
        for (shape in WinecupFormShape.values()) counter[shape] = 0
        for (item in outputs) {
            counter[item.shape] = (counter[item.shape] ?: 0) + 1
        }
        return counter
    }

    /** 按档位分组：返回各档对应的样本列表，档内顺序保持入参原序（稳定分组）。 */
    fun groupBySize(outputs: List<WinecupFormOutput>): Map<WinecupFormSize, List<WinecupFormOutput>> {
        val groups = HashMap<WinecupFormSize, MutableList<WinecupFormOutput>>()
        for (size in WinecupFormSize.values()) groups[size] = mutableListOf()
        for (item in outputs) {
            groups[sizeOf(item.volumeMl)]?.add(item)
        }
        return groups
    }
}
