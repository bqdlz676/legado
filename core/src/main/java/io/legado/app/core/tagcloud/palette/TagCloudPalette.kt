package io.legado.app.core.tagcloud.palette

import io.legado.app.core.quotecanvas.palette.hslToRgb
import kotlin.math.min

/**
 * 标签云「热度色阶」纯规则内核（纯 JVM，零平台依赖，可单测）。
 *
 * 为什么归 core：本件只回答「每条标签按权重 / 热度落哪一档色、ARGB 是多少」，出数值不出
 * 位图；不读主题、不读时钟、不读存储。HSL→RGB 换算**复用**既有内核
 * `io.legado.app.core.quotecanvas.palette.hslToRgb`（同模块 internal 工具，纯数值、确定性
 * 可复现），本件不再自写一套 HSL 换算；饱和度 / 明度 / 色相的合法性闸由本件补齐。
 *
 * 〔色阶口径·冻结〕
 * - 权重先做 min-max 归一化压到 [0,1]；极差为 0（全同权重 / 单标签）归一值取 0.5，落中位
 *   色，避免并列样本被除零退化成最冷端。
 * - 归一值按档数线性分档，档下标夹紧到 [0, tierCount-1]；热度位置在色板 stops 之间线性
 *   插值取 HSL，再交复用工具转 ARGB。
 * - 色板 stops 按 heat 升序排列；区间内插值，两端分别夹紧到首 / 末 stop。色相按线性插值，
 *   stops 由接线层在同一色相邻域内选取，不做环向最短弧插值。
 *
 * 〔边界口径·冻结〕色板为空、stop 参数非法、权重为负（含非有限值）、空集各有封闭
 * [PaletteResult] 分支；禁 `null` 兜底、禁抛异常、禁静默把负权当 0 上色。
 */
object TagCloudPalette {

    /**
     * 默认热度色板：冷端石青 → 中位墨 → 热端落文金，对齐 P1 色板（墨 / 石青 / 落文金），
     * 禁紫靛。数值为兜底观感口径，接线层可另传 stops 覆写。
     */
    val DEFAULT_RAMP: List<PaletteStop> = listOf(
        PaletteStop(heat = 0.0, hue = 210.0, saturation = 0.28, lightness = 0.42, label = "石青"),
        PaletteStop(heat = 0.5, hue = 220.0, saturation = 0.05, lightness = 0.25, label = "墨"),
        PaletteStop(heat = 1.0, hue = 42.0, saturation = 0.62, lightness = 0.45, label = "落文金"),
    )

    /**
     * 色板 stops：一条热度锚点的 HSL 参数。
     *
     * @param heat 热度位置，须在 [0,1]；0 最冷，1 最热
     * @param hue 色相，须在 [0,360)
     * @param saturation 饱和度，须在 [0,1]
     * @param lightness 明度，须在 [0,1]
     * @param label 色位人读名，供接线层回源核对
     */
    data class PaletteStop(
        val heat: Double,
        val hue: Double,
        val saturation: Double,
        val lightness: Double,
        val label: String,
    )

    /**
     * 一条标签的配色结论。
     *
     * @param index 入参原序号（0 起），供接线层按名回贴
     * @param weight 原始权重（未归一）
     * @param heatT 归一化热度位置 [0,1]
     * @param tierIndex 分档下标（0 起）
     * @param argb 复用 HSL→RGB 工具得出的 ARGB 纯 Int
     * @param stopLabel 命中 / 插值邻接的色位名
     */
    data class ColorAssignment(
        val index: Int,
        val weight: Double,
        val heatT: Double,
        val tierIndex: Int,
        val argb: Int,
        val stopLabel: String,
    )

    /**
     * 配色封闭结果：成阶与四类拒绝态，穷尽无遗漏。
     */
    sealed class PaletteResult {

        /**
         * 成阶态：每条权重落到确定色阶。
         *
         * @param assignments 配色结论列表（入参序）
         * @param rampSize 本次使用的色板 stop 数
         * @param tierCount 本次分档数
         * @param allEqual 权重是否全同（全同落中位色，留痕可查）
         */
        data class Assigned(
            val assignments: List<ColorAssignment>,
            val rampSize: Int,
            val tierCount: Int,
            val allEqual: Boolean,
        ) : PaletteResult()

        /** 色板为空：无 stop 可取；不猜默认色板顶上。 */
        data class EmptyPalette(val reason: String) : PaletteResult()

        /** stop 参数非法：色相 / 饱和度 / 明度 / 热度非有限或越界，或档数 ≤ 0；不就近夹取。 */
        data class InvalidStops(val reason: String) : PaletteResult()

        /** 权重为负（含 NaN / 无穷）：脏数据不上色；不静默钳零成最低端。 */
        data class NegativeWeight(val reason: String) : PaletteResult()

        /** 无权重态：入参集合为空。 */
        data class EmptyInput(val reason: String) : PaletteResult()
    }

    /**
     * 按权重序列求解热度色阶。
     *
     * 校验顺序固定：色板闸 → stop 合法性闸 → 空集闸 → 负权闸 → 归一化分档插值。顺序写死
     * 保证同输入两次走同一分支；纯函数，不就地修改入参，同一入参两次调用逐项相等。
     *
     * @param weights 权重序列；负数 / 非有限值落 [PaletteResult.NegativeWeight]
     * @param stops 色板锚点；不传走 [DEFAULT_RAMP]
     * @param tierCount 分档数，须 > 0；不传按 stop 数
     */
    fun assign(
        weights: List<Double>,
        stops: List<PaletteStop> = DEFAULT_RAMP,
        tierCount: Int = stops.size,
    ): PaletteResult {
        // ① 色板闸：空表无锚点可插值。
        if (stops.isEmpty()) {
            return PaletteResult.EmptyPalette("色板为空：无 stop 可插值；须传入至少一条热度锚点")
        }

        // ② stop 合法性闸：各分量有限且落在区间内；档数必须为正。
        if (tierCount <= 0) {
            return PaletteResult.InvalidStops("分档数为非正值：$tierCount（须 > 0）")
        }
        val badStop = stops.firstOrNull {
            !it.heat.isFinite() || it.heat < 0.0 || it.heat > 1.0 ||
                !it.hue.isFinite() || it.hue < 0.0 || it.hue >= 360.0 ||
                !it.saturation.isFinite() || it.saturation < 0.0 || it.saturation > 1.0 ||
                !it.lightness.isFinite() || it.lightness < 0.0 || it.lightness > 1.0
        }
        if (badStop != null) {
            return PaletteResult.InvalidStops(
                "stop「${badStop.label}」参数越界：heat=${badStop.heat}, hue=${badStop.hue}, " +
                    "sat=${badStop.saturation}, light=${badStop.lightness}" +
                    "（heat/[0,1]，hue/[0,360)，sat/light/[0,1]）；不就近夹取",
            )
        }

        // ③ 空集闸。
        if (weights.isEmpty()) {
            return PaletteResult.EmptyInput("权重集为空，无可上色标签")
        }

        // ④ 负权闸：负数与非有限值都不上色，交上层清洗后重算。
        val badWeight = weights.firstOrNull { !it.isFinite() || it < 0.0 }
        if (badWeight != null) {
            return PaletteResult.NegativeWeight(
                "权重为负或非有限值：$badWeight（须为有限非负）；不钳零成最低端色",
            )
        }

        val minWeight = weights.min()
        val maxWeight = weights.max()
        val allEqual = maxWeight == minWeight
        val sortedStops = stops.sortedBy { it.heat }

        val assignments = weights.mapIndexed { index, weight ->
            val t = if (allEqual) 0.5 else {
                ((weight - minWeight) / (maxWeight - minWeight)).coerceIn(0.0, 1.0)
            }
            val tierIndex = min((t * tierCount).toInt(), tierCount - 1)
            val (hue, sat, light, label) = sampleRamp(sortedStops, t)
            // 复用既有 HSL→ARGB 换算：h/s/l 均 0..1，工具内部归一化色相。
            val argb = hslToRgb(
                (hue / 360.0).toFloat(),
                sat.toFloat(),
                light.toFloat(),
            )
            ColorAssignment(
                index = index,
                weight = weight,
                heatT = t,
                tierIndex = tierIndex,
                argb = argb,
                stopLabel = label,
            )
        }

        return PaletteResult.Assigned(
            assignments = assignments,
            rampSize = sortedStops.size,
            tierCount = tierCount,
            allEqual = allEqual,
        )
    }

    /**
     * 在排序后的 stops 上按热度 t 线性插值取 HSL。
     *
     * 区间查找：t 低于首锚点取首条，高于末锚点取末条；落在两条之间按比例插值。色相线性
     * 插值，stops 须在同一色相邻域选取（见类口径）。
     */
    private fun sampleRamp(stops: List<PaletteStop>, t: Double): RampSample {
        if (t <= stops.first().heat) return stops.first().toSample()
        if (t >= stops.last().heat) return stops.last().toSample()

        for (i in 0 until stops.size - 1) {
            val a = stops[i]
            val b = stops[i + 1]
            if (t >= a.heat && t <= b.heat) {
                val span = b.heat - a.heat
                val f = if (span == 0.0) 0.0 else (t - a.heat) / span
                return RampSample(
                    hue = lerp(a.hue, b.hue, f),
                    saturation = lerp(a.saturation, b.saturation, f),
                    lightness = lerp(a.lightness, b.lightness, f),
                    label = if (f < 0.5) a.label else b.label,
                )
            }
        }
        return stops.last().toSample()
    }

    /** 线性插值；两端夹紧口径下 f 已在 [0,1]。 */
    private fun lerp(from: Double, to: Double, f: Double): Double = from + (to - from) * f

    /** stop 转插值样本私有收口。 */
    private fun PaletteStop.toSample(): RampSample =
        RampSample(hue, saturation, lightness, label)

    /** 插值样本私有收口：HSL 三分量 + 色位名。 */
    private data class RampSample(
        val hue: Double,
        val saturation: Double,
        val lightness: Double,
        val label: String,
    )
}
