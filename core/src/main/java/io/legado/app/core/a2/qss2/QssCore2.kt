package io.legado.app.core.a2.qss2

/**
 * 引文与释义核心件：层级归属、书内引注〔〕抽取、多行续接、未闭合留痕。
 *
 * 口径：
 * 1. 「」为外层第 0 层，『』为内层第 1 层；栈深与开引号层级不符记 BAD_DEPTH，
 *    钳制到当前层入账，标 CLAMPED。
 * 2. 〔〕为书内引注，与引文栈独立，逐行配平；未配平记 UNBALANCED_NOTE。
 * 3. 开引号跨行未闭，内容随后续行续接拼回；闭引号落在另一行标 ASSUMED。
 * 4. 文末仍未闭合的引文记 UNCLOSED，标 INVALID，闭引号行号记为末行。
 *
 * 本件为纯内存扫描：无 IO、无线程、无可变全局；同一入参两次扫描逐字相同。
 */
object QssCore2 {

    /** 待闭合引文栈帧。 */
    private class Frame(
        val id: Int,
        val level: Int,
        val openLine: Int,
        val openChar: Char,
        val buffer: StringBuilder,
        val badDepth: Boolean,
    )

    /**
     * 扫描多行文本，产出引文 / 引注画像。
     * @param lines 原始行（1 基行号由下标 +1 推得）
     */
    fun scan(lines: List<String>): QssDoc2 {
        val quotes = mutableListOf<QuoteSpan2>()
        val notes = mutableListOf<NoteSpan2>()
        val issues = mutableListOf<QssIssue2>()

        if (lines.isEmpty()) {
            issues.add(QssIssue2(QssIssueKind2.EMPTY, -1, -1, "入参无任何行"))
            return QssDoc2(emptyList(), emptyList(), issues)
        }

        val stack = ArrayDeque<Frame>()
        var nextId = 1

        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1

            // 跨行续接：新一行开始时，给仍待闭合的引文补一个换行衔接符。
            if (stack.isNotEmpty()) {
                stack.forEach { it.buffer.append('\n') }
            }

            // 1. 书内引注〔〕独立抽取。
            extractNotes(line, lineNo, notes, issues)

            // 2. 引文栈逐字符走查。
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    QssRules2.isOpen(ch) -> {
                        val level = QssRules2.openLevel(ch)
                        val depth = stack.size
                        val badDepth = level != QssRules2.expectedLevel(depth)
                        if (badDepth) {
                            issues.add(
                                QssIssue2(
                                    QssIssueKind2.BAD_DEPTH, lineNo, i,
                                    "层级越界：栈深 $depth 处开 ${QssRules2.openName(ch)}（应属第 ${QssRules2.expectedLevel(depth)} 层）",
                                ),
                            )
                        }
                        stack.addLast(
                            Frame(
                                id = nextId++,
                                level = level,
                                openLine = lineNo,
                                openChar = ch,
                                buffer = StringBuilder(),
                                badDepth = badDepth,
                            ),
                        )
                    }
                    QssRules2.isClose(ch) -> {
                        if (stack.isEmpty()) {
                            issues.add(
                                QssIssue2(
                                    QssIssueKind2.ORPHAN_CLOSE, lineNo, i,
                                    "孤立闭引号：无配对开引号",
                                ),
                            )
                        } else {
                            val top = stack.removeLast()
                            val expectedClose = QssRules2.closeFor(top.openChar)
                            if (ch != expectedClose) {
                                issues.add(
                                    QssIssue2(
                                        QssIssueKind2.ORPHAN_CLOSE, lineNo, i,
                                        "闭引号错配：${QssRules2.openName(top.openChar)} 应配 $expectedClose，实为 $ch",
                                    ),
                                )
                                quotes.add(
                                    QuoteSpan2(
                                        id = top.id,
                                        level = top.level,
                                        text = top.buffer.toString().trim(),
                                        openLine = top.openLine,
                                        closeLine = lineNo,
                                        mark = QssMark2.INVALID,
                                        issue = issues.last(),
                                    ),
                                )
                            } else {
                                val mark = when {
                                    top.badDepth -> QssMark2.CLAMPED
                                    top.openLine != lineNo -> QssMark2.ASSUMED
                                    else -> QssMark2.PLAIN
                                }
                                quotes.add(
                                    QuoteSpan2(
                                        id = top.id,
                                        level = top.level,
                                        text = top.buffer.toString().trim(),
                                        openLine = top.openLine,
                                        closeLine = lineNo,
                                        mark = mark,
                                        issue = null,
                                    ),
                                )
                            }
                        }
                    }
                    else -> {
                        stack.lastOrNull()?.buffer?.append(ch)
                    }
                }
                i++
            }
        }

        // 文末未闭合：栈内帧全部留痕为 INVALID。
        while (stack.isNotEmpty()) {
            val top = stack.removeLast()
            val issue = QssIssue2(
                QssIssueKind2.UNCLOSED, top.openLine, -1,
                "文末未闭合：${QssRules2.openName(top.openChar)}",
            )
            issues.add(issue)
            quotes.add(
                QuoteSpan2(
                    id = top.id,
                    level = top.level,
                    text = top.buffer.toString().trim(),
                    openLine = top.openLine,
                    closeLine = lines.size,
                    mark = QssMark2.INVALID,
                    issue = issue,
                ),
            )
        }

        return QssDoc2(quotes, notes, issues)
    }

    /** 逐行抽取〔〕引注；配平入 notes，未配平入 issues。 */
    private fun extractNotes(
        line: String,
        lineNo: Int,
        notes: MutableList<NoteSpan2>,
        issues: MutableList<QssIssue2>,
    ) {
        var openAt = -1
        val buf = StringBuilder()

        line.forEachIndexed { i, ch ->
            when (ch) {
                QssRules2.NOTE_OPEN -> {
                    if (openAt >= 0) {
                        // 括号内又遇开括号：前一注文按未配平留痕。
                        issues.add(
                            QssIssue2(
                                QssIssueKind2.UNBALANCED_NOTE, lineNo, openAt,
                                "引注括号未配平：嵌套开括号",
                            ),
                        )
                        notes.add(
                            NoteSpan2(
                                text = buf.toString(), line = lineNo, at = openAt,
                                mark = QssMark2.INVALID,
                                issue = issues.last(),
                            ),
                        )
                    }
                    openAt = i
                    buf.clear()
                }
                QssRules2.NOTE_CLOSE -> {
                    if (openAt >= 0) {
                        notes.add(
                            NoteSpan2(
                                text = buf.toString(), line = lineNo, at = openAt,
                                mark = QssMark2.PLAIN, issue = null,
                            ),
                        )
                        openAt = -1
                        buf.clear()
                    } else {
                        issues.add(
                            QssIssue2(
                                QssIssueKind2.UNBALANCED_NOTE, lineNo, i,
                                "孤立引注闭括号：无配对〔",
                            ),
                        )
                    }
                }
                else -> {
                    if (openAt >= 0) buf.append(ch)
                }
            }
        }

        if (openAt >= 0) {
            issues.add(
                QssIssue2(
                    QssIssueKind2.UNBALANCED_NOTE, lineNo, openAt,
                    "引注括号未配平：文末缺 〕",
                ),
            )
            notes.add(
                NoteSpan2(
                    text = buf.toString(), line = lineNo, at = openAt,
                    mark = QssMark2.INVALID,
                    issue = issues.last(),
                ),
            )
        }
    }
}
