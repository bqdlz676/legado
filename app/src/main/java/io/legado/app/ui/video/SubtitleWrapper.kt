package io.legado.app.ui.video

/**
 * 字幕折行纯函数裁决器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「正文 × 行宽 → 折行状态」的裁决收口在 [wrap] / [reduce]：行宽优先填满
 * 首行，切点优先取空格词界，其次中文逐字 / 西文无空格强制切；行首避头标点并回上行；超过两行产品
 * 约束时余下并入次行并显式计数溢出，不静默丢字；空文本、行宽非正、不可拆单元超宽一律拒绝。
 * 同一输入多次裁决必得同一结果（幂等、确定序），结果只依赖原文顺序，不依赖 hash 序。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、无平台依赖；非法输入不抛异常，返回
 * [SubtitleWrapState.Rejected]。度量口径为 UTF-16 代码单元数，不读实测字形宽度。
 */
object SubtitleWrapper {

    /**
     * 纯函数归并：当前态 + 事件 → 下一态。
     *
     * 事件分发到 [wrap]；本函数不抛任何异常。
     */
    fun reduce(state: SubtitleWrapState, event: SubtitleWrapEvent): SubtitleWrapState =
        when (event) {
            is SubtitleWrapEvent.WrapRequest -> wrap(event.text, event.maxLineWidth)
        }

    /**
     * 按最大行宽折一条字幕正文。
     *
     * @param text 字幕正文；空串 / 纯空白返回 [SubtitleWrapRejectReason.EmptyText]
     * @param maxLineWidth 单行最大代码单元数；0 或负值返回 [SubtitleWrapRejectReason.IllegalLineWidth]
     * @return sealed 四态：[SubtitleWrapState.NoWrapNeeded] / [SubtitleWrapState.WrappedTwoLines] /
     *   [SubtitleWrapState.WrappedMultiLines] / [SubtitleWrapState.Rejected]
     */
    fun wrap(
        text: CharSequence,
        maxLineWidth: Int = SubtitleWrapPolicy.DEFAULT_MAX_LINE_WIDTH,
    ): SubtitleWrapState {
        // 非法行宽边界：行宽 ≤ 0 时任何字符都无法落格，显式分支，不静默兜底。
        if (maxLineWidth <= 0) {
            val detail = if (maxLineWidth < 0) {
                "负行宽：$maxLineWidth（< 0），行宽字段非法，须上层回传有效行宽"
            } else {
                "行宽为 0：单行容量 0 代码单元，字符无法落格，须上层回传有效行宽"
            }
            return SubtitleWrapState.Rejected(
                SubtitleWrapRejectReason.IllegalLineWidth(maxLineWidth, detail),
            )
        }

        val physical = normalize(text).split('\n').filterNot { it.isEmpty() }

        // 空文本边界：折叠后无有效字符，不产出空行。
        if (physical.isEmpty()) {
            return SubtitleWrapState.Rejected(
                SubtitleWrapRejectReason.EmptyText(
                    "空文本或纯空白：裁掉边缘与连续空白后无有效字符，须上层回传正文",
                ),
            )
        }

        // 不可拆单元超宽边界：代理对占 2 个代码单元，行宽 1 时无法安放；逐字扫描显式拒绝。
        val tooWide = overWideAtom(physical.joinToString(""), maxLineWidth)
        if (tooWide != null) {
            return SubtitleWrapState.Rejected(
                SubtitleWrapRejectReason.SingleCharTooWide(
                    tooWide.desc,
                    maxLineWidth,
                    tooWide.detail,
                ),
            )
        }

        // 源文本自带换行且超过产品行数约束：保留前 MAX_LINES 行，余下字符显式计数，不静默丢字。
        if (physical.size > SubtitleWrapPolicy.MAX_LINES) {
            val retained = physical.take(SubtitleWrapPolicy.MAX_LINES)
            val droppedChars = physical.drop(SubtitleWrapPolicy.MAX_LINES).sumOf { it.length }
            return SubtitleWrapState.WrappedMultiLines(
                lines = retained.map { SubtitleWrapLine(it) },
                lineCount = physical.size,
                truncatedChars = droppedChars,
            )
        }

        // 单物理行：行宽内容纳则不折；否则按两行折，次行溢出显式计数。
        if (physical.size == 1) {
            val line = physical[0]
            if (line.length <= maxLineWidth) {
                return SubtitleWrapState.NoWrapNeeded(SubtitleWrapLine(line))
            }
            return breakTwoLines(line, maxLineWidth)
        }

        // 自带两行：按两行结果登记；只对次行溢出计数，首行不二次折行（简版口径，B 段可复核）。
        val first = physical[0]
        val second = physical[1]
        val overflow = second.length > maxLineWidth
        val truncated = if (overflow) second.length - maxLineWidth else 0
        return SubtitleWrapState.WrappedTwoLines(
            first = SubtitleWrapLine(first),
            second = SubtitleWrapLine(second),
            truncatedChars = truncated,
            overflow = overflow,
        )
    }

    // ---- 内部实现 ----

    /** 两行折行：选切点 → 避头标点拉回上行 → 次行溢出计数；字符全部保留，不静默丢弃。 */
    private fun breakTwoLines(line: String, width: Int): SubtitleWrapState {
        val cut = chooseCut(line, width)
        var first = line.substring(0, cut)
        var second = line.substring(cut).trimStart()

        // 简版避头禁则：次行首字符属避头集时并回上行，直到次行首字符合法或次行为空。
        while (second.isNotEmpty() && second[0] in SubtitleWrapPolicy.HEAD_FORBIDDEN) {
            first = first + second[0]
            second = second.substring(1)
        }
        // 切点落在空格后时，首行末尾不拖空格；次行开头空白已在切点处裁掉。
        first = first.trimEnd()

        val overflow = second.length > width
        val truncated = if (overflow) second.length - width else 0
        return SubtitleWrapState.WrappedTwoLines(
            first = SubtitleWrapLine(first),
            second = SubtitleWrapLine(second),
            truncatedChars = truncated,
            overflow = overflow,
        )
    }

    /**
     * 选切点：在 [中点, 行宽] 区间内优先取最后一个空格词界；区间内无空格则按字符边界在
     * 行宽处强制切（中文逐字、西文无空格逐字）。切点确定，不依赖遍历以外的序。
     */
    private fun chooseCut(text: String, width: Int): Int {
        val upper = minOf(width, text.length - 1)
        val mid = width / 2
        var spaceCut = -1
        var i = mid
        while (i <= upper) {
            if (text[i] == ' ') spaceCut = i + 1
            i += 1
        }
        if (spaceCut in 1..text.length) return spaceCut
        return minOf(width, text.length)
    }

    /** 超宽不可拆单元扫描结果；[desc] 为单元描述，[detail] 为可读原因。 */
    private data class AtomTooWide(val desc: String, val detail: String)

    /**
     * 逐单元扫描不可拆单元：代理对（高代理 + 低代理）占 2 个代码单元；行宽不足 2 时判超宽。
     * 普通 Char 占 1 单元，行宽 ≥1 恒可安放，不走本拒绝分支。
     */
    private fun overWideAtom(text: String, width: Int): AtomTooWide? {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch.isHighSurrogate() &&
                i + 1 < text.length &&
                text[i + 1].isLowSurrogate()
            ) {
                if (2 > width) {
                    val grapheme = text.substring(i, i + 2)
                    return AtomTooWide(
                        desc = "代理对字符 $grapheme",
                        detail = "代理对占 2 个代码单元，行宽 $width 容不下该不可拆单元",
                    )
                }
                i += 2
            } else {
                i += 1
            }
        }
        return null
    }

    /**
     * 文本归一：裁边缘空白；行内连续空白（空格 / 制表符）折叠为单空格；换行符保留作物理行分隔。
     * 不删字符：空白折叠前后非空白字符一一对应。
     */
    private fun normalize(text: CharSequence): String {
        val sb = StringBuilder()
        var prevSpace = false
        for (ch in text) {
            when {
                ch == '\n' -> {
                    sb.append('\n')
                    prevSpace = false
                }
                ch.isWhitespace() -> {
                    if (!prevSpace) {
                        sb.append(' ')
                        prevSpace = true
                    }
                }
                else -> {
                    sb.append(ch)
                    prevSpace = false
                }
            }
        }
        return sb.toString().trim()
    }
}
