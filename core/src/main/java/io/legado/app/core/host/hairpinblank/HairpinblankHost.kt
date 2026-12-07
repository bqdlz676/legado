package io.legado.app.core.host.hairpinblank

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 空态兜底宿主：纯函数，任何输入都返确定对象，不抛异常、不出 null。
 * 阈值写死在 companion：极巨取 1e15（超过后容积连乘易溢出），极微取 1e-9
 *（低于后几何量在浮点下与零不可分，按可忽略处理）。
 */
class HairpinblankHost {

    /**
     * 体检主入口。
     * 归因顺序：全 NaN → 非有限(无穷) → 负径 → 负高 → 空尺寸 → 零格数 → 极巨 → 极微 → 健康。
     * 先抓全 NaN 是因为 NaN 参与任何大小比较都为假，必须最先隔离；
     * 负值先于零值判定，避免负径被空尺寸档吞掉。
     */
    fun inspect(diameter: Double, height: Double, cells: Int, filledVolume: Double): HairpinblankModel {
        val allNaN = diameter.isNaN() && height.isNaN() && filledVolume.isNaN()
        if (allNaN) {
            return guard(HairpinGuard.AllNaN, diameter, height, cells, filledVolume, "尺寸与填入量全为 NaN")
        }
        if (!isFiniteSet(diameter, height, filledVolume)) {
            // 单值无穷：并入极巨档兜底，输出截断为有限值，不把 Infinity 流出
            return guard(HairpinGuard.ExtremeHuge, diameter, height, cells, filledVolume, "含无穷值按极巨处理")
        }
        if (diameter < 0.0) {
            return guard(HairpinGuard.NegativeDiameter, diameter, height, cells, filledVolume, "直径为负")
        }
        if (height < 0.0) {
            return guard(HairpinGuard.NegativeHeight, diameter, height, cells, filledVolume, "高度为负")
        }
        if (diameter == 0.0 && height == 0.0) {
            return guard(HairpinGuard.EmptySize, diameter, height, cells, filledVolume, "径高皆为空尺寸")
        }
        if (cells <= 0) {
            return guard(HairpinGuard.ZeroCells, diameter, height, cells, filledVolume, "格数非正")
        }
        if (isHuge(diameter) || isHuge(height) || isHuge(filledVolume)) {
            return guard(HairpinGuard.ExtremeHuge, diameter, height, cells, filledVolume, "数值超出极巨阈值")
        }
        if (isTiny(diameter) || isTiny(height) || isTiny(filledVolume)) {
            return guard(HairpinGuard.ExtremeTiny, diameter, height, cells, filledVolume, "数值低于极微阈值")
        }

        val radius = diameter / 2.0
        val total = PI * radius * radius * height
        val cell = total / cells
        val ratio = if (total == 0.0) 0.0 else filledVolume / total
        return HairpinblankModel(
            stage = HairpinblankStage.Ready,
            guard = HairpinGuard.Healthy,
            diameter = diameter,
            height = height,
            cells = cells,
            filledVolume = filledVolume,
            totalVolume = total,
            cellVolume = cell,
            fillRatio = ratio,
            safe = true,
            message = "ok"
        )
    }

    /** 批量体检：逐条透传，单条异常不影响其余条目。 */
    fun inspectAll(inputs: List<Quad>): List<HairpinblankModel> {
        return inputs.map { inspect(it.diameter, it.height, it.cells, it.filledVolume) }
    }

    /** 健康判定：对外复用 safe 标记，避免上层重复判档。 */
    fun isSafe(model: HairpinblankModel): Boolean = model.safe

    /** 档名中文直查：供空态页与日志直接展示，未登记档回退"未分类"。 */
    fun guardLabel(guard: HairpinGuard): String {
        return when (guard) {
            HairpinGuard.Healthy -> "健康"
            HairpinGuard.EmptySize -> "空尺寸"
            HairpinGuard.ZeroCells -> "零格数"
            HairpinGuard.NegativeDiameter -> "负径"
            HairpinGuard.NegativeHeight -> "负高"
            HairpinGuard.AllNaN -> "全 NaN"
            HairpinGuard.ExtremeHuge -> "极巨"
            HairpinGuard.ExtremeTiny -> "极微"
        }
    }

    /** 修复建议：按档给出可执行的兜底方向，不自动改写原始入参。 */
    fun repairHint(guard: HairpinGuard): String {
        return when (guard) {
            HairpinGuard.Healthy -> "无需处理"
            HairpinGuard.EmptySize -> "补录妆器直径与高度"
            HairpinGuard.ZeroCells -> "补录正整数分格数"
            HairpinGuard.NegativeDiameter -> "将直径改为正值"
            HairpinGuard.NegativeHeight -> "将高度改为正值"
            HairpinGuard.AllNaN -> "清除 NaN 后重新填入实测尺寸"
            HairpinGuard.ExtremeHuge -> "折算量级后再录入，避免容积溢出"
            HairpinGuard.ExtremeTiny -> "核对是否漏记单位，按最小可测量录入"
        }
    }

    /**
     * 严重度 0..3：健康 0；空尺寸 / 零格数属缺录 1；负径 / 负高属符号错 2；
     * 全 NaN / 极巨 / 极微属数值不可用 3。严重度供上层排序待修队列。
     */
    fun severity(guard: HairpinGuard): Int {
        return when (guard) {
            HairpinGuard.Healthy -> 0
            HairpinGuard.EmptySize, HairpinGuard.ZeroCells -> 1
            HairpinGuard.NegativeDiameter, HairpinGuard.NegativeHeight -> 2
            HairpinGuard.AllNaN, HairpinGuard.ExtremeHuge, HairpinGuard.ExtremeTiny -> 3
        }
    }

    /** 单值兜底换算：NaN / 无穷归 0，有限值原样返回，保证流出字段全有限。 */
    fun coerce(value: Double): Double = if (value.isFinite()) value else 0.0

    /** 批量档位列表示：只取兜底档，供待修清单逐条列出。 */
    fun faultyGuards(models: List<HairpinblankModel>): List<HairpinGuard> {
        return models.filter { !it.safe }.map { it.guard }
    }

    /** 批量最高严重度：全健康返 0，供列表头显示最急待修项。 */
    fun worstSeverity(models: List<HairpinblankModel>): Int {
        return models.filter { !it.safe }.maxOfOrNull { severity(it.guard) } ?: 0
    }

    private fun guard(
        g: HairpinGuard,
        diameter: Double,
        height: Double,
        cells: Int,
        filledVolume: Double,
        message: String
    ): HairpinblankModel {
        // 兜底条目的原始值先去 NaN / 无穷再落库，容积与比率归零，保证全字段有限。
        val d = coerce(diameter)
        val h = coerce(height)
        val f = coerce(filledVolume)
        return HairpinblankModel(
            stage = HairpinblankStage.Failed,
            guard = g,
            diameter = d,
            height = h,
            cells = cells,
            filledVolume = f,
            totalVolume = 0.0,
            cellVolume = 0.0,
            fillRatio = 0.0,
            safe = false,
            message = message
        )
    }

    /** 极巨判定对外直查：供上层在录入前预筛超量级数值。 */
    fun isHugeValue(value: Double): Boolean = value.isFinite() && abs(value) > HUGE

    /** 极微判定对外直查：正值低于阈值才算，零与负值不归极微。 */
    fun isTinyValue(value: Double): Boolean = value > 0.0 && value < TINY

    /** 阈值对直查：返 (极巨阈值, 极微阈值)，供设置页展示当前兜底口径。 */
    fun tolerance(): Pair<Double, Double> = HUGE to TINY

    /** 三值兜底换算：去 NaN / 无穷后返有限三元组，供落库前统一清洗。 */
    fun coerceAll(diameter: Double, height: Double, filledVolume: Double): Triple<Double, Double, Double> {
        return Triple(coerce(diameter), coerce(height), coerce(filledVolume))
    }

    /** 是否待修：兜底档即待修，健康档无需处理。 */
    fun needsRepair(model: HairpinblankModel): Boolean = !model.safe

    /** 一行中文摘要：档名加修复方向，供列表行内直接展示。 */
    fun formatLine(model: HairpinblankModel): String {
        return guardLabel(model.guard) + "：" + repairHint(model.guard)
    }

    /** 待修计划：按兜底档聚合计数，健康档不列入计划。 */
    fun repairPlan(models: List<HairpinblankModel>): Map<HairpinGuard, Int> {
        return models.filter { !it.safe }.groupingBy { it.guard }.eachCount()
    }

    /** 严重度中文：0 无碍 / 1 缺录 / 2 符号错 / 3 数值不可用，供待修队列分级展示。 */
    fun severityLabel(guard: HairpinGuard): String {
        return when (severity(guard)) {
            0 -> "无碍"
            1 -> "缺录"
            2 -> "符号错"
            else -> "数值不可用"
        }
    }

    /** 整批是否全安全：无一条兜底才返真，供批量放行判断。 */
    fun allSafe(models: List<HairpinblankModel>): Boolean = models.all { it.safe }

    private fun isHuge(value: Double): Boolean = abs(value) > HUGE

    private fun isTiny(value: Double): Boolean = value > 0.0 && value < TINY

    private fun isFiniteSet(vararg values: Double): Boolean = values.all { it.isFinite() }

    /** 批量入参载体：避免 inspectAll 拖长参数表，字段语义与单条一致。 */
    data class Quad(
        val diameter: Double,
        val height: Double,
        val cells: Int,
        val filledVolume: Double
    )

    companion object {
        /** 极巨阈值：径高填量任一超过即兜底，防止容积连乘溢出。 */
        const val HUGE = 1e15
        /** 极微阈值：正值低于此即按可忽略兜底，避免浮点噪声撑起伪容积。 */
        const val TINY = 1e-9
    }
}
