package io.legado.app.core.host.tengblank

/**
 * 兜底用本地环记录：只带半径与不透明度，不依赖其他包的模型，保证空态链路可独立运行。
 * 为什么本地重复一份轻量记录：空态兜底必须在任何上游模型缺失时仍能出确定对象，耦合越少越稳。
 */
data class BlankRing(
    val radius: Double,
    val opacity: Double
)

/**
 * 六种空态/边界情形：无墨滴、单滴、半径 0、采样全 NaN、极浓、极淡。
 * 枚举值即兜底分支身份，Stats 按身份计数，渲染层据此选择对应空态视觉。
 */
enum class BlankKind {
    EMPTY,
    SINGLE,
    ZERO_RADIUS,
    ALL_NAN,
    SATURATED,
    FAINT
}

/**
 * 兜底结果对象：任何输入都返回本对象，字段不为 null、内部不含可空引用。
 * 为什么用确定数值而不是 null：渲染层拿到对象即可取半径与不透明度，无需再判空分支。
 */
data class BlankFallback(
    val kind: BlankKind,
    val radius: Double,
    val opacity: Double,
    val note: String
)
