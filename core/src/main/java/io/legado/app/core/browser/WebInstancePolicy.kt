package io.legado.app.core.browser

/**
 * NAV-WEBVIEW-01 单实例复用策略（落文3.0 总规格 v3 §6.6；安全口径见 core/security/webview）。
 *
 * 纯 JVM 状态机：只描述「同一时刻只存在一个 WebView 实例、租用/归还如何流转」，
 * 不持有真实 WebView 对象；接入层按本状态机绑定/解绑实例。
 *
 * 口径：
 * - 单实例复用：重复租用不新建第二个实例，返回同一实例标记；
 * - 池不预热：不提供后台常驻实例池，预热请求显式拒绝（返回 false，不建池）；
 * - 释放后再租用：RELEASED 状态重新租用会重建唯一一个实例；
 * - kill switch：状态异常时强制回 IDLE 单实例，不抛异常、不残留第二个实例。
 */

/** 实例租用状态机三态。 */
enum class InstanceState {
    /** 空闲：当前没有被租用的实例，可被首次租用。 */
    IDLE,

    /** 租用中：实例已被某一场景占用，重复租用复用同一实例。 */
    IN_USE,

    /** 已释放：上一实例已归还，下次租用需重建单实例。 */
    RELEASED,
}

/**
 * 单实例租用策略。
 *
 * 线程安全口径：本策略假定接入层在单一线程/串行调度下调用；状态流转为同步读写，
 * 不引入并发锁，避免为少见的并发场景抬高纯 JVM 内核复杂度。
 */
class WebInstancePolicy {

    private var state: InstanceState = InstanceState.IDLE

    /** 当前存活实例标记；null 表示无存活实例。重复租用复用同一标记。 */
    private var token: String? = null

    /** 实例序号：每重建一个实例递增，用于区分「复用」与「重建」。 */
    private var tokenSeq: Int = 0

    /** 当前状态（kill switch 复位后为 IDLE）。 */
    fun state(): InstanceState = state

    /** 当前存活实例标记；未租用或已释放重建前为 null。 */
    fun activeToken(): String? = token

    /**
     * 租用实例。
     *
     * 流转：
     * - IDLE → IN_USE：新建唯一个实例标记；
     * - IN_USE → 复用同一标记（不新建第二实例）；
     * - RELEASED → 重建唯一个实例标记；
     * - 任何异常中间态：kill switch 先复位 IDLE 再租用，不崩。
     *
     * @return 当前实例标记（接入层据此绑定真实 WebView）。
     */
    fun acquire(): String {
        when (state) {
            InstanceState.IDLE -> {
                tokenSeq += 1
                token = newToken()
                state = InstanceState.IN_USE
            }
            InstanceState.IN_USE -> {
                // 重复租用：原样复用，不递增序号、不生成新标记。
                if (token == null) {
                    // 状态与标记不一致属异常中间态：走 kill switch 复位后再建。
                    resetToIdle()
                    tokenSeq += 1
                    token = newToken()
                    state = InstanceState.IN_USE
                }
            }
            InstanceState.RELEASED -> {
                // 释放后再租用：重建单实例，旧标记作废。
                tokenSeq += 1
                token = newToken()
                state = InstanceState.IN_USE
            }
        }
        return token!!
    }

    /**
     * 归还实例。
     *
     * IN_USE → RELEASED；IDLE/RELEASED 下重复归还幂等，不抛异常。
     */
    fun release() {
        when (state) {
            InstanceState.IN_USE -> state = InstanceState.RELEASED
            InstanceState.IDLE, InstanceState.RELEASED -> Unit
        }
    }

    /**
     * 预热请求显式拒绝：池不预热是规格红线（后台不常驻 WebView，压缩内存与攻击面）。
     *
     * @param requested 调用方期望预热的实例数；本策略一律忽略。
     * @return 恒为 false，表示未创建任何预热实例。
     */
    fun prewarm(requested: Int): Boolean {
        // 为什么直接拒绝：预热池会让 WebView 常驻后台，与「单实例、池不预热」口径冲突。
        if (requested < 0) return false
        return false
    }

    /**
     * kill switch：状态异常时强制回 IDLE 单实例，清空存活标记。
     * 复位后仍只存在零个实例，下次租用重建唯一个，不残留第二实例。
     */
    fun resetToIdle() {
        state = InstanceState.IDLE
        token = null
    }

    /** 生成实例标记；序号内嵌便于测试区分复用与重建。 */
    private fun newToken(): String = "web-instance-$tokenSeq"
}
