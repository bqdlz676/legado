package io.legado.app.core.host.papercutform

/**
 * 形制汇总统计：对一批 PapercutFormResult 做计数、均值与分档。
 * 所有比值都先兜底分母为零，避免空样本时除零崩溃；失败样本不计入均值。
 */

/** 汇总出参：保留样本总量、成功/失败计数、均值与极值，失败按错误码分组留痕。 */
data class FormSummary(
    // 样本总数：含成功与失败两类，空样本为 0。
    val total: Int,
    // 形制推算成功的样本数。
    val okCount: Int,
    // 形制推算失败的样本数。
    val failCount: Int,
    // 成功样本的平均展开面积，平方毫米；无成功样本时为 0。
    val avgAreaMm2: Double,
    // 成功样本的平均可剪弧长，毫米；无成功样本时为 0。
    val avgArcMm: Double,
    // 成功样本的平均叠层总厚，毫米；无成功样本时为 0。
    val avgThicknessMm: Double,
    // 成功样本中的最大可剪弧长，毫米；无成功样本时为 0。
    val maxArcMm: Double,
    // 错误码到失败条数的映射；成功样本不进此表。
    val failByCode: Map<Int, Int>
)

/** 形制汇总宿主：纯函数聚合，不持有可变状态，重复汇总同一列表结果一致。 */
class PapercutFormStats {

    /** 安全比值：分母为零时返回 0，避免空样本除零；适用条件：占比、合格率类统计。 */
    fun safeRatio(part: Int, whole: Int): Double {
        // whole 为 0 时没有可比的基准，直接归零而不是抛算术异常。
        if (whole <= 0) return 0.0
        // 分母为正才做除法；结果落在 [0,1] 区间。
        return part.toDouble() / whole.toDouble()
    }

    /** 面积分档：按平方毫米把纸样归为小件、中件、大件，档距对应窗花、窗格、幅面三类常见尺寸。 */
    fun areaBand(areaMm2: Double): String {
        // 零或负值不参与分档，归为待定，避免把失败哨兵值误读成大件。
        if (areaMm2 <= 0.0) return "待定"
        // 一千平方毫米以下为小件：约 A6 见方，适合窗花、吊钱。
        if (areaMm2 < 1_000.0) return "小件"
        // 一万平方毫米以下为中件：约 A5 幅面，适合窗格、团花。
        if (areaMm2 < 10_000.0) return "中件"
        // 其余为大件：横幅或装饰幅面。
        return "大件"
    }

    /** 厚度分档：按叠层总厚毫米数归为薄叠、常叠、厚叠，档距对应手工可剪的手感区间。 */
    fun thicknessBand(thicknessMm: Double): String {
        // 零或负值同样归待定，与面积分档口径保持一致。
        if (thicknessMm <= 0.0) return "待定"
        // 1 毫米以下为薄叠：单层或少层，细镂省力。
        if (thicknessMm < 1.0) return "薄叠"
        // 3 毫米以下为常叠：常规多层剪纸的常见厚度。
        if (thicknessMm < 3.0) return "常叠"
        // 其余为厚叠：层数多，揭离阶段需防粘连。
        return "厚叠"
    }

    /** 汇总一批形制结果：失败样本只计错误码，不污染面积、弧长、厚度均值。 */
    fun summarize(results: List<PapercutFormResult>): FormSummary {
        // 空列表直接返回全零汇总；适用条件：上游尚未喂入样本的空态页面。
        if (results.isEmpty()) {
            return FormSummary(0, 0, 0, 0.0, 0.0, 0.0, 0.0, emptyMap())
        }
        // 成功样本单独收集：均值只在成功集合上计算，避免哨兵零值拉低均值。
        val okList = results.filter { it.ok }
        val failList = results.filter { !it.ok }
        // 成功计数与失败计数之和必须等于总数；此处直接从清单推导，不另设可变计数器。
        val okCount = okList.size
        val failCount = failList.size
        // 平均面积：成功面积之和除以成功条数；条数为零时由 safeRatio 兜底为 0。
        val avgArea = safeDoubleSum(okList.map { it.unfoldedAreaMm2 })
        // 平均弧长：口径与平均面积一致，取成功样本集合。
        val avgArc = safeDoubleSum(okList.map { it.cuttableArcMm })
        // 平均厚度：叠层总厚的均值，反映整批纸样的层数偏重。
        val avgThickness = safeDoubleSum(okList.map { it.foldedThicknessMm })
        // 最大弧长：无成功样本时 maxOf 不适用，先判空再取极值。
        val maxArc = if (okList.isEmpty()) 0.0 else okList.maxOf { it.cuttableArcMm }
        // 失败分组：按错误码累加条数，便于台账定位哪一类越界最多。
        val failByCode = failList.groupingBy { it.code }.eachCount()
        // 汇总对象一次组装完成；字段口径与 FormSummary 注释一一对应。
        return FormSummary(
            total = results.size,
            okCount = okCount,
            failCount = failCount,
            avgAreaMm2 = avgArea,
            avgArcMm = avgArc,
            avgThicknessMm = avgThickness,
            maxArcMm = maxArc,
            failByCode = failByCode
        )
    }

    /** 求和后取均值的内部工具：空列表返 0，非空则除以条数；避免每个指标重复写除零判断。 */
    private fun safeDoubleSum(values: List<Double>): Double {
        // 空集合无均值可言，返哨兵零；与 FormSummary 空样本口径一致。
        if (values.isEmpty()) return 0.0
        // 求和后除以条数；条数已确认大于零，不存在除零。
        return values.sum() / values.size
    }

    /** 统计某一错误码的失败条数；供测试与台账单独核对单项越界分布。 */
    fun countByCode(results: List<PapercutFormResult>, code: Int): Int {
        // 只数失败样本中错误码匹配的条目；成功样本 code 为 OK，不会误入。
        return results.count { !it.ok && it.code == code }
    }

    /** 合格率：成功样本占总数的比值；分母为零由 safeRatio 兜底，返 0。 */
    fun passRatio(results: List<PapercutFormResult>): Double {
        // 分子取成功条数，分母取总条数；空批次返 0 而不是 100%。
        return safeRatio(results.count { it.ok }, results.size)
    }

    /** 层数分档：按折后层数归为单层、少层、多层；档距对应揭离阶段的粘连风险递增。 */
    fun layerBand(layers: Int): String {
        // 非正层数归待定，与面积、厚度分档口径一致。
        if (layers <= 0) return "待定"
        // 1 层为单层：无叠层，不存在揭离粘连。
        if (layers == 1) return "单层"
        // 2 到 4 层为少层：常规窗花叠法。
        if (layers <= 4) return "少层"
        // 其余为多层：厚叠易粘连，揭离需逐页松纸。
        return "多层"
    }

    /** 面积分档分布：统计一批结果落在小件、中件、大件、待定的条数；失败样本进待定。 */
    fun areaBandDistribution(results: List<PapercutFormResult>): Map<String, Int> {
        // 分档按叠剪后手中持有的折后 footprint（展开面积 / 层数）；失败样本层数为零，统一落待定。
        return results.groupingBy { r ->
            if (!r.ok || r.layerCount <= 0) {
                "待定"
            } else {
                areaBand(r.unfoldedAreaMm2 / r.layerCount)
            }
        }.eachCount()
    }

    /** 厚度分档分布：口径与面积分布一致，失败样本的零厚度落待定。 */
    fun thicknessBandDistribution(results: List<PapercutFormResult>): Map<String, Int> {
        // 按叠层总厚分档计数，便于台账看出整批纸样的层数偏重。
        return results.groupingBy { thicknessBand(it.foldedThicknessMm) }.eachCount()
    }

    /** 两条结果比厚：a 叠层总厚大于 b 则为 true；任一失败按不更厚处理，避免哨兵零值干扰比较。 */
    fun heavierThan(a: PapercutFormResult, b: PapercutFormResult): Boolean {
        // 失败结果不参与厚度比较；两条都成功才比较真实厚度。
        if (!a.ok || !b.ok) return false
        return a.foldedThicknessMm > b.foldedThicknessMm
    }

    /** 两条结果比幅：a 展开面积大于 b 则为 true；口径与 heavierThan 对称。 */
    fun largerThan(a: PapercutFormResult, b: PapercutFormResult): Boolean {
        // 同样先排除失败样本；成功样本之间比面积。
        if (!a.ok || !b.ok) return false
        return a.unfoldedAreaMm2 > b.unfoldedAreaMm2
    }

    /** 平均层数：成功样本折后层数的均值；空成功集合返零。 */
    fun avgLayerCount(results: List<PapercutFormResult>): Double {
        // 先筛成功样本；失败样本层数为哨兵零，不计入均值。
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return 0.0
        return okList.map { it.layerCount }.sum().toDouble() / okList.size
    }

    /** 层数分档分布：与面积、厚度分布同口径，失败样本落待定。 */
    fun layerBandDistribution(results: List<PapercutFormResult>): Map<String, Int> {
        // 按层数档分组计数，台账可直观看出单层/少层/多层各占多少。
        return results.groupingBy { layerBand(it.layerCount) }.eachCount()
    }
}
