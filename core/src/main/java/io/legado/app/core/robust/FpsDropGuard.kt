package io.legado.app.core.robust

/**
 * 帧率掉线守卫（N-007）。
 *
 * 为什么要有它：掉帧不是「卡一下」这么简单 —— 一旦持续掉，粒子/辉光/毛玻璃这些吃帧预算的效果会被成片拖慢，
 * 用户体感从「高级」直接掉到「坏了」。守卫的作用是分级降复杂度，而不是砍掉效果本身。
 *
 * 适用条件：沙盘 3D、墨爆粒子、暖金辉光、毛玻璃遮蔽这类可降级的效果层。
 * 不适用：文本排版（排版掉了就是错字，不能降级）。
 *
 * 刻意不持线程、不起定时器、不引 Android：每帧由渲染侧把耗时喂进 [onFrame]，
 * 这样它可以在纯 JVM 单测里按帧序列回放验证，也不会和渲染生命周期打架。
 */
class FpsDropGuard(
    /** 单帧预算（毫秒）。16ms ≈ 60fps；调用方传自身设备校准后的预算时以调用方为准。 */
    private val budgetMs: Float = DEFAULT_BUDGET_MS,
) {

    /** 降级等级。只有三档：再多档位在真机上没人能分辨，只会让实现变复杂。 */
    enum class Level {
        /** 全效果。 */
        L0,

        /** 减量：粒子数与辉光层数下调，动画时长不变。 */
        L1,

        /** 简化：关高频后处理，保留静态观感与主体绘制。 */
        L2,
    }

    var level: Level = Level.L0
        private set

    private var overStreak: Int = 0
    private var underStreak: Int = 0

    /**
     * 喂一帧耗时，返回当前应处的等级。
     *
     * 为什么升档要连续帧数、降档也要连续帧数：单帧抖动（GC、系统调度）不该引起等级跳变，
     * 否则界面会在两档之间来回闪，比一直低档更难看。降档门槛比升档更严（5 帧 vs 3 帧），
     * 是因为「刚恢复就全开」最容易立刻再掉回去，形成锯齿。
     */
    fun onFrame(frameMs: Float): Level {
        if (frameMs > budgetMs) {
            overStreak += 1
            underStreak = 0
            if (overStreak >= L2_STREAK) {
                level = Level.L2
            } else if (overStreak >= L1_STREAK) {
                level = Level.L1
            }
        } else {
            underStreak += 1
            overStreak = 0
            if (underStreak >= RECOVER_STREAK) {
                level = Level.L0
            } else if (level == Level.L2 && underStreak >= L2_RECOVER_STREAK) {
                // 从 L2 逐级回落：先回 L1 观察，不要一步到 L0
                level = Level.L1
            }
        }
        return level
    }

    /** 换页/换场景时清零：上一场的高负载不该把新场景按在低档。 */
    fun reset() {
        level = Level.L0
        overStreak = 0
        underStreak = 0
    }

    companion object {
        const val DEFAULT_BUDGET_MS: Float = 16f
        const val L1_STREAK: Int = 3
        const val L2_STREAK: Int = 6
        const val L2_RECOVER_STREAK: Int = 3
        const val RECOVER_STREAK: Int = 5
    }
}
