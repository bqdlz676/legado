package io.legado.app.ui.video

/**
 * 视频集列表播放队列的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把「上一集 / 下一集 / 直接选集」操作翻译成队列裁决输入，当前下标推进、
 * 边界判定、循环绕回与非法输入拦截全部收口在 [PlayQueueMachine]；本文件只登记集模型、循环模式、
 * 封闭状态集、拒绝原因码与集中阈值，视觉 / 播放控制层不得自行改下标。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟、不做 IO；集时长单位一律毫秒（Long），时长未知时为 null。
 * 本件只管「集列表的当前下标推进、上一集 / 下一集边界、循环模式下的绕回、跨季边界拒绝」，
 * 不管续播位置、倍速、字幕等其它播放维度。
 */

/**
 * 队列裁决集中阈值表；规格切片 01–27 与落文-原文均无视频集队列条文，下列口径均为兜底档位
 * （理由见各项 KDoc），B 段可用真实播放样本复核后回改本表。
 */
object PlayQueuePolicy {

    /** 空队列规模判定阈值：列表 size 等于该值视为无可播集，推进一律拒绝。 */
    const val EMPTY_QUEUE_SIZE: Int = 0

    /** 单集队列规模：该规模下上一集 / 下一集一律落已到边界，不绕回、不原位循环。 */
    const val SINGLE_ITEM_SIZE: Int = 1

    /** 非法 / 未定位下标哨兵；仅用于回报越界等异常场景，不参与正常推进裁决。 */
    const val INVALID_INDEX: Int = -1

    /**
     * 兜底取值理由：队列规模阈值由列表长度直接判定，不引入额外魔法数；哨兵下标取 -1 与合法下标
     * 区间 `[0, size-1]` 天然错开。规格切片（切片-01～27、落文-原文-03/04/05）未给视频集队列
     * 与循环模式条文，以上为派单规则下的兜底口径。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底口径：规格无视频集队列条文，B 段按真实样本复核"
}

/**
 * 循环模式枚举；三种模式覆盖派单要求的「不循环 / 列表循环 / 单集循环」。
 */
enum class LoopMode {

    /** 不循环：到首项再上一集、到末项再下一集即落已到边界，不绕回。 */
    NO_LOOP,

    /** 列表循环：到末项再下一集绕回首项，到首项再上一集绕回末项。 */
    LIST_LOOP,

    /** 单集循环：始终保持当前下标，推进为原位（新下标与原下标相等）。 */
    SINGLE_LOOP,
}

/**
 * 队列中的一集。
 *
 * @param id 集唯一标识，用于重复 id 拒绝判定；同一队列内不得重复
 * @param index 该集在队列中的位置下标（`0` 起）
 * @param title 集标题（展示用，不参与下标裁决）
 * @param durationMs 集时长（毫秒）；时长未知时为 null
 */
data class QueueEpisode(
    val id: String,
    val index: Int,
    val title: String,
    val durationMs: Long? = null,
)

/**
 * 队列推进结果封闭集合；四个分支覆盖派单要求的「已推进 / 已绕回 / 已到边界 / 拒绝」。
 *
 * 〔边界口径〕到边界一律落 [AtBoundary] 并携带边界下标，禁止静默绕回；非法输入落 [Rejected]
 * 并带具体原因，队列与下标原样不动，不返回 null 或默认值兜底。
 */
sealed class PlayQueueState {

    /** 已推进：从 [originalIndex] 切到 [newIndex]；单集循环原位时二者相等。 */
    data class Advanced(
        val newIndex: Int,
        val originalIndex: Int,
    ) : PlayQueueState()

    /** 已绕回：跨边界后落到 [newIndex]，[originalIndex] 为绕回前下标（供接线层回报原位置）。 */
    data class Wrapped(
        val newIndex: Int,
        val originalIndex: Int,
    ) : PlayQueueState()

    /** 已到边界：[boundaryIndex] 为触达的边界下标（首项为 0，末项为 size-1）；不绕回。 */
    data class AtBoundary(
        val boundaryIndex: Int,
    ) : PlayQueueState()

    /** 拒绝：[reason] 携带具体原因；队列与当前下标原样不动。 */
    data class Rejected(
        val reason: QueueRejectReason,
    ) : PlayQueueState()
}

/**
 * 拒绝原因封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class QueueRejectReason {

    /** 空队列：没有任何可播集。 */
    data object EmptyQueue : QueueRejectReason()

    /** 下标越界：[index] 不在队列 [size] 的合法区间 `[0, size-1]` 内。 */
    data class IndexOutOfBounds(
        val index: Int,
        val size: Int,
    ) : QueueRejectReason()

    /** 集重复 id：[duplicateId] 在队列中出现不止一次，队列视为非法。 */
    data class DuplicateEpisodeId(
        val duplicateId: String,
    ) : QueueRejectReason()
}

/**
 * 推进事件封闭集合；播放控制层只能把用户操作翻译成这里的对象，裁决规则全部归 [PlayQueueMachine]。
 */
sealed class PlayQueueEvent {

    /** 下一集。 */
    data object Next : PlayQueueEvent()

    /** 上一集。 */
    data object Previous : PlayQueueEvent()
}
