package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.BOTH_MISSING
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.CHAPTER_NUMBER_INVALID
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.MARKER_TOO_LONG
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.PAGE_INVALID
import io.legado.app.core.quote.QuoteCitationMarkerRejectReason.TOO_MANY_MARKERS
import io.legado.app.core.quote.QuoteCitationMarkerResult.Formatted
import io.legado.app.core.quote.QuoteCitationMarkerResult.Rejected
import io.legado.app.core.quote.QuoteCitationSegmentKind.CHAPTER_NUMBER
import io.legado.app.core.quote.QuoteCitationSegmentKind.CHAPTER_TITLE
import io.legado.app.core.quote.QuoteCitationSegmentKind.PAGE

/**
 * 引文页码与章节标记拼接纯函数状态机：把一批结构化定位标记拼成固定前缀短标记，
 * 多段标记按首现序去重，畸形输入走封闭拒绝分支。
 *
 * 为什么存在：分享卡与批注需要一行可回源的定位短标记；页码 / 章节序号 / 章节名各自的
 * 前缀格式、分段顺序、缺失省略与重复去重必须在纯 JVM 内核里确定，避免两次导出落串漂移。
 * 本件不读平台类型、不起线程、不写文件系统，纯 JVM 可被单测；接线层只消费
 * [QuoteCitationMarkerResult] 快照贴到卡片或导出层。
 *
 * 〔口径冻结〕
 * - 分段顺序固定：页码 → 章节序号 → 章节名；段间用 [CITATION_MARKER_SEGMENT_SEPARATOR]
 *   连接；无页码则省略页码段，无章节名则省略章节名段，不补占位标点。
 * - 校验顺序固定：标记数超上限 → 页码非法 → 章节序号非法 → 章节名超长 → 定位双缺失；
 *   首个失败即返回，保证同输入两次格式化走同一分支、结果确定。
 * - 重复判定：页码 / 章节序号 / 归一章节名三元组逐字相等即视为重复；保留首现条目，重复
 *   条数随成品回带，不依赖哈希遍历序。
 * - 章节名归一仅去首尾空白；大小写 / 全半角折叠归文本规范化层，本件不做。
 */
object QuoteCitationFormatter {

    /**
     * 格式化入口：条数闸 → 逐条校验 → 去重 → 按固定序拼接，返回封闭结果。
     *
     * @param markers 定位标记清单；条数超 [MAX_CITATION_MARKER_COUNT] 落
     *   [QuoteCitationMarkerRejectReason.TOO_MANY_MARKERS]
     */
    fun format(markers: List<QuoteCitationMarker>): QuoteCitationMarkerResult {
        if (markers.size > MAX_CITATION_MARKER_COUNT) {
            return Rejected(
                reasonCode = TOO_MANY_MARKERS,
                reason = "标记数 ${markers.size} 超过硬上限 $MAX_CITATION_MARKER_COUNT；" +
                    "整批拒绝，不在内核静默截断",
                offendingIndex = null,
            )
        }

        markers.forEachIndexed { index, marker ->
            if (marker.page != null && marker.page <= 0) {
                return Rejected(
                    reasonCode = PAGE_INVALID,
                    reason = "页码 ${marker.page} 为非正整数；页码须 ≥ 1，不按 0 或末页兜底",
                    offendingIndex = index,
                )
            }
            if (marker.chapterNumber != null && marker.chapterNumber <= 0) {
                return Rejected(
                    reasonCode = CHAPTER_NUMBER_INVALID,
                    reason = "章节序号 ${marker.chapterNumber} 为非正整数；序号须 ≥ 1，" +
                        "不按 0 或末章兜底",
                    offendingIndex = index,
                )
            }
            val title = marker.chapterTitle.trim()
            if (title.length > MAX_CITATION_MARKER_TEXT_LENGTH) {
                return Rejected(
                    reasonCode = MARKER_TOO_LONG,
                    reason = "章节名 ${title.length} 码元超过上限 $MAX_CITATION_MARKER_TEXT_LENGTH；" +
                        "整条拒绝，不做前缀截断",
                    offendingIndex = index,
                )
            }
            val chapterAbsent = marker.chapterNumber == null && title.isEmpty()
            if (marker.page == null && chapterAbsent) {
                return Rejected(
                    reasonCode = BOTH_MISSING,
                    reason = "页码与章节（序号 / 名）同时缺失；引文无定位坐标，须上层补定位后再格式化",
                    offendingIndex = index,
                )
            }
        }

        val registry = LinkedHashMap<QuoteCitationMarkerKey, QuoteCitationMarkerText>()
        var duplicateCount = 0
        var omittedTitles = 0

        markers.forEach { marker ->
            val title = marker.chapterTitle.trim()
            val key = QuoteCitationMarkerKey(marker.page, marker.chapterNumber, title)
            if (registry.containsKey(key)) {
                duplicateCount += 1
                return@forEach
            }
            if (title.isEmpty()) {
                omittedTitles += 1
            }
            registry[key] = buildMarker(marker, title)
        }

        return Formatted(
            markers = registry.values.toList(),
            duplicateCount = duplicateCount,
            omittedTitles = omittedTitles,
        )
    }

    /** 按 [QuoteCitationMarkerEvent.Format] 推进；事件口径与 [format] 一致。 */
    fun formatEvent(event: QuoteCitationMarkerEvent.Format): QuoteCitationMarkerResult =
        format(event.markers)

    /** 去重键：三元组逐字相等即同一条标记；章节名已归一去首尾空白。 */
    private data class QuoteCitationMarkerKey(
        val page: Int?,
        val chapterNumber: Int?,
        val chapterTitle: String,
    )

    /** 按固定分段序拼接单条标记：页码 → 章节序号 → 章节名；空段不参与落串。 */
    private fun buildMarker(
        marker: QuoteCitationMarker,
        title: String,
    ): QuoteCitationMarkerText {
        val segments = mutableListOf<QuoteCitationSegmentKind>()
        val parts = mutableListOf<String>()

        marker.page?.let { page ->
            segments += PAGE
            parts += CITATION_MARKER_PAGE_PREFIX + page
        }
        marker.chapterNumber?.let { number ->
            segments += CHAPTER_NUMBER
            parts += CITATION_MARKER_CHAPTER_PREFIX + number + CITATION_MARKER_CHAPTER_SUFFIX
        }
        if (title.isNotEmpty()) {
            segments += CHAPTER_TITLE
            parts += title
        }

        return QuoteCitationMarkerText(
            text = parts.joinToString(CITATION_MARKER_SEGMENT_SEPARATOR),
            page = marker.page,
            chapterNumber = marker.chapterNumber,
            chapterTitle = title,
            segments = segments.toList(),
        )
    }
}
