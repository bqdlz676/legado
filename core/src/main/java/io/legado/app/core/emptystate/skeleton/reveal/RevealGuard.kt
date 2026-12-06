package io.legado.app.core.emptystate.skeleton.reveal

/**
 * 骨架兜底护栏：内容迟迟未就绪时，最长骨架时长一到必切，防止骨架一直呆住把页面锁死。
 *
 * 为什么单列护栏而不是塞进交接计划：正常交接由 [RevealPlan] 按就绪 + 最短时长推进；护栏是
 * 异常通路——链路卡住、信号丢失时的硬上限，到点强制切走，把画面交给上层兜底态。两条通路任一
 * 满足即切，护栏优先级不低于正常交接。时长由入参注入，本类不碰系统钟。
 *
 * @param maxSkeletonMs 最长骨架时长上限（毫秒）；≤0 兜底为 1，不设无限挂起。
 */
data class RevealGuard(
    val maxSkeletonMs: Int,
) {

    /** 非法值归一：上限至少 1ms，不允许归零变成立刻强切或永不强切。 */
    fun normalized(): RevealGuard = copy(maxSkeletonMs = maxSkeletonMs.coerceAtLeast(1))

    /** 是否已触顶：展示时长达到上限即强制切换，不论内容是否就绪。 */
    fun forceSwitch(shownMs: Long): Boolean =
        shownMs.coerceAtLeast(0L) >= normalized().maxSkeletonMs

    /**
     * 综合交接判定：触顶强切，或计划口径下就绪且挂够最短时长；任一成立即切。
     */
    fun shouldSwitch(contentReady: Boolean, shownMs: Long, plan: RevealPlan): Boolean =
        forceSwitch(shownMs) || plan.canHandOff(contentReady, shownMs)

    companion object {
        /** 默认上限 4000ms：超过即判为卡住，不再继续等骨架。 */
        const val DEFAULT_MAX_SKELETON_MS: Int = 4000
    }
}
