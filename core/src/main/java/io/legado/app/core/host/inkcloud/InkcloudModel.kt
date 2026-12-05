package io.legado.app.core.host.inkcloud

/**
 * 翻页墨云纯数据模型（为什么这样做：把晕开墨团的半径 / 浓度归一与去重排序收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单层墨云（不可变，外部只读）。
 *
 * @property radius 扩散半径，钳到 [0, 1]（判据①）。
 * @property density 墨色浓度，钳到 [0, 1]（判据①）。
 */
data class CloudLayer(
    val radius: Float,
    val density: Float,
)

/**
 * 墨云状态快照（不可变，外部只读）。
 *
 * @property layers 归一、去重、排序、裁剪之后的墨云层；无层时为空（判据⑥）。
 * @property spread 整体扩散幅度，累加 delta 后钳到 [0, 1]（判据④）。
 */
data class CloudState(
    val layers: List<CloudLayer>,
    val spread: Float,
)

/** 事件封闭集合：翻页侧发动作，归一与扩散规则收口在 [InkcloudHost]。 */
sealed interface InkcloudEvent {

    /** 载入墨云层；半径 / 浓度钳制、同半径去重、排序、超 6 层裁剪（判据①②③⑤）。 */
    data class DataReady(val layers: List<CloudLayer>) : InkcloudEvent

    /** 扩散：spread 累加 delta；delta ≤ 0 被拒计 rejected（判据④）。 */
    data class Expand(val delta: Float) : InkcloudEvent

    /** 复位到无层态；累计统计不清零。 */
    data object Reset : InkcloudEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 同半径去重 / 超层裁剪 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcloudMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径 / 浓度 / 扩散幅度越界被钳回。 */
    CLAMPED,

    /** 同半径折叠，保留密度更大者。 */
    DEDUPED,

    /** 超 6 层只留半径最大的 6 层。 */
    TRIMMED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / deduped / trimmed）/ Empty（无层）/ Failed。 */
enum class InkcloudStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
