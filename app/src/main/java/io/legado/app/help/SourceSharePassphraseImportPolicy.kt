package io.legado.app.help

internal object SourceSharePassphraseImportPolicy {

    /** 是否在恢复后排定导入；隐私政策未同意不排定，合规闸前置到调度之前。 */
    fun shouldScheduleOnResume(privacyPolicyOk: Boolean): Boolean {
        return privacyPolicyOk
    }

    /**
     * 能否等待窗口焦点再读；活动结束中/未恢复/碎片状态已保存时不可等。
     * 为什么卡生命周期状态：半途等焦点会在页面退后台后才回调，此时读剪贴板既不合规也拿不到新内容。
     */
    fun canAwaitWindowFocus(
        privacyPolicyOk: Boolean,
        isFinishing: Boolean,
        isResumed: Boolean,
        isFragmentStateSaved: Boolean
    ): Boolean {
        return shouldScheduleOnResume(privacyPolicyOk) &&
            !isFinishing && isResumed && !isFragmentStateSaved
    }

    /**
     * 能否直接读剪贴板；在可等焦点的基础上再要求窗口已聚焦。
     * 为什么要聚焦：无焦点时读剪贴板在部分系统会被拒或读到旧内容，焦点到位才读最新口令。
     */
    fun canReadClipboard(
        privacyPolicyOk: Boolean,
        isFinishing: Boolean,
        isResumed: Boolean,
        isFragmentStateSaved: Boolean,
        hasWindowFocus: Boolean
    ): Boolean {
        return canAwaitWindowFocus(
            privacyPolicyOk,
            isFinishing,
            isResumed,
            isFragmentStateSaved
        ) && hasWindowFocus
    }
}
