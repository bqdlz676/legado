package io.legado.app.core.text.layout.spread

/**
 * 对开翻页统计快照：模式、对开次数、降级次数、翻页次数、钳制次数。
 *
 * 〔口径〕统计只做不可变累加快照，不回写布局 / 判定 / 插值结果；每次记录由
 * 上层把旧快照与新事件喂入，返回新快照。次数按事件计，不按页计。
 */
data class SpreadStats(
    val mode: SpreadMode,
    val spreadCount: Int,
    val degradeCount: Int,
    val turnCount: Int,
    val clampedCount: Int,
) {

    companion object {

        /** 空快照；模式缺省单页，各次数记 0。 */
        fun empty(mode: SpreadMode = SpreadMode.SINGLE): SpreadStats =
            SpreadStats(mode = mode, spreadCount = 0, degradeCount = 0, turnCount = 0, clampedCount = 0)

        /**
         * 记一次布局求解：对开成立计对开次数；被压回单页计降级次数。
         * 快照模式取本次布局的实际模式。
         */
        fun recordLayout(layout: SpreadLayout, acc: SpreadStats): SpreadStats {
            val spread = if (layout.isSpread) 1 else 0
            val degrade = if (layout.singleOnly) 1 else 0
            return acc.copy(
                mode = layout.mode,
                spreadCount = acc.spreadCount + spread,
                degradeCount = acc.degradeCount + degrade,
            )
        }

        /** 记一次松手判定：真正换页（动画播放）才计翻页次数；被拒 / 弹回不计。 */
        fun recordTurn(decision: ReleaseDecision, acc: SpreadStats): SpreadStats {
            val turned = if (decision.animate) 1 else 0
            return acc.copy(turnCount = acc.turnCount + turned)
        }

        /** 记一次页角插值：落点被越界钳制计钳制次数。 */
        fun recordCorner(corner: CornerResult, acc: SpreadStats): SpreadStats {
            val clamped = if (corner.clamped) 1 else 0
            return acc.copy(clampedCount = acc.clampedCount + clamped)
        }
    }
}
