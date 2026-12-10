package io.legado.app.ui.map.inspect

import io.legado.app.core.host.astromark.MarkStage
import io.legado.app.core.host.astromark.StarSource
import kotlin.math.roundToInt

/**
 * 星等外观对照面板 · 纯 JVM 视图模型。
 *
 * 职责边界：文案归一（十进制星等 → 十分位整数、去空白）在模型层；可见性 / 半径 / 透明度 /
 * 拒收规则单一源在 core AstromarkHost，本类不复制第二份。面板只把原始文案喂给 [submit]，
 * 回读 [MarkInspectView] 渲染；非法 / 缺源输入经 core Failed 收口，reason 原样上屏。
 */

/** 面板输入的一条原始星标（文案态；id 与星等文案尚未归一）。 */
data class StarInput(
    val id: String,
    val magText: String,
)

/** 对照表一行展示态。 */
data class MarkRow(
    val id: String,
    val magTenths: Int,
    val radius: Int,
    val opacity: Int,
    val visible: Boolean,
)

/** 星等外观对照面板视图态（不可变，外部只读）。 */
data class MarkInspectView(
    /** 宿主收口态；模型尚未发起任何事件时为 null（面板按空态渲染）。 */
    val stage: MarkStage?,
    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    val reason: String?,
    /** 已映射条目行（被 core 拒收者不在其内）。 */
    val rows: List<MarkRow>,
    val visibleCount: Int,
    val invisibleCount: Int,
    /** 被 core 拒收的条目累计数。 */
    val rejected: Int,
)

class MarkInspectModel(
    private val bridge: MarkInspectBridge = MarkInspectBridge(),
) {

    /**
     * 提交一批星标做对照映射。文案解析失败的条目直接落 core Failed 并带回原因；
     * 可解析条目进 core 映射，空 id / 越界由 core 拒收计数。
     */
    fun submit(stars: List<StarInput>): MarkInspectView {
        val parsed = mutableListOf<StarSource>()
        stars.forEach { input ->
            val magTenths = parseMagTenths(input.magText)
            if (magTenths == null) {
                bridge.dataMissing("星等无法解析：「${input.magText}」")
                return snapshot()
            }
            parsed.add(StarSource(id = input.id.trim(), magTenths = magTenths))
        }
        bridge.dataReady(parsed)
        return snapshot()
    }

    /** 星表缺失 / 装载失败：落 core Failed，reason 上屏。 */
    fun missing(reason: String): MarkInspectView {
        bridge.dataMissing(reason)
        return snapshot()
    }

    /** 复位到空态；累计统计不清零。 */
    fun reset(): MarkInspectView {
        bridge.reset()
        return snapshot()
    }

    private fun snapshot(): MarkInspectView {
        val state = bridge.state()
        return MarkInspectView(
            stage = bridge.stage(),
            reason = bridge.reason(),
            rows = state.entries.map { entry ->
                MarkRow(
                    id = entry.source.id,
                    magTenths = entry.magTenths,
                    radius = entry.radius,
                    opacity = entry.opacity,
                    visible = entry.visible,
                )
            },
            visibleCount = state.visibleCount,
            invisibleCount = state.invisibleCount,
            rejected = bridge.stats().rejectedCount,
        )
    }

    private fun parseMagTenths(raw: String): Int? {
        val value = raw.trim().toDoubleOrNull() ?: return null
        return (value * 10).roundToInt()
    }

    companion object {
        /** 面板首屏示例星标（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sample(): List<StarInput> = listOf(
            StarInput("天狼", "-1.5"),
            StarInput("织女", "0.0"),
            StarInput("大角", "0.1"),
            StarInput("北极", "2.0"),
            StarInput("角宿一", "3.5"),
            StarInput("暗星", "6.6"),
        )
    }
}
