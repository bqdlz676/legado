package io.legado.app.core.a2.notex2

import kotlin.math.abs

/**
 * 笔记锚点：章节标识 + 章内偏移 + 原文片段。
 *
 * @param chapterId 章节标识；缺失则锚点不可用（invalid）
 * @param offset 章内偏移（字符序）；越界在解析时钳制
 * @param fragment 记录时留存的原文片段；用于与现文比对
 */
data class NoteAnchor(
    val chapterId: String?,
    val offset: Int,
    val fragment: String?,
)

/**
 * 锚点解析结果：片段与现文比对后的修正落点。
 *
 * @param chapterId 回传章节标识；invalid 时为 null
 * @param resolvedOffset 就近修正后的偏移；越界先钳到 [0, source.length]
 * @param resolvedFragment 修正后片段；stale 时按偏移就近重截
 * @param stale 留存片段在现文中找不到落点；已按偏移就近重截
 * @param clamped 原始偏移越界被钳制
 * @param invalid 章节标识缺失或现文为空，锚点不可用
 */
data class AnchorResolution(
    val chapterId: String?,
    val resolvedOffset: Int,
    val resolvedFragment: String,
    val stale: Boolean,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 锚点解析器：先按片段在现文中找落点，找不到再退回偏移就近重截。
 *
 * 为什么双轨：正文改版后片段比偏移稳定，但片段可能随改写整体失效；
 * 偏移是最后兜底，越界时先钳制再取邻近片段，保证锚点永远落在合法区间内。
 */
object Anchor {

    /** 就近重截片段的默认长度：与常规笔记摘录量级对齐，避免整段照搬。 */
    private const val FALLBACK_LEN = 12

    /**
     * 把留存锚点解析到现文上。
     *
     * @param anchor 留存锚点
     * @param source 改动后的现文
     */
    fun resolve(anchor: NoteAnchor, source: String): AnchorResolution {
        val chapter = anchor.chapterId?.trim().orEmpty()
        if (chapter.isEmpty() || source.isEmpty()) {
            return AnchorResolution(
                chapterId = null,
                resolvedOffset = 0,
                resolvedFragment = "",
                stale = false,
                clamped = false,
                invalid = true,
            )
        }

        val clampedOffset = when {
            anchor.offset < 0 -> 0
            anchor.offset > source.length -> source.length
            else -> anchor.offset
        }
        // clamped 只表示原始偏移越界被钳；片段命中后的落点平移另属重定位，不混计。
        val clamped = clampedOffset != anchor.offset

        val fragment = anchor.fragment?.trim().orEmpty()
        if (fragment.isEmpty()) {
            return AnchorResolution(
                chapterId = chapter,
                resolvedOffset = clampedOffset,
                resolvedFragment = sliceNear(source, clampedOffset),
                stale = true,
                clamped = clamped,
                invalid = false,
            )
        }

        val hits = findAll(source, fragment)
        if (hits.isEmpty()) {
            return AnchorResolution(
                chapterId = chapter,
                resolvedOffset = clampedOffset,
                resolvedFragment = sliceNear(source, clampedOffset),
                stale = true,
                clamped = clamped,
                invalid = false,
            )
        }

        // 多处命中取离原偏移最近的一处；并列取靠前落点，避免位置来回抖动。
        // 原偏移已越界被钳制时，落点以钳制端为准，不再回跳到片段命中位。
        val nearest = hits.minByOrNull { abs(it - anchor.offset) }!!
        val resolvedOffset = if (clamped) clampedOffset else nearest
        return AnchorResolution(
            chapterId = chapter,
            resolvedOffset = resolvedOffset,
            resolvedFragment = fragment,
            stale = false,
            clamped = clamped,
            invalid = false,
        )
    }

    /** 从钳制后的偏移起就近截取一段；偏移落在文末时回退到末尾残段。 */
    private fun sliceNear(source: String, offset: Int): String {
        val from = offset.coerceIn(0, source.length)
        val to = (from + FALLBACK_LEN).coerceAtMost(source.length)
        return source.substring(from, to)
    }

    /** 列出片段在现文中的全部落点；允许重叠命中，重复出现的片段都要列出供就近判断。 */
    private fun findAll(text: String, needle: String): List<Int> {
        val result = mutableListOf<Int>()
        var from = 0
        while (true) {
            val hit = text.indexOf(needle, from)
            if (hit < 0) break
            result.add(hit)
            from = hit + 1
        }
        return result
    }
}
