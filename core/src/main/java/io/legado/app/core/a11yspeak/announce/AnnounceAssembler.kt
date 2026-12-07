package io.legado.app.core.a11yspeak.announce

/**
 * 朗读文案拼装纯计算内核：片段归一化 → 数字转写 → 标点口头化 → 带前缀成文。
 *
 * 为什么是纯对象：不读时钟、不接 TTS、不引平台 API；同一份输入两次调用成文逐字一致。
 * 本件只做文案层组装，焦点顺序与详略档位分别由 focusorder / verbosity 两包负责，互不引用。
 */
object AnnounceAssembler {

    /** 全空原因：所有片段均为空白，上层须先回传页面内容。 */
    const val REASON_EMPTY: String = "片段全空，无可朗读文案"

    /** 上限非法原因：字数上限 ≤ 0 不猜默认值，避免静默放宽截断口径。 */
    const val REASON_LIMIT_INVALID: String = "字数上限非法：须大于 0"

    /** 段位间气口：片段成文之间的停顿占位，TTS 层见到即顿一下。 */
    private const val SECTION_GAP: String = " "

    /** 转写后片段（不可变）：前缀标签与成文分开留存，供标签断言回查。 */
    data class AnnounceFragment(
        val role: SpeakRole,
        val label: String,
        val spokenText: String,
    )

    /** 拼装封闭结果：就绪 / 空输入两态互斥，禁 `null`。 */
    sealed class AnnounceResult {

        /** 就绪：成文片段清单 + 合成文本 + 截断标记 + 留痕。 */
        data class Ready(
            val fragments: List<AnnounceFragment>,
            val assembledText: String,
            val truncated: Boolean,
            val trace: AnnounceTrace,
        ) : AnnounceResult()

        /** 空输入：无可拼装文本或上限非法。 */
        data class EmptyInput(val reason: String) : AnnounceResult()
    }

    /**
     * 拼装入口。
     *
     * 规则：空白片段跳过不留空段；连续 ASCII 数字串先按数量读法转写，超长串（>9 位，
     * 防 Long 溢出）退逐位读法；转写后再过标点口头化；非正文角色挂前缀标签。
     *
     * @param fragments 待朗读片段序列。
     * @param nowMs 拼装时刻（毫秒，入参化，禁读系统钟）。
     * @param maxChars 合成文本字数上限；≤ 0 返回 [AnnounceResult.EmptyInput]。
     */
    fun assemble(
        fragments: List<SpeakFragment>,
        nowMs: Long,
        maxChars: Int = Int.MAX_VALUE,
    ): AnnounceResult {
        // 上限先闸：非法上限不放宽，与既有拼装口径保持一致。
        if (maxChars <= 0) {
            return AnnounceResult.EmptyInput(reason = REASON_LIMIT_INVALID)
        }

        // 缺项跳过：空白片段进 skipped 留痕，不进保留表。
        val retained = mutableListOf<SpeakFragment>()
        val skipped = mutableListOf<SpeakRole>()
        fragments.forEach { fragment ->
            if (fragment.rawText.isBlank()) skipped += fragment.role else retained += fragment
        }
        if (retained.isEmpty()) {
            return AnnounceResult.EmptyInput(reason = REASON_EMPTY)
        }

        var digitsRead = 0
        var marksVerbalized = 0
        val out = retained.map { fragment ->
            val converted = convertDigitRuns(fragment.rawText.trim())
            digitsRead += converted.runs
            val verbalized = PunctuationVerbalizer.verbalize(converted.text)
            marksVerbalized += verbalized.markCount
            AnnounceFragment(
                role = fragment.role,
                label = prefixFor(fragment.role),
                spokenText = verbalized.oralText,
            )
        }

        var assembled = out.joinToString(SECTION_GAP) { it.spokenText }
        var truncated = false
        // 最终兜底：合成文本超上限则硬截尾段并挂省略号，标识有内容被舍弃。
        if (assembled.length > maxChars) {
            assembled = assembled.take(maxChars).trimEnd() + "…"
            truncated = true
        }

        val trace = AnnounceTrace(
            skippedRoles = skipped,
            digitsRead = digitsRead,
            marksVerbalized = marksVerbalized,
            nowMs = nowMs,
            reason = if (truncated) "超长按字数上限截断" else "成文就绪",
        )
        return AnnounceResult.Ready(fragments = out, assembledText = assembled, truncated = truncated, trace = trace)
    }

    /** 角色前缀标签：正文不挂标签，其余角色先报身份再报内容。 */
    private fun prefixFor(role: SpeakRole): String = when (role) {
        SpeakRole.TITLE -> "标题："
        SpeakRole.BODY -> ""
        SpeakRole.QUOTE -> "引用："
        SpeakRole.NOTE -> "夹批："
        SpeakRole.PAGE -> "页码："
    }

    /** 数字串转写中间结果：成文 + 命中串数（一处连续数字计一处）。 */
    private data class Converted(val text: String, val runs: Int)

    /**
     * 扫描转写：连续 ASCII 数字归为一串；≤9 位走数量读法，更长的编号 / 年份走逐位读法，
     * 规避 `toLong()` 溢出；非数字字符原样落串。
     */
    private fun convertDigitRuns(text: String): Converted {
        val sb = StringBuilder(text.length)
        var runs = 0
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch in '0'..'9') {
                var j = i
                while (j < text.length && text[j] in '0'..'9') j += 1
                val run = text.substring(i, j)
                sb.append(
                    if (run.length <= 9) {
                        DigitReader.readCount(run.toLong())
                    } else {
                        // 超长串不做数量进位理解，逐位念出，保证不溢出、不猜读法。
                        DigitReader.readDigits(run).spoken
                    },
                )
                runs += 1
                i = j
            } else {
                sb.append(ch)
                i += 1
            }
        }
        return Converted(text = sb.toString(), runs = runs)
    }
}
