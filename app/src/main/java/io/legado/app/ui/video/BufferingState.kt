package io.legado.app.ui.video

/**
 * 播放缓冲水位与卡顿提示的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把播放器水位回调翻译成 [BufferingEvent.Snapshot]，
 * 「剩余水位 × 停留时长 → 播放中 / 缓冲转圈 / 弱网卡顿提示 / 拒绝」的裁决收口在
 * [BufferingMachine]；本文件只登记水位模型、封闭状态集、拒绝原因码与集中阈值，
 * 视觉层与播放控制层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读系统时钟（时刻由事件入参注入）、不做 IO；
 * 时间单位一律秒（Double）。本件只管「用缓冲水位与卡顿时长判定是否显示缓冲转圈、
 * 卡顿超阈值升级为弱网提示、恢复后自动收起」，不管续播落盘、字幕对轨、倍速等
 * 其它播放维度。
 */

/**
 * 缓冲 / 卡顿裁决的集中阈值表；规格切片 01–27 与落文-原文 03–09 均无视频播放水位
 * 与卡顿提示条文，下列数值均为兜底档位（理由见各项 KDoc），B 段可用真实播放样本
 * 复核后回改本表。
 */
object BufferingPolicy {

    /**
     * 起缓阈值（秒）：当前位置前方剩余可播缓冲低于该值进入缓冲中（显示缓冲转圈）；
     * 缓冲中恢复到高于该值回到播放中；恰等于阈值时按滞回保持原态，避免边界来回抖动。
     *
     * 兜底取值理由：在线播放器低水位档通常落在 1.5–3 秒量级；取 2.0 秒居中——
     * 短于 1 秒易在帧率波动下误闪转圈，长于 3 秒会在真实断流时提示过晚。
     * 规格仅在 `docs/落文-规格切片/切片-15-全局动效铁律.md:7` 与
     * `docs/落文-规格切片/切片-24-功能图标全集.md:123` 规定加载指示器 600ms 循环
     * （动画周期），未给水位判定阈值，本条为派单规则下的兜底口径。
     */
    const val MIN_REMAINING_BUFFER_SECONDS: Double = 2.0

    /**
     * 卡顿提示阈值（秒）：同一播放位置停留超过该值，从缓冲中 / 播放中升级为弱网
     * 卡顿提示；恰等于阈值不升级，继续留在原态。
     *
     * 兜底取值理由：短抖动（转圈后数秒内恢复）不应立刻打断为弱网提示；3.0 秒以上
     * 位置不动对应弱网或长缓冲，与 600ms 加载动画循环不同量级（后者是动画节奏，
     * 前者是判定窗口）。规格切片无视频卡顿判定条文，本条为兜底口径。
     */
    const val STALL_PROMPT_SECONDS: Double = 3.0

    /** 兜底口径备注：规格无视频水位 / 卡顿条文，B 段按真实样本复核后回改阈值表。 */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底档位：规格无视频缓冲水位与卡顿提示条文"
}

/**
 * 单帧水位模型：当前播放位置、已缓冲到的绝对位置、媒体时长，单位均为秒。
 *
 * @param positionSeconds 当前播放位置（秒，`0` 起算）
 * @param bufferedSeconds 已缓冲到的绝对位置（秒，从 0 起算；不是前方剩余量）
 * @param durationSeconds 媒体总时长（秒）
 */
data class BufferSnapshot(
    val positionSeconds: Double,
    val bufferedSeconds: Double,
    val durationSeconds: Double,
) {

    /**
     * 剩余可播缓冲（秒）= 已缓冲绝对位置 − 当前位置；钳到 `0`，不允许负水位。
     * 水位裁决只认该剩余量，不认已缓冲绝对位置本身。
     */
    val remainingBufferSeconds: Double
        get() = (bufferedSeconds - positionSeconds).coerceAtLeast(0.0)
}

/**
 * 缓冲 / 卡顿状态封闭集合；四个分支覆盖派单要求的「播放中 / 缓冲中 / 卡顿提示 / 拒绝」。
 *
 * 〔边界口径〕非法输入落 [Rejected] 并带具体原因，状态不推进；不返回 null、
 * 不用默认值兜底、不静默降级。`lastTickAtSeconds` 为上次被采纳快照的注入时刻，
 * 供幂等与时刻倒退判定；拒绝态同样保留该锚点。
 */
sealed class BufferingState {

    /** 上次被采纳快照的注入时刻（秒）；幂等与时刻倒退判定只认该锚点。 */
    abstract val lastTickAtSeconds: Double


    /**
     * 播放中：剩余缓冲高于起缓阈值，不显示缓冲转圈。
     *
     * @param remainingBufferSeconds 当前位置前方剩余可播缓冲（秒）
     * @param positionSeconds 当前播放位置（秒）
     * @param lastTickAtSeconds 上次被采纳快照的注入时刻（秒）
     */
    data class Playing(
        val remainingBufferSeconds: Double,
        val positionSeconds: Double,
        override val lastTickAtSeconds: Double,
    ) : BufferingState()

    /**
     * 缓冲中：剩余缓冲低于起缓阈值，显示缓冲转圈；尚未升级弱网提示。
     *
     * @param bufferedSeconds 已缓冲到的绝对位置（秒）
     * @param positionSeconds 当前播放位置（秒）
     * @param lastTickAtSeconds 上次被采纳快照的注入时刻（秒）
     */
    data class Buffering(
        val bufferedSeconds: Double,
        val positionSeconds: Double,
        override val lastTickAtSeconds: Double,
    ) : BufferingState()

    /**
     * 卡顿提示（弱网提示）：同一位置停留超过卡顿提示阈值，转圈升级为弱网提示；
     * 位置前进或水位恢复后自动收起，回到播放中 / 缓冲中。
     *
     * @param stalledPositionSeconds 卡住未动的播放位置（秒）
     * @param stallDurationSeconds 截至上次快照已停留时长（秒）
     * @param stuckSinceSeconds 停留起始时刻（秒，事件注入时钟值）；用于延长时长累计
     * @param lastTickAtSeconds 上次被采纳快照的注入时刻（秒）
     */
    data class StallPrompt(
        val stalledPositionSeconds: Double,
        val stallDurationSeconds: Double,
        val stuckSinceSeconds: Double,
        override val lastTickAtSeconds: Double,
    ) : BufferingState()

    /**
     * 拒绝：[reason] 携带具体原因；状态不推进，锚点时刻保留供后续快照裁决。
     */
    data class Rejected(
        val reason: BufferingRejectReason,
        override val lastTickAtSeconds: Double,
    ) : BufferingState()
}

/**
 * 拒绝原因封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class BufferingRejectReason {

    /** 时长非正：[durationSeconds] ≤ 0，无法裁决合法位置区间。 */
    data class DurationNonPositive(
        val durationSeconds: Double,
    ) : BufferingRejectReason()

    /** 位置越界：[positionSeconds] < 0 或 > [durationSeconds]。 */
    data class PositionOutOfBounds(
        val positionSeconds: Double,
        val durationSeconds: Double,
    ) : BufferingRejectReason()

    /**
     * 时刻倒退：在上一采纳时刻 [previousTickAtSeconds] 之后，收到更早的
     * [currentTickAtSeconds] 快照；本件不读时钟，时刻合法性由接线层保证注入单调。
     */
    data class TickRewound(
        val previousTickAtSeconds: Double,
        val currentTickAtSeconds: Double,
    ) : BufferingRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把播放器水位回调翻译成这里的对象，
 * 裁决规则全部归 [BufferingMachine]。
 */
sealed class BufferingEvent {

    /**
     * 水位快照：位置 / 已缓冲 / 时长 / 快照时刻；时刻由接线层注入，本件不读系统时钟。
     *
     * @param positionSeconds 当前播放位置（秒）
     * @param bufferedSeconds 已缓冲到的绝对位置（秒，从 0 起算）
     * @param durationSeconds 媒体总时长（秒）
     * @param tickAtSeconds 本快照注入时刻（秒，单调不减）
     */
    data class Snapshot(
        val positionSeconds: Double,
        val bufferedSeconds: Double,
        val durationSeconds: Double,
        val tickAtSeconds: Double,
    ) : BufferingEvent()
}
