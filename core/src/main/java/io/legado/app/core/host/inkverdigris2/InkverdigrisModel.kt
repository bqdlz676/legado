package io.legado.app.core.host.inkverdigris2

/**
 * 铜绿墨纯 JVM 数据模型：用途为把氧化比、盐析比、包浆程度与四态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有 android / androidx / 协程 / IO / 日志 / 时间 / 随机，与其他 host 子包互不 import。
 */

/**
 * 铜绿墨规格（不可变，外部只读）。
 *
 * @property oxidationRatio 氧化比归一值，判据① 钳在 [0,1]。
 * @property saltRatio 盐析比归一值，判据② 钳在 [0,1]。
 */
data class VerdigrisSpec(
    val oxidationRatio: Float,
    val saltRatio: Float,
) {
    init {
        require(oxidationRatio in 0f..1f) { "oxidationRatio 须在 [0,1]" } // 判据①
        require(saltRatio in 0f..1f) { "saltRatio 须在 [0,1]" }         // 判据②
    }
}

/** 四态穷尽（判据⑥）：未氧化 Fresh / 氧化中 Oxidizing / 结壳 Patina / 复位 Reset。 */
enum class InkverdigrisStage { Fresh, Oxidizing, Patina, Reset }

/** 处置标记：常规落改 / 同参幂等未改 / 复位。 */
enum class InkverdigrisMark { PLAIN, IDEMPOTENT, RESET }

/**
 * 铜绿墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property patina 包浆程度归一值，判据③ 由规格按公式派生，钳在 [0,1]。
 * @property sealed 是否封釉；判据④ Seal 后包浆 > 0.55f 为 true。
 * @property stage 当前四态之一。
 */
data class VerdigrisState(
    val spec: VerdigrisSpec,
    val patina: Float,
    val sealed: Boolean,
    val stage: InkverdigrisStage,
)

/** 事件封闭集合：动作只经 [InkverdigrisHost.dispatch] 收口，规格校验与阈值判定不外泄。 */
sealed class InkverdigrisEvent {

    /** 设氧化比 o；判据① 越界抛 IllegalArgumentException；同参幂等（判据⑤）。 */
    data class SetOxidation(val o: Float) : InkverdigrisEvent()

    /** 设盐析比 s；判据② 越界抛 IllegalArgumentException；同参幂等（判据⑤）。 */
    data class SetSalt(val s: Float) : InkverdigrisEvent()

    /** 封釉；判据④ 包浆 > 0.55f → sealed=true 并转入 Patina。 */
    data object Seal : InkverdigrisEvent()

    /** 复位到默认规格与 Reset 态；累计统计不清零。 */
    data object Reset : InkverdigrisEvent()
}

/** 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 */
data class InkverdigrisMarkEntry(val mark: InkverdigrisMark, val note: String)
