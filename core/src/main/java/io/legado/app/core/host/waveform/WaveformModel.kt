package io.legado.app.core.host.waveform

/** 波形整形模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 整形曲线档位：CUBIC 三次缓入缓出；QUINTIC 五次缓入缓出。 */
enum class WaveMode {
    CUBIC,
    QUINTIC,
}

/**
 * 波形快照：[raw] 为夹紧后的线性进度；[eased] 为整形后的进度，恒落在 [0,1]；
 * [configured] 表示曲线档位已选定。
 */
data class WaveState(
    val raw: Double,
    val eased: Double,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [WaveformHost]。 */
sealed interface WaveEvent {
    /** 选定整形曲线档位；本事件恒合法。 */
    data class Select(val mode: WaveMode) : WaveEvent

    /** 给线性进度 [raw] ∈ [0,1] 做整形；越界夹紧并记 Degraded。nowMs 仅作入参。 */
    data class Transform(val raw: Double, val nowMs: Long) : WaveEvent

    /** 复位：清空档位（累计统计不清零）。 */
    data object Reset : WaveEvent
}

/** 本包内收口标记：PLAIN 常规；ENDPOINT 落在 0 或 1；MID 落在中段；CLAMPED 越界夹紧；INVALID 参数非法；OFF 档位未选定。 */
enum class WaveMark {
    PLAIN,
    ENDPOINT,
    MID,
    CLAMPED,
    INVALID,
    OFF,
}

/** 宿主显式四态：[Ready] 常规；[Degraded] 发生过进度越界夹紧；[Empty] 档位未选定；[Failed] 参数非法。 */
sealed interface WaveStage {

    data object Ready : WaveStage

    data object Degraded : WaveStage

    data object Empty : WaveStage

    data object Failed : WaveStage
}
