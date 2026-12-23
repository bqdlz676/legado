package io.legado.app.core.lock.gesture.state

/**
 * 应用锁四态（W625）。
 *
 * 〔本件定位〕LOCKED 已锁待验 / VERIFYING 核验中 / UNLOCKED 已解锁 /
 * COOLDOWN 冷却受限；四态互斥封闭，禁外部扩展。
 */
enum class LockFace {

    /** 已锁：界面锁定，等待发起核验。 */
    LOCKED,

    /** 核验中：用户正在输入手势 / 密码，等待本次结论。 */
    VERIFYING,

    /** 已解锁：本轮放行，受超时重锁策略约束。 */
    UNLOCKED,

    /** 冷却中：连败受限，须等冷却结束再回到核验中。 */
    COOLDOWN,
}
