package io.legado.app.core.host.chrysanthblank

/**
 * 菊族空态兜底模型：六种退化输入各返确定对象，不许 null、不许崩。
 *
 * 为什么兜底单独成族：正常骨架有形态/排序等族处理，空数据、退化数据没有对应形态可算，
 * 若直接让壳层取字段就会撞 NPE 或出空白页；本层把六类退化各归一个确定归因，
 * 并给出修复后的默认占位值，壳层按提示码落对应空态插画与引导文案。纯 JVM 纯数据。
 */

/**
 * 兜底归因：READY 骨架可用；EMPTY_SKELETON 骨架为空；SINGLE_NODE 单节点；
 * ZERO_LENGTH 退化零长枝；ALL_NAN 坐标全 NaN；TOO_DEEP 层级极深；TOO_SHALLOW 层级极浅；
 * INVALID 入参非法（负长、负深度等）。
 */
enum class BlankReason {
    READY,
    EMPTY_SKELETON,
    SINGLE_NODE,
    ZERO_LENGTH,
    ALL_NAN,
    TOO_DEEP,
    TOO_SHALLOW,
    INVALID,
}

/**
 * 兜底判定输入节点。
 *
 * @property x 横坐标；全 NaN 判定只看 x、y，长度与深度另行校验。
 * @property y 纵坐标。
 * @property length 枝长（mm）；≤0 视为退化零长枝。
 * @property depth 层级深度（0 起，根为 0）；负值非法。
 */
data class SkeletonNode(
    val x: Double,
    val y: Double,
    val length: Double,
    val depth: Int,
)

/**
 * 兜底结论（全部字段不可变，禁 null 兜底）。
 *
 * @property reason 归因；messageKey 文案键；adviceKey 建议键。
 * @property resolved 原骨架是否可直接使用；兜底修复态为 false。
 * @property fallbackNodeCount 占位节点数；至少为 1，避免空列表再往下流传。
 * @property fallbackDepth 占位层级；夹在 [0, DEPTH_MAX] 内。
 * @property repaired 是否已按默认值修复出占位对象。
 * @property note 机器可读备注，记录命中的退化口径。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fallbackNodeCount: Int,
    val fallbackDepth: Int,
    val repaired: Boolean,
    val note: String,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [ChrysanthblankHost]。 */
sealed interface BlankEvent {

    /** 按骨架节点判定空态类别并给占位对象；非法入参落 Failed，六类退化各落确定态。 */
    data class Inspect(
        val nodes: List<SkeletonNode>,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：与 [BlankReason] 一一对应，供壳层打点。 */
enum class BlankMark {
    READY,
    EMPTY_SKELETON,
    SINGLE_NODE,
    ZERO_LENGTH,
    ALL_NAN,
    TOO_DEEP,
    TOO_SHALLOW,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 退化已兜底；Empty 空骨架；Failed 非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
