package io.legado.app.ui.map.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.Layer
import io.legado.app.ui.map.host.LayerSwitchState

/**
 * FU-235 图层开关视觉层（乙-2 地图壳，挂载 D17；规格 §FU-235）。
 *
 * 规则：五档图层默认全关；某层数据缺失 → 该项置灰并给「数据未就绪」文案，
 * 点击不得无反应——置灰行 [LayerRow.clickable] 为 false，host 侧拒绝切换并登记原因。
 *
 * Host 侧 [LayerSwitchState] 只读引用；本件不持 View、不写设置端口。
 */

/** FU-235 图层开关视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object LayerSwitchVisualPlan {

    /** 置灰行文案前缀（与 host 侧「数据未就绪」口径一致）。 */
    const val UNAVAILABLE_PREFIX: String = "数据未就绪"

    /** 单行图层视图模型（不可变）。 */
    data class LayerRow(
        val layer: Layer,
        val enabled: Boolean,
        val disabled: Boolean,
        val clickable: Boolean,
        val label: String,
        val reason: String?,
    )

    /** 图层枚举 → 首屏中文标签。 */
    fun layerLabel(layer: Layer): String = when (layer) {
        Layer.WATER -> "水系"
        Layer.CAMPAIGN -> "战役"
        Layer.TERRAIN -> "地形"
        Layer.STAR -> "星野"
        Layer.BOUNDARY -> "疆界"
    }

    /** 快照 → 五档行视图模型；顺序即 [Layer.entries] 排布顺序。 */
    fun rows(state: LayerSwitchState): List<LayerRow> =
        Layer.entries.map { layer ->
            val disabled = layer in state.unavailable
            LayerRow(
                layer = layer,
                enabled = state.enabled[layer] == true,
                disabled = disabled,
                clickable = !disabled,
                label = layerLabel(layer),
                reason = if (disabled) "$UNAVAILABLE_PREFIX：${layer.name.lowercase()}" else null,
            )
        }

    /** 全关判定：首屏必须干净，所有图层均为关。 */
    fun allOff(state: LayerSwitchState): Boolean = state.enabled.values.all { !it }

    /** 数据未就绪、置灰图层条数。 */
    fun unavailableCount(state: LayerSwitchState): Int = state.unavailable.size

    /** 某层是否允许点击切换；置灰层拒绝。 */
    fun toggleAllowed(state: LayerSwitchState, layer: Layer): Boolean =
        layer !in state.unavailable

    /** 最近一次提示文案（置灰原因 / 操作反馈）；无提示为 null。 */
    fun messageLabel(state: LayerSwitchState): String? = state.message

    /** 可点击行所在图层集合。 */
    fun clickableLayers(state: LayerSwitchState): Set<Layer> =
        rows(state).filter { it.clickable }.map { it.layer }.toSet()
}

/**
 * FU-235 图层开关 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onToggle 切换意图回调；置灰行视觉层不透传点击。
 */
@Composable
fun LayerSwitchView(
    state: LayerSwitchState,
    modifier: Modifier = Modifier,
    onToggle: (Layer) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LayerSwitchVisualPlan.rows(state).forEach { row ->
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable(enabled = row.clickable) { onToggle(row.layer) },
            ) {
                BasicText(text = "${row.label}：${if (row.enabled) "开" else "关"}")
                row.reason?.let { reason ->
                    BasicText(text = "　$reason")
                }
            }
        }
        state.message?.let { message ->
            BasicText(text = message, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}
