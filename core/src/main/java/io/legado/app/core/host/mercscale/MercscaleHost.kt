package io.legado.app.core.host.mercscale

/**
 * 缩放与比例尺宿主（纯 JVM，全程整数，禁 Double / Float / 小数字面量）。
 *
 * 换算口径（赤道 Web Mercator 地面分辨率）：
 * - 世界宽 worldPx = 256 << zoom；赤道每像素米数 = 地球周长 / worldPx（四舍五入整数）；
 * - 密度基准：以 96 dpi 为基准档，dpi 越高单屏像素越密，每像素代表地面越少，
 *   换算后每像素米数 = 赤道值 × 96 / dpi（整数除法）；
 * - 可视跨度米数 = 每像素米数 × 可视宽；比例尺在 100 / 200 / 500 米三档中，
 *   取与「目标条长对应地面米数」最接近的一档；比例尺像素长 = 档米数 / 每像素米数；
 * - 缩放档越界、dpi 非正、可视宽非正一律落 Failed，不夹紧；跨度不足 100 米落 Degraded。
 *
 * 溢出口径：每像素米数最大 156543，乘可视宽上限约 3.36e14，在 Long 安全域内；
 * 所有除法前先判除数非零（dpi / worldPx / 每像素米数三处分别兜底）。
 */
class MercscaleHost {

    /** 最近一次处置标记；常规 PLAIN，跨度偏窄 NARROW，非法 INVALID。 */
    var lastMark: MercscaleMark = MercscaleMark.PLAIN
        private set

    /** 最近一次宿主显式四态；初始 Empty。 */
    var stage: MercscaleStage = MercscaleStage.Empty
        private set

    /** 比例尺换算入口。 */
    fun calculate(input: MercscaleInput): MercscaleResult {
        if (input.zoom < MIN_ZOOM || input.zoom > MAX_ZOOM) {
            return fail(CODE_ZOOM, KEY_ZOOM, SUG_ZOOM, input.nowMs)
        }
        if (input.dpi <= 0) {
            return fail(CODE_DPI, KEY_DPI, SUG_DPI, input.nowMs)
        }
        if (input.viewWidth <= 0) {
            return fail(CODE_WIDTH, KEY_WIDTH, SUG_WIDTH, input.nowMs)
        }
        val world = BASE_TILE_PX.toLong() shl input.zoom
        val equatorial = roundDiv(EARTH_CIRCUM_M, world)
        val metersPerPixel = equatorial * BASELINE_DPI / input.dpi
        val viewSpanMeters = metersPerPixel * input.viewWidth
        val targetBarPx = input.viewWidth / BAR_DIVISOR
        val targetMeters = metersPerPixel * targetBarPx
        val barMeters = nearestBarMeter(targetMeters)
        val barPx = if (metersPerPixel == 0L) 0L else barMeters / metersPerPixel
        return if (viewSpanMeters < NARROW_SPAN_METERS) {
            stage = MercscaleStage.Degraded
            lastMark = MercscaleMark.NARROW
            MercscaleResult.Degraded(KEY_NARROW, SUG_NARROW, input.nowMs)
        } else {
            stage = MercscaleStage.Ready
            lastMark = MercscaleMark.PLAIN
            MercscaleResult.Ready(
                metersPerPixel = metersPerPixel,
                barMeters = barMeters,
                barPx = barPx,
                viewSpanMeters = viewSpanMeters,
                nowMs = input.nowMs,
            )
        }
    }

    /** 结果对应文案键：Ready 取标题键，其余取 reason 键。 */
    fun reasonOf(result: MercscaleResult): String = when (result) {
        is MercscaleResult.Ready -> KEY_OK_TITLE
        is MercscaleResult.Degraded -> result.reasonKey
        is MercscaleResult.Empty -> result.reasonKey
        is MercscaleResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：壳层按此渲染动作按钮。 */
    fun suggestionOf(result: MercscaleResult): String = when (result) {
        is MercscaleResult.Ready -> SUG_NONE
        is MercscaleResult.Degraded -> result.suggestionKey
        is MercscaleResult.Empty -> result.suggestionKey
        is MercscaleResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: MercscaleResult): Long = when (result) {
        is MercscaleResult.Ready -> result.nowMs
        is MercscaleResult.Degraded -> result.nowMs
        is MercscaleResult.Empty -> result.nowMs
        is MercscaleResult.Failed -> result.nowMs
    }

    private fun fail(code: Int, reasonKey: String, suggestionKey: String, nowMs: Long): MercscaleResult.Failed {
        stage = MercscaleStage.Failed
        lastMark = MercscaleMark.INVALID
        return MercscaleResult.Failed(code, reasonKey, suggestionKey, nowMs)
    }

    /** 四舍五入整数除法；除数为零兜底 0，不抛除零异常。 */
    private fun roundDiv(n: Long, d: Long): Long = if (d == 0L) 0L else (n + d / 2) / d

    /** 在 100 / 200 / 500 米三档中取与目标米数最接近者；并列时取较小档。 */
    private fun nearestBarMeter(targetMeters: Long): Int {
        var best = BAR_CANDIDATES[0]
        var bestDiff = absDiff(best, targetMeters)
        for (candidate in BAR_CANDIDATES) {
            val diff = absDiff(candidate, targetMeters)
            if (diff < bestDiff) {
                best = candidate
                bestDiff = diff
            }
        }
        return best
    }

    private fun absDiff(candidate: Int, target: Long): Long {
        val d = candidate.toLong() - target
        return if (d < 0L) -d else d
    }

    companion object {
        private const val MIN_ZOOM = 0
        private const val MAX_ZOOM = 20
        private const val BASE_TILE_PX = 256
        private const val BASELINE_DPI = 96
        private const val BAR_DIVISOR = 4
        private const val NARROW_SPAN_METERS = 100L

        /** 地球赤道周长（米）：WGS84 赤道周长 40075016 米，整数常量收口于此。 */
        private const val EARTH_CIRCUM_M = 40_075_016L

        private val BAR_CANDIDATES = intArrayOf(100, 200, 500)

        const val CODE_ZOOM = 1
        const val CODE_DPI = 2
        const val CODE_WIDTH = 3

        const val KEY_ZOOM = "merc.scale.zoom_out_of_range"
        const val KEY_DPI = "merc.scale.dpi_non_positive"
        const val KEY_WIDTH = "merc.scale.width_non_positive"
        const val KEY_NARROW = "merc.scale.narrow_span"
        const val KEY_OK_TITLE = "merc.scale.ok_title"
        const val KEY_OK_BODY = "merc.scale.ok_body"

        const val SUG_ZOOM = "merc.scale.sug_pick_zoom"
        const val SUG_DPI = "merc.scale.sug_check_dpi"
        const val SUG_WIDTH = "merc.scale.sug_check_width"
        const val SUG_NARROW = "merc.scale.sug_zoom_in"
        const val SUG_NONE = "merc.scale.sug_none"
    }
}
