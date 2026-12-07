package io.legado.app.core.host.marginnote

/**
 * 批注摆放宿主：给定锚点 y 与页高，算出注文本上下位置、可用最大高度、是否上下翻转。
 * 为什么判定集中在这里：翻页与重排都会重算摆放，散落到视图层会出现两套翻转规则；
 * 适用条件：纯内存整数几何，不做 IO，不等异步，不取系统时钟。
 */
class MarginnoteHost {

    /**
     * 主入口：先做入参闸，再按下优、上翻、两侧皆不足降级的顺序给结果。
     * 二阶影响：摆放结果被引线与避让模块消费，故坐标一律闭区间边界对齐留白线，
     * 不允许注文框压到上下留白。
     */
    fun place(input: MarginnoteInput): MarginnoteResult {
        if (input.noteHeight < 0 || input.topReserve < 0 || input.bottomReserve < 0) {
            return MarginnoteResult.Failed(
                code = MarginnoteKey.CODE_NEGATIVE,
                reasonKey = MarginnoteKey.KEY_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.pageHeight <= 0) {
            return MarginnoteResult.Failed(
                code = MarginnoteKey.CODE_PAGE_ZERO,
                reasonKey = MarginnoteKey.KEY_PAGE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.topReserve + input.bottomReserve >= input.pageHeight) {
            return MarginnoteResult.Failed(
                code = MarginnoteKey.CODE_RESERVE_OVER,
                reasonKey = MarginnoteKey.KEY_RESERVE_OVER,
                nowMs = input.nowMs
            )
        }
        if (input.anchorY < 0 || input.anchorY >= input.pageHeight) {
            return MarginnoteResult.Failed(
                code = MarginnoteKey.CODE_ANCHOR_OOB,
                reasonKey = MarginnoteKey.KEY_ANCHOR_OOB,
                nowMs = input.nowMs
            )
        }
        if (input.noteHeight == 0) {
            return MarginnoteResult.Empty(
                reasonKey = MarginnoteKey.KEY_NOTE_ZERO,
                nowMs = input.nowMs
            )
        }

        val availTop = input.topReserve
        val availBottom = input.pageHeight - input.bottomReserve
        val belowAvail = availBottom - (input.anchorY + MarginnoteKey.GAP)
        val aboveAvail = input.anchorY - MarginnoteKey.GAP - availTop

        if (input.noteHeight <= belowAvail) {
            val noteTop = input.anchorY + MarginnoteKey.GAP
            val noteBottom = noteTop + input.noteHeight
            return MarginnoteResult.Ready(
                anchorY = input.anchorY,
                noteTopY = noteTop,
                noteBottomY = noteBottom,
                availMaxHeight = belowAvail,
                flipped = false,
                nowMs = input.nowMs
            )
        }
        if (input.noteHeight <= aboveAvail) {
            val noteBottom = input.anchorY - MarginnoteKey.GAP
            val noteTop = noteBottom - input.noteHeight
            return MarginnoteResult.Ready(
                anchorY = input.anchorY,
                noteTopY = noteTop,
                noteBottomY = noteBottom,
                availMaxHeight = aboveAvail,
                flipped = true,
                nowMs = input.nowMs
            )
        }

        val clamped = if (belowAvail >= aboveAvail) {
            belowAvail
        } else {
            aboveAvail
        }.coerceAtLeast(0)
        val preferredBelow = belowAvail >= aboveAvail
        val noteTop: Int
        val noteBottom: Int
        if (preferredBelow) {
            noteTop = input.anchorY + MarginnoteKey.GAP
            noteBottom = noteTop + clamped
        } else {
            noteBottom = input.anchorY - MarginnoteKey.GAP
            noteTop = noteBottom - clamped
        }
        return MarginnoteResult.Degraded(
            anchorY = input.anchorY,
            noteTopY = noteTop,
            noteBottomY = noteBottom,
            clampedHeight = clamped,
            preferredBelow = preferredBelow,
            nowMs = input.nowMs
        )
    }

    /** 翻转方向：Ready 直接报 flipped；Degraded 报优选方向；其余状态不翻转。 */
    fun flipOf(result: MarginnoteResult): Boolean = when (result) {
        is MarginnoteResult.Ready -> result.flipped
        is MarginnoteResult.Degraded -> !result.preferredBelow
        is MarginnoteResult.Empty -> false
        is MarginnoteResult.Failed -> false
    }

    /** 结果在注文框纵向上占的高度，四态各自口径一致，供统计与占位复用。 */
    fun spanOf(result: MarginnoteResult): Int = when (result) {
        is MarginnoteResult.Ready -> result.noteBottomY - result.noteTopY
        is MarginnoteResult.Degraded -> result.noteBottomY - result.noteTopY
        is MarginnoteResult.Empty -> 0
        is MarginnoteResult.Failed -> 0
    }
}
