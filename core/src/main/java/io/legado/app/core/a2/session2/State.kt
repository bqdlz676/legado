package io.legado.app.core.a2.session2

/** 会话四态：未登录 / 有效 / 过期 / 注销。 */
enum class SessionState { ANONYMOUS, ACTIVE, EXPIRED, LOGGED_OUT }

/**
 * 一次跃迁回执：是否合法放行、是否非法、起止状态。
 * 非法跃迁拒绝并保持原态：回执里的 to 仍是原态，上层不得据此切界面。
 */
data class TransitionResult(
    val ok: Boolean,
    val illegal: Boolean,
    val from: SessionState,
    val to: SessionState,
)

/**
 * 会话状态机：只放行登记在边表里的跃迁，其余标 illegal 拒绝并保持原态。
 *
 * 为什么把合法边显式列成表而不是用距离/分组推断：会话生命周期是有限条确定路径，
 * 列表收口一眼能审全；隐式推断（如「非注销皆可回活跃」）会漏掉过期态不能直接回未登录
 * 这类约束，非法跃迁一旦被放行就会把凭据与界面状态带乱。
 */
class StateMachine(initial: SessionState = SessionState.ANONYMOUS) {

    /** 当前状态；非法跃迁不改它，避免半更新状态外露。 */
    var current: SessionState = initial
        private set

    private var transitions = 0L
    private var illegal = 0L
    private var completedSessions = 0L
    private var totalSessionMs = 0L
    private var activeSinceMs: Long? = null

    /**
     * 尝试跃迁到 target。
     * 自环（目标即当前态）按非法处理：没有状态变化却记一次跃迁，会污染跃迁账。
     */
    fun transition(target: SessionState, nowMs: Long): TransitionResult {
        transitions++
        val from = current
        val allowed = EDGES[from]?.contains(target) == true
        if (!allowed) {
            illegal++
            return TransitionResult(ok = false, illegal = true, from = from, to = from)
        }
        current = target
        bookkeepSession(from, target, nowMs)
        return TransitionResult(ok = true, illegal = false, from = from, to = target)
    }

    /** 会话起止记账：进有效态开一段，出有效态闭一段并累加净时长。 */
    private fun bookkeepSession(from: SessionState, target: SessionState, nowMs: Long) {
        if (from != SessionState.ACTIVE && target == SessionState.ACTIVE) {
            activeSinceMs = nowMs
        } else if (from == SessionState.ACTIVE && target != SessionState.ACTIVE) {
            val start = activeSinceMs
            if (start != null && nowMs >= start) {
                completedSessions++
                totalSessionMs += nowMs - start
            }
            activeSinceMs = null
        }
    }

    /** 已完成会话段数；供统计平均会话时长对账。 */
    fun completedSessions(): Long = completedSessions

    /** 已完成会话净时长总账毫秒。 */
    fun totalSessionMs(): Long = totalSessionMs

    /** 跃迁尝试总数（含非法）；非法账单列，不顶替合法跃迁。 */
    fun transitionCount(): Long = transitions

    /** 被拒绝的非法跃迁次数。 */
    fun illegalCount(): Long = illegal

    private companion object {
        /** 合法跃迁边：未登录→活跃；活跃→过期/注销；过期→活跃/注销；注销→活跃。 */
        val EDGES: Map<SessionState, Set<SessionState>> = mapOf(
            SessionState.ANONYMOUS to setOf(SessionState.ACTIVE),
            SessionState.ACTIVE to setOf(SessionState.EXPIRED, SessionState.LOGGED_OUT),
            SessionState.EXPIRED to setOf(SessionState.ACTIVE, SessionState.LOGGED_OUT),
            SessionState.LOGGED_OUT to setOf(SessionState.ACTIVE),
        )
    }
}
