package io.legado.app.core.compute.card.watermark.sign

/**
 * 为什么需要它：署名条与正文最后一行相交就算被正文压住；冲突时按固定策略二选一——
 * 优先把署名下移到正文行下方，下移仍出画布才记为需要正文减行。判定纯矩形相交，不改原矩形。
 */
enum class GuardAction {
    /** 把署名条下移到正文最后一行下方。 */
    SHIFT_SIGNATURE_DOWN,

    /** 正文减一行让位（本层只记判定，减行由上层执行）。 */
    TRIM_BODY_LINE,
}

enum class GuardState {
    /** 无相交，署名位合法。 */
    OK,

    /** 相交，需按策略处置。 */
    CONFLICT,
}

/** 正文最后一行矩形（本包子内自用，避免跨包耦合）。 */
data class BodyLineBox(val x: Int, val y: Int, val width: Int, val height: Int) {
    /** 右边 x 坐标（不含）。 */
    val rightPx: Int get() = x + width

    /** 底边 y 坐标（不含）。 */
    val bottomPx: Int get() = y + height
}

data class GuardVerdict(
    val state: GuardState,
    val action: GuardAction,
    /** 处置后署名矩形（OK 时为原矩形）。 */
    val adjustedBand: SignatureBand,
    /** 与正文最后一行的纵向间隙（px）。 */
    val gapPx: Int,
    /** 下移后仍出画布：需要上层正文减行。 */
    val needsTrimBody: Boolean,
)

object SignatureGuards {

    /** 正文与署名之间的纵向间隙（px）。 */
    const val BODY_SIGNATURE_GAP_PX: Int = 8

    /** 固定策略：冲突先下移署名；下移不出画布即不动正文。 */
    val FIXED_ACTION: GuardAction = GuardAction.SHIFT_SIGNATURE_DOWN

    /** 矩形相交判定：有公共面积才算重叠，仅贴边不算。 */
    fun intersects(body: BodyLineBox, band: SignatureBand): Boolean =
        !(body.rightPx <= band.x || band.rightPx <= body.x ||
            body.bottomPx <= band.y || band.bottomPx <= body.y)

    /**
     * 遮挡守卫。
     * @param bodyLastLine 正文最后一行矩形。
     * @param band 当前署名条。
     * @param canvasHeightPx 画布高（px，非正当量按 1 兜底）。
     */
    fun guard(
        bodyLastLine: BodyLineBox,
        band: SignatureBand,
        canvasHeightPx: Int,
    ): GuardVerdict {
        val h = canvasHeightPx.coerceAtLeast(1)
        if (!intersects(bodyLastLine, band)) {
            return GuardVerdict(
                state = GuardState.OK,
                action = FIXED_ACTION,
                adjustedBand = band,
                gapPx = BODY_SIGNATURE_GAP_PX,
                needsTrimBody = false,
            )
        }
        val shiftedY = bodyLastLine.bottomPx + BODY_SIGNATURE_GAP_PX
        val fits = shiftedY + band.height <= h
        val adjusted = band.copy(y = shiftedY.coerceIn(0, (h - band.height).coerceAtLeast(0)))
        return GuardVerdict(
            state = GuardState.CONFLICT,
            action = FIXED_ACTION,
            adjustedBand = adjusted,
            gapPx = BODY_SIGNATURE_GAP_PX,
            needsTrimBody = !fits,
        )
    }
}
