package io.legado.app.ui.video

/**
 * WB289 · 播放器控件自动隐藏计时与唤出重置判定 · 纯状态定义（ui/video 层纯 JVM）。
 *
 * 职责边界：本件只管「控件可见性倒计时」——播放中倒计时归零隐藏、暂停时不隐藏、
 * 触摸唤出重置计时、拖拽进度条期间挂起计时——的快照、事件与拒绝原因；不接播放器实例、
 * 不取平台时钟、不起协程、不执行实际显隐（真正的视图显隐归接线层 VideoPlayerActivity）。
 *
 * 分域（W22）：进度条拖拽吸附归 [SeekSnapState] / [SeekSnapResolver]，字幕背景度量归
 * [SubtitleBackdropState] / [SubtitleBackdropFitter]，动效时长档位归 ui/motion 的
 * MotionTierGateCalculator，帧时预算归 ui/perf 的 FrameBudgetJudger；本件只算控件
 * 可见性计时状态机，与上述各件不重叠。
 *
 * 六类语义边界（每条都落 sealed 拒绝态或确定序，禁 null、禁静默降级）：
 *  1. 隐藏时长为零或负 → [PlayerAutoHideRejectReason.NonPositiveHideDuration]；
 *  2. 已过耗时超时长两倍 → [PlayerAutoHideRejectReason.ElapsedBeyondStaleWindow]；
 *  3. 连续触摸同帧 → 确定序：再次唤出幂等重置基线为 0，不判拒绝；
 *  4. 拖拽与唤出并发 → 确定序：拖拽优先，拖拽态内唤出不重置挂起基线，二次起拖幂等；
 *  5. 播放结束态 → [PlayerAutoHideState.Ended]：倒计时冻结，唤出 / 心跳均不重启倒计时；
 *  6. 计时为非单调倒退（含负值）→ [PlayerAutoHideRejectReason.NonMonotonicElapsed]。
 *
 * 纯 Kotlin：不 import android.* / androidx.*，可在普通 JVM 单测内直接构造与断言；
 * 同包类型按名引用，不跨包依赖。
 */

/**
 * 控件自动隐藏集中阈值表；规格切片与既有视频件均无「播放器控件停留时长 / 倒计时」条文，
 * 下列数值为兜底档位（理由见各项 KDoc），B 段可用真机样本复核后回改本表。
 */
object PlayerAutoHidePolicy {

    /**
     * 默认控件可见时长（毫秒）：播放中倒计时满本值后控件隐藏；暂停 / 拖拽 / 结束态不计时。
     *
     * 兜底取值理由（W21）：既有动效时长常量均为转场 / 遮罩时长，不是控件可见停留时长，
     * 不能直接套用——`ui/components/ComponentPalette.kt:90` DURATION_BUBBLE=250（气泡）、
     * `:93` DURATION_PAGE=350（页面转场）、`:96` DURATION_MASK=200（遮罩淡入淡出）、
     * `:99` DURATION_BOOT=2800（启动页粒子编排），语义均不适用；视频规格切片无控件自动
     * 隐藏条文。播放器控制栏停留常用 2.5–3 秒一档，取 3000ms：过短则操作未完成即隐藏，
     * 过长则播片中控件久留遮挡画面。调用方可在归约入参处显式传可见时长，本常量仅作缺省档。
     */
    const val HIDE_DURATION_MS: Long = 3_000L

    /**
     * 耗时陈旧倍数：已过耗时 > 本倍数 × 可见时长即判陈旧（疑似时钟跳变 / 帧漏算 / 挂起过久），
     * 落 [PlayerAutoHideRejectReason.ElapsedBeyondStaleWindow]，不静默按新基线续走。
     */
    const val STALE_ELAPSED_MULTIPLIER: Int = 2

    /** 兜底口径备注：规格无视频控件自动隐藏条文，可见时长为派单规则下的兜底档位，B 段按真机样本复核。 */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无视频控件自动隐藏条文，可见时长按播放器控制栏常用停留档取定"
}

/**
 * 拒绝原因封闭集合；每条边界分支显式登记原因码与可读细节，不用 null / 默认值兜底。
 *
 * 被拒绝的请求不产生可落地的显隐裁决；拒绝前状态由归约器原样保留。
 */
sealed class PlayerAutoHideRejectReason {

    /** 隐藏时长非正（≤ 0）：倒计时窗口几何上不成立，除零 / 零宽保护前置拒绝。 */
    data class NonPositiveHideDuration(val detail: String) : PlayerAutoHideRejectReason()

    /** 已过耗时超出陈旧窗口（> 倍数 × 可见时长）：疑似时钟跳变 / 帧漏算，整条心跳显式拒绝。 */
    data class ElapsedBeyondStaleWindow(val detail: String) : PlayerAutoHideRejectReason()

    /** 计时非单调倒退 / 为负：新耗时早于已留痕基线（或本身为负），时间轴不成立。 */
    data class NonMonotonicElapsed(val detail: String) : PlayerAutoHideRejectReason()

    /** 隐藏态起拖：控件不可见时不存在可拖的进度条，拒绝进入挂起态。 */
    data class DragWhileHidden(val detail: String) : PlayerAutoHideRejectReason()

    /** 结束态起拖：播放已结束，进度条拖拽挂起不适用。 */
    data class DragFromEnded(val detail: String) : PlayerAutoHideRejectReason()
}

/**
 * 拖拽挂起前的播放口径：决定拖拽结束后回到播放中还是暂停态。
 */
enum class PlayerAutoHideDragOrigin {

    /** 起拖前处于播放中；拖拽结束后按挂起基线回到播放中。 */
    PLAYING,

    /** 起拖前处于暂停；拖拽结束后按挂起基线回到暂停。 */
    PAUSED,
}

/**
 * 控件可见性快照（sealed 六态）。
 *
 * 态族：可见 · 播放中 [VisiblePlaying]（倒计时运行）/ 可见 · 暂停 [VisiblePaused]
 * （计时冻结，不隐藏）/ 可见 · 拖拽中 [VisibleDragging]（计时挂起）/ 隐藏 [Hidden] /
 * 结束态 [Ended]（冻结不隐藏）；非法输入落 [Rejected] 并携带原因码。
 */
sealed class PlayerAutoHideState {

    /**
     * 控件可见 · 播放中：倒计时运行，满可见时长后隐藏。
     *
     * @property elapsedMs 距上次唤出已过毫秒（落在 [0, 可见时长] 内，单调不减）
     */
    data class VisiblePlaying(val elapsedMs: Long) : PlayerAutoHideState()

    /**
     * 控件可见 · 暂停：计时冻结，永不因倒计时隐藏；基线留痕供恢复播放时参考。
     *
     * @property elapsedMs 暂停前已过毫秒（原样留痕，心跳不推进）
     */
    data class VisiblePaused(val elapsedMs: Long) : PlayerAutoHideState()

    /**
     * 控件可见 · 拖拽中：进度条拖拽期间计时挂起，基线冻结；拖拽结束后按基线恢复计时。
     *
     * @property origin 挂起前的播放口径（播放中 / 暂停）
     * @property frozenElapsedMs 挂起瞬间的已过毫秒基线
     */
    data class VisibleDragging(
        val origin: PlayerAutoHideDragOrigin,
        val frozenElapsedMs: Long,
    ) : PlayerAutoHideState()

    /** 控件隐藏：倒计时不运行；仅触摸唤出 [PlayerAutoHideEvent.Summon] 可重新显示。 */
    object Hidden : PlayerAutoHideState()

    /**
     * 播放结束态：控件可见但倒计时冻结，不再隐藏；唤出与心跳均不重启倒计时。
     *
     * @property elapsedMs 进入结束态时留痕的已过毫秒（仅供展示，不参与倒计时）
     */
    data class Ended(val elapsedMs: Long) : PlayerAutoHideState()

    /**
     * 拒绝：请求未通过校验，未产生可落地的显隐裁决。
     *
     * @property reason 拒绝原因码（含可读细节）
     */
    data class Rejected(val reason: PlayerAutoHideRejectReason) : PlayerAutoHideState()
}

/**
 * 可见性迁移事件封闭集合；接线层只把播放器回调 / 触摸回调翻译成这里的对象，
 * 迁移规则全部归 [PlayerAutoHideJudger]。
 */
sealed class PlayerAutoHideEvent {

    /** 播放心跳 / 计时推进：已过毫秒由归约器第三参注入，本事件不读系统时钟。 */
    object Tick : PlayerAutoHideEvent()

    /** 触摸唤出：重置可见计时；拖拽中按「拖拽优先」确定序不重置挂起基线。 */
    object Summon : PlayerAutoHideEvent()

    /** 开始拖拽进度条：挂起倒计时，冻结当前基线。 */
    object DragStart : PlayerAutoHideEvent()

    /** 结束拖拽：按挂起基线恢复倒计时；无在拖时为确定序无操作。 */
    object DragEnd : PlayerAutoHideEvent()

    /** 暂停播放：控件保持可见，计时冻结。 */
    object Pause : PlayerAutoHideEvent()

    /** 从暂停恢复播放：倒计时从零重启。 */
    object Resume : PlayerAutoHideEvent()

    /** 播放结束：进入结束态，倒计时冻结。 */
    object Complete : PlayerAutoHideEvent()
}
