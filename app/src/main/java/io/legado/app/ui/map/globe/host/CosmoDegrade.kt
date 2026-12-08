package io.legado.app.ui.map.globe.host

import io.legado.app.ui.components.ComponentPalette

/**
 * 道相性能降级阶梯（切片-27 冲突 20、§4.5 第 4 条；纯 JVM，无计时器、无线程）。
 *
 * 连续 [OVER_BUDGET_FRAMES] 帧超 [ComponentPalette.FRAME_BUDGET_MS]（16ms）逐级降：
 * L0 全显 → L1 隐五方锚点 → L2 隐物候锋线 → L3 卦条降静态高亮 → L4 直射点光晕单层。
 * 不改布局、不动选中态；阶梯只降不升（回升档位待真机 / bench 回填 🟢黄，冲突 20 第 4 条）。
 *
 * 喂帧入口 [recordFrame] 由宿主帧节拍逐帧调用，复用既有帧循环，不另起定时器 / 后台线程；
 * 档位开关供图层 / 挂件消费侧读取，本状态机不直接改绘制件（绘制件属已交付冻结文件）。
 */
class CosmoDegrade {

    /**
     * 阶梯档位；四个开关与冲突 20 降级顺序一一对应。
     *
     * @param anchorsHidden 隐五方锚点（第一档）；
     * @param houLineHidden 隐物候锋线（第二档）；
     * @param stripStatic 卦条停连续推进动画、只留静态高亮（第三档）；
     * @param singleGlow 直射点光晕降为单层（第四档）。
     */
    enum class Level(
        val anchorsHidden: Boolean,
        val houLineHidden: Boolean,
        val stripStatic: Boolean,
        val singleGlow: Boolean,
    ) {
        L0(false, false, false, false),
        L1(true, false, false, false),
        L2(true, true, false, false),
        L3(true, true, true, false),
        L4(true, true, true, true),
        ;

        /** 下一档；已到底保持 L4，不越界。 */
        fun next(): Level = when (this) {
            L0 -> L1
            L1 -> L2
            L2 -> L3
            L3 -> L4
            L4 -> L4
        }
    }

    private var overBudgetFrames: Int = 0

    /** 当前档位；对外只读。 */
    var level: Level = Level.L0
        private set

    /**
     * 喂一帧：dtSec 为帧间隔秒。连续超预算满阈值进一档并清零计数；
     * 任一帧回到预算内即清零连续超支计数（停步但不回档）。
     */
    fun recordFrame(dtSec: Double) {
        val overBudget = dtSec * 1000.0 > ComponentPalette.FRAME_BUDGET_MS
        overBudgetFrames = if (overBudget) overBudgetFrames + 1 else 0
        if (overBudgetFrames >= OVER_BUDGET_FRAMES) {
            level = level.next()
            overBudgetFrames = 0
        }
    }

    private companion object {
        /** 连续超预算帧数阈值（冲突 20：连续 3 帧超预算即逐级降）。 */
        const val OVER_BUDGET_FRAMES: Int = 3
    }
}
