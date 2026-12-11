package io.legado.app.ui.book.read.ink

import kotlin.math.abs

/**
 * 翻页 / 点字音效的触发裁决 · **冻结件绕行件**。
 *
 * 为什么有这个文件：`patch244-sfx` 为了在"翻页成功""点字墨爆"两处放音效，改了
 * `InkReadController.kt`（把 `when (direction) {...}` 改成 `val moved = when ...` 再 `if (moved) trigger(...)`，
 * 另在 `onCenterTap` 里加一行 `trigger(...)`）。`InkReadController.kt` 在冻结名单里，6 处违规里有 3 处是它。
 *
 * 本件把"该不该响"抽成**纯函数**，让壳层在已有的观察通道（`pageTick` / 气泡内容）上判，
 * 控制器零改动。
 *
 * 判据来源（基线口径）：
 *  - `InkReadController.pageTick` 在 `turnPage` 与 `seekTo` 两条路径上都自增（见控制器 `:122` 声明、
 *    `:289` 翻页、`:466` 定位）；
 *  - 因此"tick 变了"不等于"翻页了"，还要看**页码是否只动了 ±1**：真翻页是邻页，跳章 / 定位是跳变。
 */
object InkSfxTriggerCore {

    /** 要放哪个音效。 */
    enum class Trigger {
        /** 什么都不放。 */
        NONE,

        /** 翻页音（`SFX_PAGE_TURN`）。 */
        PAGE_TURN,

        /** 点字墨爆音（`SFX_BUBBLE_INK`）。 */
        BUBBLE_INK,
    }

    /**
     * 裁决一次状态变化该放什么音。
     *
     * 优先级：气泡刚打开 > 翻页 > 不放。理由：点字会同时改变气泡内容但不改页码，
     * 若先判翻页会漏掉墨爆音。
     *
     * @param prevTick 上一帧的 `pageTick`
     * @param currTick 当前帧的 `pageTick`
     * @param prevPageIndex 上一帧页码；未知传 -1
     * @param currPageIndex 当前帧页码；未知传 -1
     * @param bubbleOpened 本帧气泡是否由无到有
     */
    fun decide(
        prevTick: Int,
        currTick: Int,
        prevPageIndex: Int,
        currPageIndex: Int,
        bubbleOpened: Boolean,
    ): Trigger {
        if (bubbleOpened) return Trigger.BUBBLE_INK
        if (currTick == prevTick) return Trigger.NONE
        if (prevPageIndex < 0 || currPageIndex < 0) return Trigger.NONE
        val step = currPageIndex - prevPageIndex
        return if (abs(step) == 1) Trigger.PAGE_TURN else Trigger.NONE
    }
}
