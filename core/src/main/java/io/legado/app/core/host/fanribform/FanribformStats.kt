package io.legado.app.core.host.fanribform

/**
 * 形制台账汇总：对一批扇的估算结果做均摊、极值与错误码分布统计。
 * 适用条件：只汇总本宿主产出的结果；外部数值不混入，避免口径漂移。
 * 空台账返回零值报告，不返回 null，也不抛异常。
 */
class FanribformStats {

    /** 汇总报告：各累计量与极值都给零值兜底，调用方可直接展示。 */
    data class Report(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val validRatio: Double,
        val totalArcMm: Double,
        val averageArcMm: Double,
        val totalAreaSqMm: Double,
        val averageAreaSqMm: Double,
        val maxClosedMm: Double,
        val minClosedMm: Double,
        val errorTally: Map<Int, Int>,
    )

    /** 按条目台账汇总：条目自带输入与结果，能同时取骨长与折算值。 */
    fun summarize(entries: List<FanribformEntry>): Report {
        val valid = entries.filter { it.booked }
        val invalid = entries.filter { !it.booked }
        val errorTally = tallyErrors(entries)

        val totalArc = valid.sumOf { it.result.arcLengthMm }
        val totalArea = valid.sumOf { it.result.paperAreaSqMm }
        val closedList = valid.map { it.result.closedThicknessMm }

        return Report(
            total = entries.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            validRatio = ratio(valid.size, entries.size),
            totalArcMm = totalArc,
            averageArcMm = average(totalArc, valid.size),
            totalAreaSqMm = totalArea,
            averageAreaSqMm = average(totalArea, valid.size),
            maxClosedMm = closedList.maxOrNull() ?: 0.0,
            minClosedMm = closedList.minOrNull() ?: 0.0,
            errorTally = errorTally,
        )
    }

    /** 只给结果列表时的轻量汇总：取不到骨长，只统计结果三件数值。 */
    fun summarizeResults(results: List<FanribformResult>): Report {
        val entries = results.map {
            FanribformEntry(
                label = "",
                input = FanribformInput(0, 0.0, 0.0),
                result = it,
            )
        }
        return summarize(entries)
    }

    /** 错误码分布：同一码聚成一类，便于分册登记返修原因。 */
    private fun tallyErrors(entries: List<FanribformEntry>): Map<Int, Int> {
        val tally = HashMap<Int, Int>()
        for (entry in entries) {
            val code = entry.result.errorCode
            tally[code] = (tally[code] ?: 0) + 1
        }
        return tally
    }

    /** 均摊：分母为零回零，禁止除零；分子也为非负累计量。 */
    private fun average(total: Double, count: Int): Double {
        if (count <= 0) return 0.0
        return total / count.toDouble()
    }

    /** 成立占比：分母为零回零；占比落在 [0,1]。 */
    private fun ratio(part: Int, whole: Int): Double {
        if (whole <= 0) return 0.0
        return part.toDouble() / whole.toDouble()
    }

    /** 骨长均值：只取有效条目；空台账回零。 */
    fun averageBoneLength(entries: List<FanribformEntry>): Double {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return 0.0
        val sum = valid.sumOf { it.input.boneLengthMm }
        return sum / valid.size.toDouble()
    }

    /** 骨数均值：排料时估算一束要用多少股；无效条目不计入。 */
    fun averageBoneCount(entries: List<FanribformEntry>): Double {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return 0.0
        val sum = valid.sumOf { it.input.boneCount }
        return sum / valid.size.toDouble()
    }

    /** 面积最大的一把：返回条目本身，取不到回 null 由调用方判空。 */
    fun largestArea(entries: List<FanribformEntry>): FanribformEntry? {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return null
        return valid.maxByOrNull { it.result.paperAreaSqMm }
    }

    /** 收合最薄的一把：用于比对束料粗细；空台账回 null。 */
    fun thinnestBundle(entries: List<FanribformEntry>): FanribformEntry? {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return null
        return valid.minByOrNull { it.result.closedThicknessMm }
    }

    /** 按错误码取条目：返修时一类一类拉清单。 */
    fun entriesByError(entries: List<FanribformEntry>, code: Int): List<FanribformEntry> {
        return entries.filter { it.result.errorCode == code }
    }

    /** 有效条目的弧长清单：供单独复算，不复制结果对象，只读引用。 */
    fun validArcList(entries: List<FanribformEntry>): List<Double> {
        return entries.filter { it.booked }.map { it.result.arcLengthMm }
    }

    /** 有效条目的用纸面积清单：采购按此汇总，不混入无效估算。 */
    fun validAreaList(entries: List<FanribformEntry>): List<Double> {
        return entries.filter { it.booked }.map { it.result.paperAreaSqMm }
    }

    /** 收合厚度合计：一摞束料的总厚，叠放架位时用。 */
    fun totalClosedThickness(entries: List<FanribformEntry>): Double {
        return entries.filter { it.booked }.sumOf { it.result.closedThicknessMm }
    }

    /** 收合厚度均值：看这批扇束的普遍粗细；空台账回零。 */
    fun averageClosedThickness(entries: List<FanribformEntry>): Double {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return 0.0
        return totalClosedThickness(entries) / valid.size.toDouble()
    }

    /** 弧长最大的条目：排料时先看展面最宽的一把。 */
    fun widestArc(entries: List<FanribformEntry>): FanribformEntry? {
        val valid = entries.filter { it.booked }
        if (valid.isEmpty()) return null
        return valid.maxByOrNull { it.result.arcLengthMm }
    }

    /** 每股分摊面积：总用纸面积除以总骨数；骨数为零回零。 */
    fun areaPerBone(entries: List<FanribformEntry>): Double {
        val valid = entries.filter { it.booked }
        val bones = valid.sumOf { it.input.boneCount }
        if (bones <= 0) return 0.0
        val area = valid.sumOf { it.result.paperAreaSqMm }
        return area / bones.toDouble()
    }

    /** 骨长分档：短（<100）、中（100–250）、长（>250），按档归集条目。 */
    fun groupByLengthBand(entries: List<FanribformEntry>): Map<String, List<FanribformEntry>> {
        val groups = HashMap<String, MutableList<FanribformEntry>>()
        for (entry in entries.filter { it.booked }) {
            val band = when {
                entry.input.boneLengthMm < 100.0 -> "short"
                entry.input.boneLengthMm <= 250.0 -> "middle"
                else -> "long"
            }
            groups.getOrPut(band) { ArrayList() }.add(entry)
        }
        return groups
    }

    /** 有效条目标签清单：台账列名时直读，不带无效条目。 */
    fun validLabels(entries: List<FanribformEntry>): List<String> {
        return entries.filter { it.booked }.map { it.label }
    }

    /** 错误码释义对照：把错误码分布翻成中文原因，展示层直读。 */
    fun errorReasons(tally: Map<Int, Int>): Map<String, Int> {
        return tally.entries.associate { (code, count) ->
            fanribformReason(code) to count
        }
    }
}
