package io.legado.app.core.host.permplan.state

/**
 * 单类权限的当前态五态封闭枚举。纯 JVM 状态标签，不携带平台授权结果对象。
 *
 * 为什么把「拒绝一次」与「拒绝多次」拆开：一次拒绝还允许用户主动触发再问，两次及
 * 以上就要转设置页建议；永久拒绝是系统级收口，不能再直接弹。
 */
enum class PermState {

    /** 还没问过。 */
    NOT_ASKED,

    /** 已允许。 */
    GRANTED,

    /** 已拒绝一次。 */
    DENIED_ONCE,

    /** 已拒绝多次（两次及以上）。 */
    DENIED_MULTIPLE,

    /** 永久拒绝（系统勾选不再询问 / 多次拒绝后收口）。 */
    PERMANENTLY_DENIED,
}
