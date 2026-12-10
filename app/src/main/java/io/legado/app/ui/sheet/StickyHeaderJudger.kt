package io.legado.app.ui.sheet

/**
 * 表头吸顶判定器（纯 JVM 状态机，无 android / androidx 依赖，可直接跑单测）。
 *
 * 〔判定顺序·固定序〕每一帧按下列顺序过闸，前序命中即拒绝、不再后移相位：
 *  1. 几何非法：表头高度非正 / 阈值越界；
 *  2. 同帧重复：帧标识与上一合法帧相同；
 *  3. 滚动量为负；
 *  4. 滚动量超过内容总高；
 *  5. 内容为空；
 *  6. 合法帧迁移：未吸顶 → 越表头底部吸顶；已吸顶 → 滞回带内或快甩则回弹。
 *
 * 〔偏移换算〕偏移量全部由本件给出；面板升降归 SheetHostContract，列宽归
 * TableColumnWidthAllocator，分页归 TablePageState，互不越界。
 */
class StickyHeaderJudger(
    private val geometry: StickyHeaderGeometry,
) {

    /** 当前相位；拒绝帧保留上一合法相位。 */
    var phase: StickyHeaderPhase = StickyHeaderPhase.UNSTUCK
        private set

    /** 上一合法帧标识；初值 -1 表示尚无帧。 */
    private var lastFrameToken: Long = -1L

    /** 几何校验缓存：几何非法时缓存拒绝原因，避免每帧重判。 */
    private val geometryReject: StickyHeaderRejectReason? = validateGeometry(geometry)

    private fun validateGeometry(g: StickyHeaderGeometry): StickyHeaderRejectReason? {
        if (g.headerHeightPx <= 0f) return StickyHeaderRejectReason.HEADER_HEIGHT_NOT_POSITIVE
        if (g.releaseBackFraction <= 0f || g.releaseBackFraction >= 1f) {
            return StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE
        }
        if (g.flickVelocityPxPerSec < 0f) return StickyHeaderRejectReason.RELEASE_THRESHOLD_OUT_OF_RANGE
        return null
    }

    /**
     * 判定一帧：返回吸顶 / 未吸顶 / 拒绝三态之一；非法帧不改 [phase]、不推进帧标识。
     */
    fun judge(frame: StickyFrame): StickyHeaderDecision {
        geometryReject?.let { return StickyHeaderDecision.Rejected(it, phase) }

        if (frame.frameToken == lastFrameToken) {
            return StickyHeaderDecision.Rejected(StickyHeaderRejectReason.DUPLICATE_FRAME, phase)
        }
        if (frame.scrollOffsetPx < 0f) {
            return StickyHeaderDecision.Rejected(StickyHeaderRejectReason.SCROLL_OFFSET_NEGATIVE, phase)
        }
        if (geometry.contentHeightPx <= 0f) {
            return StickyHeaderDecision.Rejected(StickyHeaderRejectReason.EMPTY_CONTENT_WHEN_STUCK, phase)
        }
        if (frame.scrollOffsetPx > geometry.contentHeightPx + StickyHeaderTokens.GEOMETRY_EPSILON) {
            return StickyHeaderDecision.Rejected(StickyHeaderRejectReason.SCROLL_OFFSET_EXCEEDS_CONTENT, phase)
        }

        val nextPhase = nextPhase(phase, frame)
        phase = nextPhase
        lastFrameToken = frame.frameToken
        return decisionFor(nextPhase, frame)
    }

    /** 相位迁移：未吸顶越过表头底部即吸顶；已吸顶回落滞回带内或快甩上抛即回弹。 */
    private fun nextPhase(current: StickyHeaderPhase, frame: StickyFrame): StickyHeaderPhase {
        val stickThreshold = geometry.headerHeightPx
        val releaseBackLimit = geometry.headerHeightPx * geometry.releaseBackFraction
        // 严格小于：恰等于速度阈值不算快甩，与 SheetHostContract 速度判据「严格 >」同口径。
        val flickUp = frame.velocityPxPerSec < -geometry.flickVelocityPxPerSec
        return when (current) {
            StickyHeaderPhase.UNSTUCK ->
                if (frame.scrollOffsetPx >= stickThreshold) StickyHeaderPhase.STUCK else StickyHeaderPhase.UNSTUCK
            StickyHeaderPhase.STUCK ->
                if (frame.scrollOffsetPx <= releaseBackLimit || flickUp) {
                    StickyHeaderPhase.UNSTUCK
                } else {
                    StickyHeaderPhase.STUCK
                }
        }
    }

    /** 偏移换算：吸顶表头固定 0；未吸顶表头随滚动上滑；内容偏移按表头高度回算。 */
    private fun decisionFor(phase: StickyHeaderPhase, frame: StickyFrame): StickyHeaderDecision =
        when (phase) {
            StickyHeaderPhase.STUCK -> StickyHeaderDecision.Stuck(
                pinnedHeaderOffsetPx = 0f,
                contentOffsetPx = geometry.headerHeightPx - frame.scrollOffsetPx,
            )
            StickyHeaderPhase.UNSTUCK -> StickyHeaderDecision.Unstuck(
                slidingHeaderOffsetPx = -frame.scrollOffsetPx,
            )
        }
}
