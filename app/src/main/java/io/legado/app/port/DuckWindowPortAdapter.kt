package io.legado.app.port

import kotlin.ranges.LongRange
import io.legado.app.core.port.DuckSlot
import io.legado.app.core.port.DuckWindowArbiter
import io.legado.app.core.port.DuckWindowPort

/**
 * [DuckWindowPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调播放器 / 焦点实例）：
 *  - 短暂失焦（可压低音量）事件既有来源一：
 *    `app/src/main/java/io/legado/app/service/AudioPlayService.kt:865`
 *    `AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {`
 *  - 短暂失焦事件既有来源二（朗读通道）：
 *    `app/src/main/java/io/legado/app/service/BaseReadAloudService.kt:985`
 *    `AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {`
 *  - 切轨阶段窗归属 FU-701（[io.legado.app.core.port.TrackStagePort]），
 *    本端口只做 ducking 窗仲裁，不反写阶段判定。
 *
 * TODO(R3 接线)：把 [duckWindow] 桥到仓内既有焦点回调 / BGM 调度件；降压时间窗
 * （≤500ms）与恢复时长（≤800ms）口径由既有裁决件固化；与 FU-701 阶段窗相交时
 * 音频优先、本窗让位。在核实可调用的既有 API 之前，本类不臆造播放器方法名；
 * 当前实现用内存登记表收束，失败不外抛。
 * core 侧消费方只依赖 [DuckWindowPort] 接口，grep 不到本实现类名（R4）。
 */
class DuckWindowPortAdapter(
    private val delegate: DuckWindowPort,
) : DuckWindowPort by delegate {

    private val recorded = LinkedHashMap<Long, LongRange>()

    override fun duckWindow(atMs: Long, ms: Long): LongRange {
        // 契约单位：atMs 为单调毫秒时间戳；ms 为毫秒时长，非秒、非帧号。
        val range = delegate.duckWindow(atMs, ms)
        recorded[atMs] = range
        return range
    }

    /**
     * 对照既有阶段窗清单做仲裁；冲突落 [DuckSlot.StageReserved]（音频优先）。
     * 接线前本访问器只做纯函数对照，不触达运行时调度。
     */
    internal fun resolveSlot(window: LongRange, stageWindows: List<LongRange>): DuckSlot =
        DuckWindowArbiter.resolve(window, stageWindows)

    /** 最近一次登记的窗口（接线对照用；测试 / 编排不依赖本访问器）。 */
    internal fun recorded(atMs: Long): LongRange? = recorded[atMs]
}
