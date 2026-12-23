package io.legado.app.core.host.readingpinacotheca2

/**
 * 阅览室画廊纯 JVM 数据模型：用途为把展墙数、照度、挂画数与四态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有 android / androidx / 协程 / IO / 日志 / 时间 / 随机，与其他 host 子包互不 import。
 */

/**
 * 画廊规格（不可变，外部只读）。
 *
 * @property wallCount 展墙数量，判据① 钳在 [1,40]。
 * @property lightLevel 照度归一值，判据② 钳在 [0,1]。
 */
data class PinacothecaSpec(
    val wallCount: Int,
    val lightLevel: Float,
) {
    init {
        require(wallCount in 1..40) { "wallCount 须在 [1,40]" }     // 判据①
        require(lightLevel in 0f..1f) { "lightLevel 须在 [0,1]" } // 判据②
    }
}

/** 四态穷尽（判据⑥）：空墙 Bare / 挂画中 Hanging / 挂满 Full / 闭馆 Closed。 */
enum class ReadingpinacothecaStage { Bare, Hanging, Full, Closed }

/** 处置标记：常规落改 / 同参幂等未改 / 复位。 */
enum class ReadingpinacothecaMark { PLAIN, IDEMPOTENT, RESET }

/**
 * 画廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property hung 当前挂画数；判据③ 封顶 wallCount、落地 0。
 * @property glow 当前辉光值，取规格照度，钳在 [0,1]。
 * @property stage 当前四态之一。
 */
data class PinacothecaState(
    val spec: PinacothecaSpec,
    val hung: Int,
    val glow: Float,
    val stage: ReadingpinacothecaStage,
)

/** 事件封闭集合：动作只经 [ReadingpinacothecaHost.dispatch] 收口，规格校验与阈值判定不外泄。 */
sealed class ReadingpinacothecaEvent {

    /** 挂画一幅；判据③ 挂画数封顶 wallCount。 */
    data object Hang : ReadingpinacothecaEvent()

    /** 摘画一幅；判据③ 挂画数落地 0。 */
    data object Unhang : ReadingpinacothecaEvent()

    /** 设照度 l；判据② 越界抛 IllegalArgumentException；同参幂等（判据⑤）。 */
    data class SetLight(val l: Float) : ReadingpinacothecaEvent()

    /** 复位到默认规格与 Closed 态；累计统计不清零。 */
    data object Reset : ReadingpinacothecaEvent()
}

/** 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 */
data class ReadingpinacothecaMarkEntry(val mark: ReadingpinacothecaMark, val note: String)
