package io.legado.app.core.host.skintoken

import io.legado.app.core.host.skintoken.SkintokenStats
import io.legado.app.core.host.skintoken.TokenEntry
import io.legado.app.core.host.skintoken.TokenEvent
import io.legado.app.core.host.skintoken.TokenKind
import io.legado.app.core.host.skintoken.TokenMark
import io.legado.app.core.host.skintoken.TokenSource
import io.legado.app.core.host.skintoken.TokenStage
import io.legado.app.core.host.skintoken.TokenState

/**
 * 皮肤令牌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，默认色表与
 * 回退规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不取系统时钟、
 * 不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 四组令牌缺省解析到包内默认色。
 * - ② 有效覆盖色替换默认色，来源记 OVERRIDE。
 * - ③ 覆盖为 null 或缺令牌回退默认色，标 fallback 并置 Degraded。
 * - ④ 覆盖色打包非法拒入，条目仍落默认色。
 * - ⑤ 批量解析时缺省种类同样回退默认色，条目按令牌种类声明顺序排列。
 * - ⑥ 四态 Ready / Degraded（发生过回退）/ Empty（尚无解析）/ Failed。
 */
class SkintokenHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 包内默认色表：纸 / 墨 / 金 / 朱。 */
        val DEFAULTS: Map<TokenKind, Int> = mapOf(
            TokenKind.PAPER to 0xF5EFE0,
            TokenKind.INK to 0x2B2620,
            TokenKind.GOLD to 0xC9A24B,
            TokenKind.VERMILION to 0xB03A2E,
        )
    }

    /** 当前令牌快照（不可变，外部只读）。 */
    var state: TokenState = TokenState(entries = emptyList(), resolved = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TokenStage = TokenStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TokenMark = TokenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SkintokenStats = SkintokenStats.Empty
        private set

    /** 已解析条目按种类暂存。 */
    private var entries: Map<TokenKind, TokenEntry> = emptyMap()

    /** 降级置位：走过回退即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TokenEvent): TokenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TokenEvent.Resolve -> onResolve(event.kind, event.overrideColor)
            is TokenEvent.ResolveAll -> onResolveAll(event.overrides)
            is TokenEvent.Reset -> onReset()
        }
    }

    private fun onResolve(kind: TokenKind, overrideColor: Int?): TokenState {
        if (stage == TokenStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        val defaultColor = DEFAULTS.getValue(kind)
        if (overrideColor == null) {
            applyFallback(kind = kind, defaultColor = defaultColor, mark = TokenMark.FALLBACK)
            return publish()
        }
        if (overrideColor !in 0..COLOR_MASK) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            applyFallback(kind = kind, defaultColor = defaultColor, mark = TokenMark.REJECTED)
            return publish()
        }
        val entry = TokenEntry(
            kind = kind,
            color = overrideColor,
            source = TokenSource.OVERRIDE,
            fallback = false,
        )
        entries = entries + (kind to entry)
        lastMark = TokenMark.PLAIN
        stats = stats.copy(overrideCount = stats.overrideCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onResolveAll(overrides: Map<TokenKind, Int>): TokenState {
        if (stage == TokenStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        for (kind in TokenKind.values()) {
            onResolve(kind = kind, overrideColor = overrides[kind])
        }
        return publish()
    }

    private fun applyFallback(kind: TokenKind, defaultColor: Int, mark: TokenMark) {
        val entry = TokenEntry(
            kind = kind,
            color = defaultColor,
            source = TokenSource.DEFAULT,
            fallback = true,
        )
        entries = entries + (kind to entry)
        lastMark = mark
        degraded = true
        stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun onReset(): TokenState {
        entries = emptyMap()
        degraded = false
        stage = TokenStage.Empty
        reason = ""
        lastMark = TokenMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == TokenStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> TokenStage.Empty
            degraded -> TokenStage.Degraded
            else -> TokenStage.Ready
        }
    }

    private fun reject(message: String): TokenState {
        reason = message
        lastMark = TokenMark.REJECTED
        refreshStage()
        return publish()
    }

    private fun publish(): TokenState {
        val ordered = TokenKind.values().mapNotNull { entries[it] }
        state = TokenState(entries = ordered, resolved = ordered.size)
        return state
    }
}
