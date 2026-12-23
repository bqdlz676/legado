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

        /**
         * 上一档；已在 L0 保持 L0。回升用：
         * 降档是「这一帧画不完就先少画」的临时让步，不是永久判决——机器变凉、视口变小、
         * 用户停止拖拽之后必须能还回去，否则一次卡顿会让整场都停在最糙的那一档。
         */
        fun prev(): Level = when (this) {
            L0 -> L0
            L1 -> L0
            L2 -> L1
            L3 -> L2
            L4 -> L3
        }
    }

    private var overBudgetFrames: Int = 0

    /** 连续在预算内的帧数：攒够 [RECOVER_FRAMES] 才回升一档，避免在档位边界来回抖。 */
    private var underBudgetFrames: Int = 0

    /** 当前档位；对外只读。 */
    var level: Level = Level.L0
        private set

    /**
     * 喂一帧：dtSec 为帧间隔秒。连续超预算满 [OVER_BUDGET_FRAMES] 进一档并清零超支计数；
     * 任一帧回到预算内即清零超支计数（不立刻回档）；连续在预算内满 [RECOVER_FRAMES]
     * 才回升一档——降是为当下让路，升是给已恢复的机器还回去。
     */
    fun recordFrame(dtSec: Double) {
        val overBudget = dtSec * 1000.0 > ComponentPalette.FRAME_BUDGET_MS
        if (overBudget) {
            overBudgetFrames += 1
            underBudgetFrames = 0
            if (overBudgetFrames >= OVER_BUDGET_FRAMES) {
                level = level.next()
                overBudgetFrames = 0
            }
        } else {
            overBudgetFrames = 0
            // 回升判据用「连续在预算内」而不是「累计在预算内」：累计口径下偶发一次卡顿
            // 抵消不掉，档位只会一路往下走；连续口径才对应「现在真的稳了」。
            underBudgetFrames += 1
            if (underBudgetFrames >= RECOVER_FRAMES && level != Level.L0) {
                level = level.prev()
                underBudgetFrames = 0
            }
        }
    }

    // 阈值可见性为 internal：单测要按「恰好第 600 帧回升」断言，而不是在测试里
    // 再抄一份 600 —— 抄一份就多一个会和实现分叉的字面量。
    internal companion object {
        /** 连续超预算帧数阈值（冲突 20：连续 3 帧超预算即逐级降）。 */
        const val OVER_BUDGET_FRAMES: Int = 3

        /**
         * 回升所需连续在预算内的帧数：60fps 下约 10 秒。
         * 定 10 秒而不是几帧，是因为视口刚变小时前几帧本就在预算内，立刻回升会形成
         * 「降—升」抖动；10 秒是肉眼可感的「这段确实顺了」，也不至于让用户等太久。
         */
        const val RECOVER_FRAMES: Int = 600
    }
}
