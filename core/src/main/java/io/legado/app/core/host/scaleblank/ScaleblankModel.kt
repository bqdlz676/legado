package io.legado.app.core.host.scaleblank

/**
 * 鳞纹空态装配模型（纯 JVM 纯数据，整数几何；不持有平台事件类型）。
 *
 * 本包独立声明空态面孔与事件封闭集合，不引用其他 host 包。
 * 主题：鳞径为零、版心非法、压深为零三种空态，各给稳定文案键与建议；
 * 尺寸一律 Int，时刻 nowMs 由事件入参携带，Host 不取系统钟。
 */

/** 空态分区：可铺 / 鳞径为零 / 版心非法 / 压深为零 / 鳞径过大。 */
enum class BlankKind {
    NONE,
    DIAM_ZERO,
    BODY_INVALID,
    DEPTH_ZERO,
    OVERSIZE,
}

/**
 * 一张空态提示面孔（不可变，外部只读；禁 null）。
 *
 * @property kind 命中的空态分区。
 * @property copyKey 稳定文案键，供壳层接线取词。
 * @property suggestion 可读建议。
 * @property actionable 面孔是否声明可接续动作。
 * @property retryHint 重试提示码。
 */
data class BlankFace(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val actionable: Boolean,
    val retryHint: String,
)

/** 事件封闭集合：壳层把装配参数换算成事件，迁移收口在 [ScaleblankHost]。 */
sealed interface BlankEvent {

    /** 一次空态探测：版心宽高、鳞径、压深，nowMs 入参代替系统钟。 */
    data class Inspect(
        val bodyWidth: Int,
        val bodyHeight: Int,
        val scaleDiameter: Int,
        val pressDepth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 最近一条事件处置标记。 */
enum class BlankMark {
    PLAIN,
    READY,
    OVERSIZE,
    DIAM_ZERO,
    BODY_INVALID,
    DEPTH_ZERO,
    INVALID,
}

/**
 * 宿主显式四态。
 *
 * - [Ready] 参数齐备，版心可铺鳞纹；
 * - [Degraded] 鳞径大于版心，需缩小鳞径；
 * - [Empty] 命中三种空态之一；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
