package io.legado.app.core.host.wavedamp

/**
 * 水波纹压印·衰减传播模型（纯 JVM 纯数据，全程整数几何；不持有平台事件类型）。
 *
 * 本包独立声明波相、面孔与事件封闭集合，不引用其他 host 包。
 * 主题：传播时刻 nowMs 与初相换算当前相位（整数度）、衰减后振幅与静止判定（阈 2）。
 * 相位、振幅一律 Int；周期与时刻为 Long；Host 不取系统钟，时刻由事件入参携带。
 */

/** 波相处置标记：初始占位 / 就绪 / 已静止 / 尚未量测 / 非法入参。 */
enum class WavedampMark {
    PLAIN,
    READY,
    DEGRADED,
    EMPTY,
    INVALID,
}

/** 事件封闭集合：壳层把原始量测换算成事件，迁移收口在 [WavedampHost]。 */
sealed interface WavedampEvent {

    /** 一次传播采样：nowMs 为传播时刻（入参代替系统钟），初相（度）、初幅、周期毫秒、每周期衰减量。 */
    data class Propagate(
        val nowMs: Long,
        val initialPhase: Int,
        val initialAmplitude: Int,
        val periodMs: Long,
        val decayPerCycle: Int,
    ) : WavedampEvent

    /** 复位到初始面孔（累计统计不清零）。 */
    data object Reset : WavedampEvent
}

/** 一张衰减传播面孔（不可变，外部只读）。 */
data class WavedampFace(
    val nowMs: Long,
    val initialPhase: Int,
    val currentPhase: Int,
    val initialAmplitude: Int,
    val decayedAmplitude: Int,
    val completedCycles: Int,
    val crestHeight: Int,
    val staticFlag: Boolean,
    val copyKey: String,
    val prompt: String,
)

/**
 * 宿主显式四态。
 *
 * - [Ready] 振幅仍在静止阈之上，波纹仍在传播；
 * - [Degraded] 衰减后振幅落入静止阈（不超过 2），波纹静止；
 * - [Empty] 尚无一条采样样本；
 * - [Failed] 入参破坏状态不变量（时刻为负、周期非正、振幅为负、衰减量为负）。
 */
sealed interface WavedampStage {
    data object Ready : WavedampStage
    data object Degraded : WavedampStage
    data object Empty : WavedampStage
    data object Failed : WavedampStage
}
