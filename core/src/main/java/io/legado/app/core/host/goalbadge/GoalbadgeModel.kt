package io.legado.app.core.host.goalbadge

/**
 * 徽章标识：册数类与连读类两组阈值徽章。
 */
enum class BadgeId {

    /** 读完第一册。 */
    FIRST_BOOK,

    /** 累计读完五册。 */
    SHELF_FIVE,

    /** 累计读完十二册。 */
    SHELF_TWELVE,

    /** 连读满三天。 */
    STREAK_THREE,

    /** 连读满十天。 */
    STREAK_TEN,

    /** 连读满三十天。 */
    STREAK_MONTH,
}

/**
 * 徽章阈值定义：连读门槛与册数门槛取各自达标即命中。
 *
 * @param id 徽章标识
 * @param label 徽章名（展示层使用，判定不读文案）
 * @param needStreak 连读天数门槛；0 表示不看连读
 * @param needBooks 累计册数门槛；0 表示不看册数
 */
data class BadgeDef(
    val id: BadgeId,
    val label: String,
    val needStreak: Int,
    val needBooks: Int,
)

/**
 * 徽章判定只读快照：已授予集合、本次新授予列表、已判定轮次。
 *
 * @param awarded 已授予徽章（去重后集合，重复授予不再次入账）
 * @param newlyAwarded 最近一轮新命中且此前未授予的徽章
 * @param evaluations 已完成的判定轮次
 */
data class BadgeState(
    val awarded: Set<BadgeId>,
    val newlyAwarded: List<BadgeId>,
    val evaluations: Int,
)

/**
 * 徽章判定状态机输入事件封闭集合。
 *
 * 视觉层只把连读天数与累计册数翻译成这些事件；阈值口径全部收口在
 * [GoalbadgeHost]，外部不得就地改快照。
 */
sealed interface GoalbadgeEvent {

    /** 按当前连读天数与累计册数判定一轮应得徽章。 */
    data class Evaluate(
        val streakDays: Int,
        val totalBooks: Int,
    ) : GoalbadgeEvent

    /** 复位：收回已授予记录；累计统计不清零。 */
    data object Reset : GoalbadgeEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class GoalbadgeMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GoalbadgeStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
