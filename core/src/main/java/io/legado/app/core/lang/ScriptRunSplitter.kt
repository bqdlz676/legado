package io.legado.app.core.lang

/**
 * 混排脚本切段纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale` 隐式解析，
 * 不读文件 / 网络 / 时钟 / 全局状态；同输入两次调用逐字段一致，结果按扫描序排列）。
 *
 * 〔本件定位〕给定一段混排文本，完成：空 / 超上限拒绝 → 按码点遍历（代理对不拆开）→ 逐码点
 * 归五类 → 相邻同脚本合并 → 输出覆盖全文、首尾衔接无缝的 run 表。只标注脚本归属与区间，
 * 不判语言、不判方向、不做断行 / 字距调整。
 *
 * 〔分类口径（Unicode 轻量判定，不加载 ICU / 平台 Bidi）〕汉字区间归 [ScriptRun.HAN]；
 * 拉丁字母区间归 [ScriptRun.LATIN]；十进制数字归 [ScriptRun.DIGIT]，与拉丁字母分属两类、
 * 相邻也不合并；标点类归 [ScriptRun.PUNCT]，单独成段；emoji、货币 / 数学等符号、标记、
 * 空白及其余码点归 [ScriptRun.OTHER]。区间取主用面，生僻补块留待 B 段按语料补。
 *
 * 〔与相邻件分工〕[LanguageFallbackResolver] 解析 BCP-47 标签并逐级父语言回退，回答
 * 「是哪种语言」；[TextDirectionResolver] 按强方向字符定段基线方向；本件回答「这段文本按
 * 脚本切成哪些连续段」。三者输入同为一段文本，结论互不替代：语言 / 方向需要脚本段信息时再调
 * 本件，本件不反查语言标签与方向。
 *
 * 〔规格锚点〕文本码点上限 [MAX_TEXT_CODEPOINTS] 在 `docs/落文-规格切片/`、`docs/落文-原文/`
 * 与 `docs/规格-功能与交互底层-统一.md` 中均无混排切段或字数上限条目命中（已实读 grep），
 * 属本件兜底口径：取 4000 个码点为单段逐码点扫描窗口，与同包 [TextDirectionResolver] 的
 * 段落扫描上限同量级，防畸形长文拖垮遍历；超长即显式拒绝、不截断当完整结果。阈值集中在本件
 * 常量表，别处不另造魔法数。
 */
object ScriptRunSplitter {

    /** 文本码点（Unicode code point）上限；超出显式拒绝，不截断、不继续扫描。 */
    const val MAX_TEXT_CODEPOINTS: Int = 4000

    /**
     * 切段主入口：纯函数，返回三态封闭结论。
     *
     * @param text 待切段原文；空串 / 超上限落 [ScriptRunState.Rejected]，不做清洗与裁剪。
     */
    fun split(text: String): ScriptRunState {
        val events = mutableListOf<ScriptRunEvent>()

        if (text.isEmpty()) {
            val detail = "文本为空串，无可切段内容"
            events.add(ScriptRunEvent.Rejected(ScriptRejectReason.EMPTY, detail))
            return ScriptRunState.Rejected(text, ScriptRejectReason.EMPTY, detail, events.toList())
        }

        val codePointCount = text.codePointCount(0, text.length)
        if (codePointCount > MAX_TEXT_CODEPOINTS) {
            val detail = "文本码点数 $codePointCount 超过上限 $MAX_TEXT_CODEPOINTS"
            events.add(ScriptRunEvent.Rejected(ScriptRejectReason.OVERLONG, detail))
            return ScriptRunState.Rejected(text, ScriptRejectReason.OVERLONG, detail, events.toList())
        }

        val runs = mutableListOf<ScriptRunSegment>()
        var index = 0
        var currentScript: ScriptRun? = null
        var currentStart = 0
        var currentCodePoints = 0

        while (index < text.length) {
            val code = text.codePointAt(index)
            val unitCount = Character.charCount(code)
            val script = classify(code)

            if (currentScript == null) {
                currentScript = script
                currentStart = index
                currentCodePoints = 1
            } else if (script == currentScript) {
                currentCodePoints += 1
            } else {
                runs.add(
                    ScriptRunSegment(
                        start = currentStart,
                        endExclusive = index,
                        script = currentScript,
                        codePointCount = currentCodePoints,
                    ),
                )
                currentScript = script
                currentStart = index
                currentCodePoints = 1
            }

            index += unitCount
        }

        if (currentScript != null) {
            runs.add(
                ScriptRunSegment(
                    start = currentStart,
                    endExclusive = index,
                    script = currentScript,
                    codePointCount = currentCodePoints,
                ),
            )
        }

        val invariantDetail = validateRuns(text, runs)
        if (invariantDetail != null) {
            events.add(ScriptRunEvent.Rejected(ScriptRejectReason.OUT_OF_RANGE, invariantDetail))
            return ScriptRunState.Rejected(
                text = text,
                reason = ScriptRejectReason.OUT_OF_RANGE,
                detail = invariantDetail,
                events = events.toList(),
            )
        }

        for (run in runs) {
            events.add(
                ScriptRunEvent.RunClosed(
                    script = run.script,
                    start = run.start,
                    endExclusive = run.endExclusive,
                    codePointCount = run.codePointCount,
                ),
            )
        }

        return if (runs.size == 1) {
            ScriptRunState.SingleScript(runs.first(), events.toList())
        } else {
            ScriptRunState.Split(
                runs = runs.toList(),
                runCount = runs.size,
                maxRunCodePoints = runs.maxOf { it.codePointCount },
                events = events.toList(),
            )
        }
    }

    /**
     * 不变量校验（内部口径，供同包单测直达）：run 表必须首段起点 0、末段终点等于文本全长、
     * 相邻段首尾衔接、每段下标落在 `[0, text.length]` 内。违例返回人话原因；全部满足返回 `null`。
     */
    internal fun validateRuns(text: String, runs: List<ScriptRunSegment>): String? {
        if (runs.isEmpty()) {
            return "run 列表为空，未覆盖文本"
        }
        var expectedStart = 0
        for (run in runs) {
            if (run.start < 0 || run.endExclusive > text.length || run.endExclusive <= run.start) {
                return "run 下标 [${run.start}, ${run.endExclusive}) 落在文本长度 ${text.length} 区间外"
            }
            if (run.start != expectedStart) {
                return "run [${run.start}, ${run.endExclusive}) 与上一段衔接断裂：期望起点 $expectedStart"
            }
            expectedStart = run.endExclusive
        }
        if (expectedStart != text.length) {
            return "run 末尾下标 $expectedStart 未覆盖文本全长 ${text.length}"
        }
        return null
    }

    /**
     * 单码点脚本归属（内部口径，对外只读分类依据）：先汉字、再拉丁、再数字、再标点，其余归其他。
     */
    internal fun classify(code: Int): ScriptRun = when {
        isHan(code) -> ScriptRun.HAN
        isLatin(code) -> ScriptRun.LATIN
        Character.getType(code) == Character.DECIMAL_DIGIT_NUMBER.toInt() -> ScriptRun.DIGIT
        isPunctuation(code) -> ScriptRun.PUNCT
        else -> ScriptRun.OTHER
    }

    /** 汉字块：CJK 统一表意文字、扩展 A、兼容表意文字（BMP 主用面）。 */
    private fun isHan(code: Int): Boolean = when {
        code in 0x3400..0x4DBF -> true   // CJK Unified Ideographs Extension A
        code in 0x4E00..0x9FFF -> true   // CJK Unified Ideographs
        code in 0xF900..0xFAFF -> true   // CJK Compatibility Ideographs
        else -> false
    }

    /** 拉丁块：基本拉丁、Latin-1 补充、拉丁扩展 A / B。 */
    private fun isLatin(code: Int): Boolean = when {
        code in 0x0041..0x005A -> true   // Latin 大写
        code in 0x0061..0x007A -> true   // Latin 小写
        code in 0x00C0..0x00D6 -> true    // Latin-1 补充
        code in 0x00D8..0x00F6 -> true
        code in 0x00F8..0x00FF -> true
        code in 0x0100..0x017F -> true   // Latin Extended-A
        code in 0x0180..0x024F -> true   // Latin Extended-B
        else -> false
    }

    /** 标点类：连接 / 破折 / 开闭 / 首尾引号 / 其他标点；符号类（货币、数学、emoji 等）不在此列。 */
    private fun isPunctuation(code: Int): Boolean = when (Character.getType(code)) {
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
        Character.FINAL_QUOTE_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt() -> true
        else -> false
    }
}
