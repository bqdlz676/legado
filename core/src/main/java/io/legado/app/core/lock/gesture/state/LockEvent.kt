package io.legado.app.core.lock.gesture.state

/**
 * 锁态迁移事件（W625）。
 *
 * 〔本件定位〕驱动状态机的封闭事件集；事件只表达意图，是否合法转移由转移表裁决。
 */
enum class LockEvent {

    /** 发起核验：已锁态进入核验中。 */
    BEGIN_VERIFY,

    /** 核验通过：核验中进入已解锁。 */
    VERIFY_OK,

    /** 核验失败：核验中按连败档位落冷却。 */
    VERIFY_FAIL,

    /** 冷却结束：冷却中回到核验中，允许下一次尝试。 */
    COOLDOWN_END,

    /** 超时 / 主动重锁：已解锁回到已锁。 */
    RELOCK,
}
