package io.legado.app.core.host.goldleaf

/**
 * 金箔贴面状态契约（东方美学；封面烫金层按入射光照角度与箔片损耗透出可见光泽，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 为什么这样做：烫金是静态贴面，光泽只由「箔片损耗分布 × 光照方向」两个可计算量决定，
 * 故把归一化与光泽公式收口在不可变快照里；本包与其他 host 子目录互不 import，
 * 角度由事件携带，Host 不取系统时钟。
 */

/**
 * 单片金箔贴面（不可变，外部只读）。
 *
 * @property region 贴面区域名，只允许 标题 / 边框 / 纹章，其他回落 标题（判据①）。
 * @property loss 损耗度，越大越暗；钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class LeafPatch(
    val region: String,
    val loss: Float,
)

/**
 * 金箔状态快照（不可变，外部只读）。
 *
 * @property patches 归一化之后的箔片清单。
 * @property lightAngle 入射光照角度（度），归一化到 [0, 360)（判据③）。
 * @property sheen 可见光泽，钳到 [0, 1]；无箔片时恒 0（判据④⑤）。
 */
data class GoldleafState(
    val patches: List<LeafPatch>,
    val lightAngle: Float,
    val sheen: Float,
)

/** 事件封闭集合：箔片数据就绪 / 设光照角度 / 复位；迁移规则收口在 [GoldleafHost]。 */
sealed interface GoldleafEvent {
    /** 下发箔片清单；区域名非法回落标题、损耗越界钳制（判据①②）。 */
    data class DataReady(val patches: List<LeafPatch>) : GoldleafEvent

    /** 设置入射光照角度；越界按取模回绕到 [0, 360)（判据③）。 */
    data class SetLight(val angle: Float) : GoldleafEvent

    /** 复位到无箔片态。 */
    data object Reset : GoldleafEvent
}

/** 处置标记：常规接受 / 非法区域 / 损耗钳制 / 角度回绕 / 无箔片 / 拒入。 */
enum class GoldleafMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 区域名不在白名单，回落 标题。 */
    INVALID,

    /** 损耗度越界被钳回 [0, 1]。 */
    CLAMPED,

    /** 光照角度越界，按取模回绕到 [0, 360)。 */
    WRAPPED,

    /** 收到空箔片清单，光泽恒 0。 */
    EMPTY,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 invalid/clamped/wrapped) / Empty(无箔片) / Failed(携带 reason)。 */
enum class GoldleafStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
