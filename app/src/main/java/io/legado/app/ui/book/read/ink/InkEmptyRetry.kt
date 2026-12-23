package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 空态重试入口的可见性裁决与点击节流闸（纯 JVM，可离线单测）。
 *
 * 为什么单独抽件：可见性只依赖 [InkEmptyStates.InkEmptyHint.retryable] 布尔，归类语义仍唯一在
 * [InkEmptyStates]，本件只消费布尔、不改归类；闸逻辑与 Compose 解耦后，「可重试才出 / 连点只放一次」
 * 两条口径可在无 Android 环境下逐字断言。
 */
object InkEmptyRetryPolicy {

    /** 重试控件无障碍播报文案（TalkBack 聚焦时朗读，不随按钮在途文案变）。 */
    const val RETRY_CONTENT_DESC = "重试载入本章"

    /**
     * 可重试态才出入口；hint 为 null（就绪态）或 retryable=false 一律不出现。
     * @param hint 空态文案包；null 表示就绪态，空态层本就不叠。
     */
    fun visible(hint: InkEmptyStates.InkEmptyHint?): Boolean = hint?.retryable == true
}

/**
 * 重试点击节流闸：落地即置在途，在途期间重复点击不回调宿主；状态回源（空态 / 页序变化）后复位。
 *
 * 为什么需要闸而不是只靠按钮 disabled：手势在抬起瞬间才回调，快速连点两次可能都越过 enabled 判定；
 * 闸在回调路径上先拦一道，保证一次重试只走一条载入通道，不重复触发载入。
 */
class InkRetryGate {

    /** 是否已有一次重试在途（在途期间入口禁用 / 显示进行中文案）。 */
    var isPending by mutableStateOf(false)
        private set

    /**
     * 尝试触发。
     * @return 在途返回 false（调用方不得再回调宿主）；放行并置在途返回 true。
     */
    fun tryFire(): Boolean {
        if (isPending) return false
        isPending = true
        return true
    }

    /** 状态回源后复位：允许下一次重试。 */
    fun reset() {
        isPending = false
    }
}
