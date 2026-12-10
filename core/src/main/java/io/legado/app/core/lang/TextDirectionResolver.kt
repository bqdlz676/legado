package io.legado.app.core.lang

/**
 * 段落文本方向裁决纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale`
 * 隐式解析，不读文件 / 网络 / 时钟 / 全局状态；同输入两次调用逐字段一致）。
 *
 * 〔本件定位〕给定一段正文与可选的上一段有效方向，完成：空 / 空白 / 超长拒绝 →
 * 扫描首个强方向字符 → 定段方向，或整段全中性时继承上文（无上一段落缺省 LTR）。
 * 只出方向、依据字符位置与 sealed 结论；不做换行重排、不查字体链、不解析语言标签。
 *
 * 〔强方向字符口径（Unicode 轻量判定，不加载 ICU / 平台 Bidi）〕希伯来字母与阿拉伯字母
 * 区间判 RTL；拉丁字母与中日韩文字（汉字、假名、谚文音节）区间判 LTR；数字、标点、空白、
 * 符号、标记及其余码元一律中性，不改变方向。段方向以段首（扫描序第一个）强字符为准，
 * 段内后嵌入的异向文字不翻转段方向。
 *
 * 〔继承口径〕全中性段取 [previous] 有效方向；`previous` 为 `null` 或 NEUTRAL 时落
 * [FALLBACK_DIRECTION]（LTR），并标 `inherited = false`。被拒绝的段落不建立方向，
 * 不消费上文：后续中性段继续沿用更早一段的有效方向。
 *
 * 〔与相邻件分工〕[LanguageFallbackResolver] 解析 BCP-47 语言标签并逐级父语言回退，
 * 回答「是哪种语言」；本件回答「这段基线朝哪个方向排」，二者不等价：语言回退命中的标签
 * 仍需经本件按脚本区间落方向。[ScriptVariantMapper] 的 `Direction` 是简繁转换方向，
 * 与本件书写方向无关。
 *
 * 〔规格锚点〕段长上限 [MAX_PARAGRAPH_LENGTH] 在 `docs/落文-规格切片/` 与
 * `docs/规格-功能与交互底层-统一.md` 中未单列条目（已实读 grep 无命中），属本件兜底口径：
 * 取 4000 个 UTF-16 码元，与阅读段常见扫描窗口同量级，超长即显式拒绝、不截断继续判定，
 * 避免单段畸形长文拖垮逐字符扫描；强字符区间按 Unicode 官方块名取轻量子集，覆盖希伯来 /
 * 阿拉伯 / 拉丁 / 中日韩主用面，生僻补块留待 B 段按语料补。阈值集中在本件常量表，别处不另造魔法数。
 */
object TextDirectionResolver {

    /** 段落码元（UTF-16 `length`）上限；超出显式拒绝，不截断、不继续扫描。 */
    const val MAX_PARAGRAPH_LENGTH: Int = 4000

    /** 缺省兜底方向：全中性段且无上一段有效方向时落到此值。 */
    private val FALLBACK_DIRECTION: TextDirection = TextDirection.LTR

    /**
     * 单段裁决入口：纯函数，返回三态封闭结论。
     *
     * @param paragraph 待判定段落原文；空串 / 纯空白 / 超长落 [TextDirectionState.Rejected]。
     * @param previous 上一段有效方向（LTR / RTL）；传 `null` 或 NEUTRAL 视为无上一段。
     */
    fun resolve(
        paragraph: String,
        previous: TextDirection? = null,
    ): TextDirectionState {
        val events = mutableListOf<DirectionEvent>()

        if (paragraph.isEmpty()) {
            val detail = "段落为空串"
            events.add(DirectionEvent.Rejected(RejectReason.EMPTY, detail))
            return TextDirectionState.Rejected(paragraph, RejectReason.EMPTY, detail, events.toList())
        }
        if (paragraph.length > MAX_PARAGRAPH_LENGTH) {
            val detail = "段落码元数 ${paragraph.length} 超过上限 $MAX_PARAGRAPH_LENGTH"
            events.add(DirectionEvent.Rejected(RejectReason.OVERLONG, detail))
            return TextDirectionState.Rejected(paragraph, RejectReason.OVERLONG, detail, events.toList())
        }
        if (paragraph.isBlank()) {
            val detail = "段落为纯空白（空格 / 制表符 / 换行）"
            events.add(DirectionEvent.Rejected(RejectReason.BLANK, detail))
            return TextDirectionState.Rejected(paragraph, RejectReason.BLANK, detail, events.toList())
        }

        var firstStrongIndex: Int? = null
        var strongCount = 0
        var strongDirection: TextDirection = TextDirection.NEUTRAL
        for (index in paragraph.indices) {
            val charDirection = classifyStrong(paragraph[index])
            if (charDirection != TextDirection.NEUTRAL) {
                strongCount++
                if (firstStrongIndex == null) {
                    firstStrongIndex = index
                    strongDirection = charDirection
                }
            }
        }

        val model = ParagraphModel(
            text = paragraph,
            firstStrongIndex = firstStrongIndex,
            strongCount = strongCount,
        )

        if (firstStrongIndex == null) {
            val context = previous?.takeIf { it != TextDirection.NEUTRAL }
            val effective = context ?: FALLBACK_DIRECTION
            val inherited = context != null
            events.add(DirectionEvent.Inherited(context, effective, inherited))
            return TextDirectionState.NeutralUndetermined(
                model = model,
                effectiveDirection = effective,
                previousDirection = context,
                inherited = inherited,
                events = events.toList(),
            )
        }

        events.add(DirectionEvent.StrongBasis(strongDirection, firstStrongIndex))
        return TextDirectionState.Determined(
            model = model,
            direction = strongDirection,
            basisIndex = firstStrongIndex,
            inherited = false,
            events = events.toList(),
        )
    }

    /**
     * 批量裁决入口：按输入序逐段判定并串联上文方向，结果与输入一一对应、同序返回；
     * 遍历使用下标顺序，不依赖任何哈希序。被拒绝段不建立方向，上文沿更早一段保留。
     *
     * @param paragraphs 待判定段落表；空表返回空表。
     */
    fun resolveAll(paragraphs: List<String>): List<TextDirectionState> {
        val results = mutableListOf<TextDirectionState>()
        var previous: TextDirection? = null
        for (paragraph in paragraphs) {
            val result = resolve(paragraph, previous)
            results.add(result)
            previous = when (result) {
                is TextDirectionState.Determined -> result.direction
                is TextDirectionState.NeutralUndetermined -> result.effectiveDirection
                is TextDirectionState.Rejected -> previous
            }
        }
        return results
    }

    /**
     * 单字符强方向判定（内部口径，对外只读分类依据）：希伯来 / 阿拉伯字母判 RTL，
     * 拉丁 / 中日韩文字判 LTR，其余码元（数字、标点、空白、符号、标记）判 NEUTRAL。
     */
    internal fun classifyStrong(ch: Char): TextDirection {
        val code = ch.code
        return when {
            isRtlCode(code) -> TextDirection.RTL
            isLtrCode(code) -> TextDirection.LTR
            else -> TextDirection.NEUTRAL
        }
    }

    /** RTL 块：希伯来字母、阿拉伯字母及补充、阿拉伯展示字形 A / B。 */
    private fun isRtlCode(code: Int): Boolean = when {
        code in 0x0590..0x05FF -> true   // Hebrew
        code in 0x0600..0x06FF -> code !in NEUTRAL_ARABIC_CHARS   // Arabic（标点 / 数字 / 元音标记中性）
        code in 0x0750..0x077F -> true   // Arabic Supplement
        code in 0xFB50..0xFDFF -> true   // Arabic Presentation Forms-A
        code in 0xFE70..0xFEFF -> true   // Arabic Presentation Forms-B
        else -> false
    }

    /** 阿拉伯块内的中性码元：标点、数字、元音标记 / 叠音符，不参与强方向判定。 */
    private val NEUTRAL_ARABIC_CHARS: Set<Int> = buildSet {
        add(0x060C) // ، 阿拉伯逗号
        add(0x061B) // ؛ 阿拉伯分号
        add(0x061F) // ؟ 阿拉伯问号
        add(0x0640) // ـ 伸缩符
        addAll(0x064B..0x065F) // 阿拉伯元音标记 / 静音符
        addAll(0x0660..0x0669) // 阿拉伯-印度数字
        add(0x066A) // ٪ 百分号
        add(0x066B) // ٫ 小数分隔符
        add(0x066C) // ٬ 千分分隔符
        add(0x066D) // ٭ 星号
    }

    /** LTR 块：拉丁（基本 / 拉丁-1 补充 / 扩展 A / 扩展 B）与中日韩（汉字 / 假名 / 谚文音节）。 */
    private fun isLtrCode(code: Int): Boolean = when {
        code in 0x0041..0x005A -> true   // Latin basic 大写
        code in 0x0061..0x007A -> true   // Latin basic 小写
        code in 0x00C0..0x00D6 -> true   // Latin-1 补充
        code in 0x00D8..0x00F6 -> true
        code in 0x00F8..0x00FF -> true
        code in 0x0100..0x017F -> true   // Latin Extended-A
        code in 0x0180..0x024F -> true   // Latin Extended-B
        code in 0x3040..0x309F -> true   // Hiragana
        code in 0x30A0..0x30FF -> true   // Katakana
        code in 0x3400..0x4DBF -> true   // CJK Unified Ideographs Extension A
        code in 0x4E00..0x9FFF -> true   // CJK Unified Ideographs
        code in 0xAC00..0xD7AF -> true   // Hangul Syllables
        else -> false
    }
}
