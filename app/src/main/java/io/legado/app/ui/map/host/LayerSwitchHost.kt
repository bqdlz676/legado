package io.legado.app.ui.map.host

/**
 * FU-235 图层开关（乙-2 地图壳，挂载 D17）。
 *
 * 规则（规格 §FU-235）：
 *  - 图层枚举 [Layer] 五类；开关状态持久化到设置，**默认全关**（首屏必须干净）；
 *  - 某层数据缺失 → 该项置灰并给「数据未就绪」文案，点击不得无反应（状态不变 + 明确原因）；
 *  - Host 层只产出不可变 [LayerSwitchState] 与密封 [LayerSwitchAction]，不持 View、不 startActivity。
 */

/** 可开关图层；顺序即首屏排布顺序。 */
enum class Layer { WATER, CAMPAIGN, TERRAIN, STAR, BOUNDARY }

/**
 * 设置持久化端口。Host 不直接触 Android `SharedPreferences`；
 * 生产侧接设置存储，测试侧用内存替身，保证纯 JVM 可单测。
 */
interface LayerSettingsPort {
    fun isEnabled(layer: Layer): Boolean
    fun setEnabled(layer: Layer, enabled: Boolean)
}

/** 图层开关不可变快照。 */
data class LayerSwitchState(
    /** 各图层当前开关态；缺省全部 false。 */
    val enabled: Map<Layer, Boolean>,
    /** 数据未就绪、置灰不可点的图层。 */
    val unavailable: Set<Layer>,
    /** 最近一次提示文案（置灰原因 / 操作反馈）；无提示为 null。 */
    val message: String?,
)

sealed interface LayerSwitchAction {
    /** 切换某层开关；若该层置灰则拒绝并登记原因文案。 */
    data class Toggle(val layer: Layer) : LayerSwitchAction
    /** 某层数据已装载就绪，解除置灰。 */
    data class MarkReady(val layer: Layer) : LayerSwitchAction
    /** 某层数据缺失：置灰、强制关闭并登记原因。 */
    data class MarkMissing(val layer: Layer, val reason: String) : LayerSwitchAction
    /** 开始核查某层数据是否就绪（加载态落点）。 */
    data class BeginAvailabilityCheck(val layer: Layer) : LayerSwitchAction
    /** 复位到默认全关。 */
    data object ResetDefaults : LayerSwitchAction
}

/**
 * 图层开关状态持有与副作用登记。不持 View、不 startActivity；
 * 持久化只通过 [LayerSettingsPort] 端口写入。
 */
class LayerSwitchStore(
    private val settings: LayerSettingsPort? = null,
) {
    private val enabled: MutableMap<Layer, Boolean> =
        Layer.entries.associateWith { false }.toMutableMap()
    private val unavailable: MutableSet<Layer> = mutableSetOf()
    private val pending: MutableSet<Layer> = mutableSetOf()
    private var message: String? = null

    /** 当前不可变快照。 */
    val state: LayerSwitchState
        get() = LayerSwitchState(enabled.toMap(), unavailable.toSet(), message)

    fun dispatch(action: LayerSwitchAction) {
        when (action) {
            is LayerSwitchAction.Toggle -> toggle(action.layer)
            is LayerSwitchAction.MarkReady -> {
                unavailable -= action.layer
                pending -= action.layer
                message = null
            }
            is LayerSwitchAction.MarkMissing -> markMissing(action.layer, action.reason)
            is LayerSwitchAction.BeginAvailabilityCheck -> pending += action.layer
            LayerSwitchAction.ResetDefaults -> resetDefaults()
        }
    }

    private fun toggle(layer: Layer) {
        if (layer in unavailable) {
            message = "数据未就绪：${layer.name.lowercase()}"
            return
        }
        val next = !(enabled[layer] ?: false)
        enabled[layer] = next
        settings?.setEnabled(layer, next)
        message = null
    }

    private fun markMissing(layer: Layer, reason: String) {
        pending -= layer
        unavailable += layer
        enabled[layer] = false
        settings?.setEnabled(layer, false)
        message = "数据未就绪：$reason"
    }

    private fun resetDefaults() {
        Layer.entries.forEach { layer ->
            enabled[layer] = false
            settings?.setEnabled(layer, false)
        }
        pending.clear()
        unavailable.clear()
        message = null
    }

    fun isEnabled(layer: Layer): Boolean = enabled[layer] == true

    fun isUnavailable(layer: Layer): Boolean = layer in unavailable

    /** 默认全关闭口：所有图层均为关。 */
    fun allOff(): Boolean = enabled.values.all { !it }

    /** 最近提示文案。 */
    fun currentMessage(): String? = message

    /** 三态落点：无数据 = 尚未发起任何就绪核查（初始空态，首屏全关且不置灰）。 */
    fun isEmpty(): Boolean = pending.isEmpty() && unavailable.isEmpty() && message == null

    /** 三态落点：加载 = 存在正在核查就绪状态的图层。 */
    fun isLoading(): Boolean = pending.isNotEmpty()

    /** 三态落点：失败 = 存在置灰图层且登记了缺失原因文案。 */
    fun isFailed(): Boolean = unavailable.isNotEmpty() && message != null

    /** 正在核查就绪状态的图层快照。 */
    fun pendingLayers(): Set<Layer> = pending.toSet()
}
