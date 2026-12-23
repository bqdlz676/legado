package io.legado.app.ui.video

/**
 * WB153 · 进度条悬停缩略图定位状态机（ui/video 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「悬停点相对位置 → 时间轴时刻 → 吸附到缩略图采样网格序号 →
 * 末帧区夹取 / 非法输入拒绝」的快照与事件；不接播放器实例、不取平台时钟、不画预览帧，
 * 缩略图帧的解码与展示归接线层。拖拽进度条的章节吸附归 ui/main [SeekDragMachine]，
 * 画中画窗口几何归 [PipPositionMachine]，缓冲水位提示归 [BufferingMachine]，互不重叠。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言；同包类型按名引用，不跨包依赖。
 */

/**
 * 悬停缩略图定位的集中阈值表；规格切片 01–27、`docs/落文-设计规格.md` 与
 * `docs/落文-原文-03~09` 均无视频进度条悬停预览 / 采样网格条文，下列数值为兜底档位
 * （理由见各项 KDoc），B 段可用真机样本复核后回改本表。
 */
object SeekThumbPolicy {

    /**
     * 采样序号上限（含）：吸附后的网格序号超过本值即判「网格无解」拒绝，不再向宿主回缩略图位。
     *
     * 兜底取值理由（W21）：规格无缩略图采样条数条文；进度条悬停预览一屏可辨识的帧位有限，
     * 取序号 0..100 一档（约百分之一时长一个采样帧）；超出上限说明采样间隔过密或时长过大，
     * 应由宿主调大采样间隔，而非本件静默截断序号。
     */
    const val MAX_SAMPLE_INDEX: Int = 100

    /**
     * 末帧区宽度下限（毫秒）：末帧区宽度不得小于 0；负值意味着「距终点负距离」，几何上无解。
     *
     * 兜底取值理由：距离量纲的自然下界为 0，规格无末帧区宽度条文；等于 0 表示不设末帧区，
     * 仅负值与非有限值走拒绝分支。
     */
    const val MIN_END_ZONE_WIDTH_MS: Double = 0.0

    /** 兜底口径备注：规格无视频悬停缩略图条文，阈值为派单规则下的兜底档位，B 段按真机样本复核。 */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无进度条悬停缩略图采样网格条文，上限与末帧区宽度为常用预览手感档"
}

/**
 * 拒绝原因封闭集合；每条边界分支显式登记原因码与可读细节，不用 null / 默认值兜底。
 *
 * 被拒绝的悬停事件不产生可落地的缩略图位置；拒绝前状态由归约器原样保留。
 */
sealed class SeekThumbRejectReason {

    /** 媒体时长非正（≤ 0 或 NaN / ±Inf）：没有可定位的时间轴。 */
    data class NonPositiveDuration(val detail: String) : SeekThumbRejectReason()

    /** 悬停相对位置越界：小于 0 或大于 1（含非有限值），无法换算时刻。 */
    data class PositionOutOfRange(val detail: String) : SeekThumbRejectReason()

    /** 采样间隔非正（≤ 0 或 NaN / ±Inf）：网格间距无解，除零保护前置拒绝。 */
    data class NonPositiveInterval(val detail: String) : SeekThumbRejectReason()

    /** 吸附后的采样序号超上限，或吸附点落在媒体时长之外（网格无解）。 */
    data class SampleIndexOutOfLimit(val detail: String) : SeekThumbRejectReason()

    /** 末帧区宽度为负（或非有限值）：距终点的距离窗口几何上不成立。 */
    data class NegativeEndZone(val detail: String) : SeekThumbRejectReason()
}

/**
 * 悬停缩略图定位快照（sealed 四态）。
 *
 * 态族：无悬停 [Idle] → 定位 [Located]（时刻 + 吸附后采样序号）/ 末帧区夹取
 * [Clamped]（原时刻 + 夹取后时刻）；非法输入落 [Rejected] 并携带原因码。
 */
sealed class SeekThumbState {

    /** 无悬停：初始态 / 悬停移出进度条后；不携带任何位置字段。 */
    object Idle : SeekThumbState()

    /**
     * 已定位：悬停点换算出时刻，并吸附到最近采样网格序号，未落入末帧区。
     *
     * @property timeMs 吸附到采样网格后的时刻（毫秒，从 0 起算）
     * @property sampleIndex 吸附后的采样序号（0-based，受 [SeekThumbPolicy.MAX_SAMPLE_INDEX] 上限约束）
     */
    data class Located(
        val timeMs: Double,
        val sampleIndex: Int,
    ) : SeekThumbState()

    /**
     * 已夹取：悬停点距终点小于末帧区宽度，被夹取到末帧；原值与夹取值同时留痕，夹取禁静默。
     *
     * @property originalTimeMs 夹取前按位置换算出的原始时刻（毫秒，越近末帧的原值原样留痕）
     * @property clampedTimeMs 夹取后时刻（毫秒，等于媒体总时长，即末帧位置）
     */
    data class Clamped(
        val originalTimeMs: Double,
        val clampedTimeMs: Double,
    ) : SeekThumbState()

    /**
     * 拒绝：事件未通过校验，未产生可落地的缩略图位置。
     *
     * @property reason 拒绝原因码（含可读细节）
     */
    data class Rejected(val reason: SeekThumbRejectReason) : SeekThumbState()
}

/**
 * 悬停定位事件封闭集合；接线层只把进度条悬停回调翻译成这里的对象，
 * 迁移规则全部归 [SeekThumbResolver]。
 */
sealed interface SeekThumbEvent {

    /**
     * 悬停定位请求：按媒体时长、悬停相对位置、采样间隔与末帧区宽度裁决缩略图位置。
     *
     * @param durationMs 媒体总时长（毫秒，须为有限正数）
     * @param hoverRatio 悬停相对位置（归一化 [0, 1]，0 为起点、1 为终点）
     * @param sampleIntervalMs 相邻采样帧的时间间隔（毫秒，须为有限正数）
     * @param endZoneWidthMs 末帧区宽度（毫秒，距终点小于该宽度即夹取到末帧；须 ≥ 0）
     */
    data class HoverLocate(
        val durationMs: Double,
        val hoverRatio: Double,
        val sampleIntervalMs: Double,
        val endZoneWidthMs: Double,
    ) : SeekThumbEvent

    /** 悬停取消 / 移出进度条：回到无悬停态，不产生定位结果。 */
    object HoverCancel : SeekThumbEvent
}
