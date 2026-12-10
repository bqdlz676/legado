package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageturn.PageturnHost
import io.legado.app.core.host.pageturn.TurnEvent
import io.legado.app.core.host.pageturn.TurnMark
import io.legado.app.core.host.pageturn.TurnStage
import io.legado.app.core.host.pageturn.TurnState
import io.legado.app.core.host.pageturn.TurnStats

/**
 * 翻页守卫 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 模型形状拆分（桥层裁决，不改 core、不改 app 既有断言）：
 * - app 面 [canTurn] 是纯布尔守卫：空目录 / 越界 / 同页拦截，规则对齐既有
 *   `ui2/reader/turn/TurnGuard`，本桥保留同一布尔口径，不引入 core 四态。
 * - core 面 [progress] 把当前页 / 总页 / 章内偏移 / 章内总页折算成全书百分比整数、
 *   剩余页数、章内百分比整数，并做越界钳位；钳位与四态迁移收口在 [PageturnHost]。
 *
 * 口径适配：
 * - 页码基：app 守卫与 core 进度均按 [0, total) 页域，直传不做 0↔1 基折算。
 * - 单位：core 百分比为整数（cur * 100 / total），桥层不出浮点进度标量；剩余页数整数。
 * - 越界：core 把 current / chapterOffset 钳到合法域并记 CLAMPED；app 守卫在布尔面直接拒绝。
 */
class TurnGuardBridge(
    private val host: PageturnHost = PageturnHost(),
) {

    /**
     * 能否从 [current] 翻到 [to]（app 守卫口径，对齐既有 TurnGuard）。
     * 否定条件任一成立即 false：目录为空（[total] ≤ 0）；当前页不在 [0,total)；
     * 目标页不在 [0,total)；目标与当前同页。
     */
    fun canTurn(total: Int, current: Int, to: Int): Boolean {
        if (total <= 0) return false
        if (current < 0 || current >= total) return false
        if (to < 0 || to >= total) return false
        return to != current
    }

    /** 两页是否同页；页号相等即同页，不依赖目录长度。 */
    fun isSamePage(a: Int, b: Int): Boolean = a == b

    /** 按当前页 / 总页 / 章内偏移 / 章内总页换算进度（core 口径，越界钳位）。 */
    fun progress(
        current: Int,
        total: Int,
        chapterOffset: Int,
        chapterTotal: Int,
        nowMs: Long = 0L,
    ): TurnState = host.dispatch(
        TurnEvent.Progress(current, total, chapterOffset, chapterTotal, nowMs),
    )

    /** 换算途中报错；已有进度保留不回滚。 */
    fun fail(reason: String): TurnState = host.dispatch(TurnEvent.Fail(reason))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): TurnState = host.dispatch(TurnEvent.Reset)

    /** core 进度快照（是否已配置 / 全书百分比 / 剩余页 / 章内百分比 / 是否钳位）。 */
    fun snapshot(): TurnState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): TurnStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): TurnMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): TurnStats = host.stats
}
