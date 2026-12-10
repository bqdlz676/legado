package io.legado.app.ui.epub

/**
 * WB332 · EPUB 章节内跳转锚点定位与滚动偏移裁决纯函数归约器（无状态、无平台依赖，
 * JVM 单测可直调）。
 *
 * 为什么存在：把「锚点表 + 目标锚点 id + 章长 + 请求偏移」四元输入收成封闭裁决——
 * 命中锚点定位、未命中回顶层、负偏移夹 0、超章长夹尾、重复 id 取首现、脏数据拒绝。
 * 函数不改入参、不持可变字段、不做 IO、不解析 HTML、不读系统时钟；同输入幂等复现同一
 * 结论。HTML 抓取、锚点表构建、视图滚动归接线层，本件只消费已摘平的 [AnchorEntry] 列表。
 *
 * 〔校验顺序固定〕章长非法 → 锚点表为空 → 锚点 id 空白 → 未命中回顶层 → 锚点基准偏移
 * 越界拒绝 → 命中定位并裁决偏移；首个失败即返回对应分支，保证同一输入两次裁决走同一分支。
 *
 * 纯性约束：只引本包类型；不 `import android.*` / `androidx.*`；不读系统、不引外部库。
 */
object EpubAnchorResolver {

    /**
     * 章节内跳转裁决入口。
     *
     * @param anchors 本章已摘平的锚点表；空表落 [AnchorRejectReason.EMPTY_ANCHOR_TABLE]
     * @param anchorId 目标锚点身份键；空白串落 [AnchorRejectReason.BLANK_ANCHOR_ID]
     * @param chapterLength 章节内容长度（半开区间口径）；0 落 [AnchorRejectReason.EMPTY_CHAPTER]，
     *        负值落 [AnchorRejectReason.INVALID_CHAPTER_LENGTH]
     * @param requestedOffset 请求滚动偏移（0 起始）；负值夹 0，越过章长夹到 chapterLength - 1
     * @return [EpubAnchorState.Located] / [EpubAnchorState.FallbackTop] /
     *         [EpubAnchorState.Rejected] 三态之一，禁 `null`
     */
    fun resolve(
        anchors: List<AnchorEntry>,
        anchorId: String,
        chapterLength: Int,
        requestedOffset: Int,
    ): EpubAnchorState {
        if (chapterLength == 0) {
            return EpubAnchorState.Rejected(
                reason = AnchorRejectReason.EMPTY_CHAPTER,
                message = "章长为 0，章节无内容，无合法滚动偏移区间。",
            )
        }
        if (chapterLength < 0) {
            return EpubAnchorState.Rejected(
                reason = AnchorRejectReason.INVALID_CHAPTER_LENGTH,
                message = "章长 $chapterLength 为负值，章节长度记录不可用。",
            )
        }
        if (anchors.isEmpty()) {
            return EpubAnchorState.Rejected(
                reason = AnchorRejectReason.EMPTY_ANCHOR_TABLE,
                message = "锚点表为空，章节内无锚点可定位。",
            )
        }
        if (anchorId.isBlank()) {
            return EpubAnchorState.Rejected(
                reason = AnchorRejectReason.BLANK_ANCHOR_ID,
                message = "目标锚点 id 为空白串，无身份线索可匹配。",
            )
        }

        val matches = anchors.filter { it.id == anchorId }
        if (matches.isEmpty()) {
            return EpubAnchorState.FallbackTop(
                anchorId = anchorId,
                finalOffset = 0,
                message = "锚点 id「$anchorId」在锚点表内未命中，回退到章节顶层偏移 0。",
            )
        }

        val first = matches.first()
        if (first.position < 0 || first.position >= chapterLength) {
            return EpubAnchorState.Rejected(
                reason = AnchorRejectReason.DIRTY_ANCHOR_POSITION,
                message = "命中锚点「$anchorId」的基准偏移 ${first.position} 落在章节区间 [0, $chapterLength) 之外，锚点表数据脏。",
            )
        }

        val match = if (matches.size > 1) {
            AnchorMatch.DUPLICATE_FIRST
        } else {
            AnchorMatch.UNIQUE
        }
        val clamped = clampOffset(requestedOffset, chapterLength)
        return EpubAnchorState.Located(
            anchorId = anchorId,
            anchorPosition = first.position,
            match = match,
            occurrenceCount = matches.size,
            finalOffset = clamped.offset,
            clamp = clamped.kind,
            message = locatedMessage(match, first.position, matches.size, clamped.kind),
        )
    }

    /**
     * 偏移夹取：合法区间 `[0, chapterLength - 1]`；负向夹到 0，越尾夹到章长末位，原位保留。
     */
    private fun clampOffset(offset: Int, chapterLength: Int): ClampedOffset {
        if (offset < 0) {
            return ClampedOffset(offset = 0, kind = OffsetClamp.TO_ZERO)
        }
        if (offset >= chapterLength) {
            return ClampedOffset(offset = chapterLength - 1, kind = OffsetClamp.TO_TAIL)
        }
        return ClampedOffset(offset = offset, kind = OffsetClamp.NONE)
    }

    /** 命中态文案：重复首现与夹取方式分别留痕，便于接线层核对提示。 */
    private fun locatedMessage(
        match: AnchorMatch,
        position: Int,
        occurrenceCount: Int,
        clamp: OffsetClamp,
    ): String {
        val matchText = if (match == AnchorMatch.DUPLICATE_FIRST) {
            "重复 id 共 $occurrenceCount 条，取首现基准偏移 $position"
        } else {
            "唯一命中基准偏移 $position"
        }
        val clampText = when (clamp) {
            OffsetClamp.NONE -> "偏移原样保留"
            OffsetClamp.TO_ZERO -> "负偏移夹到起点 0"
            OffsetClamp.TO_TAIL -> "越尾偏移夹到章长末位"
        }
        return "$matchText；$clampText。"
    }

    /** 夹取中间记录：裁决后的偏移与夹取口径，不对外暴露。 */
    private data class ClampedOffset(
        val offset: Int,
        val kind: OffsetClamp,
    )
}
