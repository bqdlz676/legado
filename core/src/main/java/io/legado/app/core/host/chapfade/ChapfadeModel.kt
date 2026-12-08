package io.legado.app.core.host.chapfade

/** 章节切换淡入淡出过渡：纯 JVM 纯数据，本包独立声明记录、事件、标记与四态，不引用其他 host 包。 */

/**
 * 缓动分段种类（整数分段，不引入浮点）。
 * LINEAR 线性直通；EASE_IN 二次缓入；EASE_OUT 二次缓出；EASE_IN_OUT 前后两段拼接。
 */
enum class FadeEase {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
}

/**
 * 过渡配置（时长以毫秒入参，宿主不读系统钟）。
 *
 * @property durationMs 整段过渡时长；必须 > 0，否则落 Failed。
 * @property ease 缓动分段口径。
 */
data class FadeConfig(
    val durationMs: Long,
    val ease: FadeEase,
)

/**
 * 过渡帧快照：gain 恒落 [0, 1000]；remainMs 为整段剩余毫秒，夹紧 ≥ 0。
 *
 * @property gain 当前不透明度 0–1000。
 * @property remainMs 剩余毫秒。
 * @property configured 配置是否已登记。
 */
data class FadeFrame(
    val gain: Int,
    val remainMs: Long,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [ChapfadeHost]。 */
sealed interface FadeEvent {
    /** 登记过渡时长与缓动；时长非法落 Failed。 */
    data class Configure(
        val durationMs: Long,
        val ease: FadeEase,
    ) : FadeEvent

    /** 按进度取样；进度越界夹紧并记 Degraded。nowMs 为时刻入参，供接线侧打点。 */
    data class Probe(
        val progress: Int,
        val nowMs: Long,
    ) : FadeEvent

    /** 复位：清空配置（累计统计不清零）。 */
    data object Reset : FadeEvent
}

/** 处置标记：PLAIN 常规；LINEAR 线性段；IN 缓入段；OUT 缓出段；INOUT 双段；CLAMPED 越界夹紧；INVALID 参数非法；OFF 未配置。 */
enum class FadeMark {
    PLAIN,
    LINEAR,
    IN,
    OUT,
    INOUT,
    CLAMPED,
    INVALID,
    OFF,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过进度越界夹紧；[Empty] 配置未登记；[Failed] 参数非法。
 */
sealed interface FadeStage {

    data object Ready : FadeStage

    data object Degraded : FadeStage

    data object Empty : FadeStage

    data object Failed : FadeStage
}
