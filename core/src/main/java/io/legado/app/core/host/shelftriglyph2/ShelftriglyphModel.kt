package io.legado.app.core.host.shelftriglyph2

/**
 * 三联槽（三陇板）纯 JVM 数据模型：用途为把槽深、刻符数、雕版完成度与四态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有 android / androidx / 协程 / IO / 日志 / 时间 / 随机，与其他 host 子包互不 import。
 */

/**
 * 三联槽规格（不可变，外部只读）。
 *
 * @property grooveDepth 槽深归一值，判据① 钳在 [0,1]。
 * @property glyphCount 槽内刻符数量，判据② 钳在 [1,9]。
 */
data class TriglyphSpec(
    val grooveDepth: Float,
    val glyphCount: Int,
) {
    init {
        require(grooveDepth in 0f..1f) { "grooveDepth 须在 [0,1]" } // 判据①
        require(glyphCount in 1..9) { "glyphCount 须在 [1,9]" }   // 判据②
    }
}

/** 四态穷尽（判据⑥）：未开槽 Blank / 已开槽 Grooved / 雕成 Carved / 复位 Reset。 */
enum class ShelftriglyphStage { Blank, Grooved, Carved, Reset }

/** 处置标记：常规落改 / 同参幂等未改 / 复位。 */
enum class ShelftriglyphMark { PLAIN, IDEMPOTENT, RESET }

/**
 * 三联槽状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property carved 雕版完成度归一值，判据③ 由规格与刻符数按公式派生，钳在 [0,1]。
 * @property glyphs 当前刻符数量。
 * @property stage 当前四态之一。
 */
data class TriglyphState(
    val spec: TriglyphSpec,
    val carved: Float,
    val glyphs: Int,
    val stage: ShelftriglyphStage,
)

/** 事件封闭集合：动作只经 [ShelftriglyphHost.dispatch] 收口，规格校验与阈值判定不外泄。 */
sealed class ShelftriglyphEvent {

    /** 设槽深 d；判据① 越界抛 IllegalArgumentException；同参幂等（判据⑤）。 */
    data class SetGroove(val d: Float) : ShelftriglyphEvent()

    /** 设刻符数 n；判据② 越界抛 IllegalArgumentException；同参幂等（判据⑤）。 */
    data class SetGlyphs(val n: Int) : ShelftriglyphEvent()

    /** 下刀雕刻；判据④ 完成度 > 0.65f 转入 Carved。 */
    data object Carve : ShelftriglyphEvent()

    /** 复位到默认规格与 Reset 态；累计统计不清零。 */
    data object Reset : ShelftriglyphEvent()
}

/** 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 */
data class ShelftriglyphMarkEntry(val mark: ShelftriglyphMark, val note: String)
