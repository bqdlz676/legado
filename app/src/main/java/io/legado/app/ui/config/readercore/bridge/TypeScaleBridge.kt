package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.typescale.TypescaleEvent
import io.legado.app.core.host.typescale.TypescaleHost
import io.legado.app.core.host.typescale.TypescaleHostState
import io.legado.app.core.host.typescale.TypescaleMark
import io.legado.app.core.host.typescale.TypescaleResult
import io.legado.app.core.host.typescale.TypescaleStats
import io.legado.app.core.host.typescale.TypescaleState
import kotlin.math.roundToInt

/**
 * 字号分级 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把 app 层级基准字号（sp）与缩放倍率（浮点）翻译成 core [TypescaleHost] 分级事件；
 * 各级字号、首行缩进、标点占位宽与四态迁移收口在 core，本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - 单位：app 基准字号为 sp、缩放倍率连续 0.5..1.6；core 为 px 基准字号、档位 -2..+4
 *   千分比（850..1300，逐档 75）。桥层 [evaluate] 先 `basePx = round(baseSp * density)`，
 *   再由 [levelForScale] 把连续倍率就近落到 core 档位。
 * - 字号 = 基准 px × 档位千分比 / 1000（整除截断）；首行缩进 = 2 × 字号；标点占位宽 = 字号 / 2，
 *   整数算术收口在 core。
 * - 边缘基准字号（9..11 / 49..64）由 core 判 Degraded；越界基准 / 档位由 core 判 Failed，
 *   桥层不另设降级规则。
 */
class TypeScaleBridge(
    private val host: TypescaleHost = TypescaleHost(),
) {

    /** core 档位表：档位 → 千分比（与 core [TypescaleHost] 口径一致，只读映射）。 */
    private val levelRatios: List<Pair<Int, Int>> = listOf(
        -2 to 850, -1 to 925, 0 to 1000, 1 to 1075,
        2 to 1150, 3 to 1225, 4 to 1300,
    )

    /**
     * 连续缩放倍率 → 就近 core 档位（千分比差值最小者）。
     * app 倍率区间 [0.5, 1.6] 先夹取，再映射；core 档位域 [-2, 4]。
     */
    fun levelForScale(scale: Float): Int {
        val target = scale.coerceIn(0.5f, 1.6f) * 1000f
        return levelRatios.minByOrNull { (_, ratio) ->
            kotlin.math.abs(ratio - target)
        }?.first ?: 0
    }

    /**
     * 发起一次分级评估。
     *
     * @param baseSp 层级基准字号（sp）。
     * @param scale 层级缩放倍率（0.5..1.6）。
     * @param density 屏幕密度（sp→px 换算）。
     * @param nowMs 事件时间戳。
     */
    fun evaluate(
        baseSp: Float,
        scale: Float,
        density: Float,
        nowMs: Long = 0L,
    ): TypescaleState {
        val basePx = (baseSp.coerceAtLeast(0f) * density).roundToInt()
        return host.dispatch(
            TypescaleEvent.Evaluate(
                baseFontPx = basePx,
                level = levelForScale(scale),
                nowMs = nowMs,
            ),
        )
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): TypescaleState = host.dispatch(TypescaleEvent.Reset)

    /** 最近一次分级结论；未评估时为全零占位。 */
    fun latest(): TypescaleResult = host.state.latest

    /** 当前分级快照（最近结论 + 历史）。 */
    fun state(): TypescaleState = host.state

    /** 宿主显式状态枚举。 */
    fun hostState(): TypescaleHostState = host.hostState

    /** 最近一次处置标记。 */
    fun lastMark(): TypescaleMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): TypescaleStats = host.stats
}
