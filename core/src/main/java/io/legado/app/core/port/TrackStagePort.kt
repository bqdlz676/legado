package io.legado.app.core.port

/**
 * FU-701 切轨阶段端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：音频 / 朗读切轨（跳章、上一轨、下一轨）若由视觉件直连播放通道硬切，
 * 纯 JVM 单测无法固定「切轨落点是否落在交叉淡入窗口、是否存在跳过硬切」。本端口把
 * 「进度 → 切轨阶段快照」抽象出去：生产实现桥到既有播放通道，测试实现落内存桩；
 * 调用方只认 [TrackStagePort]。
 *
 * 口径（禁硬切硬契约）：任何切轨点都必须先经交叉淡入窗口过渡，禁止从原轨直接落定新轨；
 * 切轨落点必须带 from / to 双轨标识与淡入态，未暴露淡入槽时落 [TrackFade.Unavailable]
 * 显式失败态，不外抛、不默认成功。
 *
 * 〔查重留痕〕全仓无既有 `*TrackStagePort`；同简单名 `Stage` 散在其它包
 * （`core/relativity/RelativityStageDirector.kt:56`、`core/text/layout/transition/Timeline.kt:6`
 * 等枚举），跨包按包隔离并存；`BootStagePort` 用 `BootStage` 命名，不与本件冲突；按 R5
 * 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface TrackStagePort {

    /**
     * 按进度取当前切轨阶段快照。
     *
     * @param progress 轨内进度，闭区间 [0, 1]；0 = 轨首，1 = 轨尾。
     * @return 阶段快照 [Stage]；切轨落点含双轨标识与淡入态。
     */
    fun stage(progress: Float): Stage
}

/** 切轨淡入阶段封闭枚举。 */
enum class TrackFade {
    /** 原轨稳态：未进入切轨过渡。 */
    Steady,

    /** 交叉淡入中：切轨落点处于过渡窗口，旧轨 / 新轨并行淡化。 */
    Crossfading,

    /** 新轨落定：过渡窗口走完，单轨播放。 */
    Settled,

    /** 显式失败态：既有通道未暴露淡入槽，无法做交叉淡入。 */
    Unavailable,
}

/**
 * 切轨阶段快照（不可变 DTO，不携播放句柄）。
 *
 * @param progress 轨内进度，闭区间 [0, 1]；越界由实现夹取到端点。
 * @param fade 淡入阶段；见 [TrackFade]。
 * @param fromTrack 原轨标识；稳态 / 失败态可为 `null`。
 * @param toTrack 目标轨标识；切轨落点必须非空，与 [fromTrack] 成对出现。
 */
data class Stage(
    val progress: Float,
    val fade: TrackFade,
    val fromTrack: String?,
    val toTrack: String?,
)

/**
 * 内存假件：按进度落在交叉淡入窗口或落定态，纯函数式推演，非生产实现。
 *
 * @param current 原轨标识。
 * @param next 目标轨标识；`null` 表示当前不发生切轨，落稳态。
 */
class FakeTrackStagePort(
    private val current: String,
    private val next: String?,
) : TrackStagePort {

    override fun stage(progress: Float): Stage {
        val clamped = progress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        if (next == null) {
            return Stage(clamped, TrackFade.Steady, current, null)
        }
        return if (clamped <= FADE_WINDOW_END) {
            Stage(clamped, TrackFade.Crossfading, current, next)
        } else {
            Stage(clamped, TrackFade.Settled, current, next)
        }
    }

    private companion object {
        const val PROGRESS_MIN: Float = 0f
        const val PROGRESS_MAX: Float = 1f
        const val FADE_WINDOW_END: Float = 0.15f
    }
}
