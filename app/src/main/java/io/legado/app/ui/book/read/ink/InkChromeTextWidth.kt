package io.legado.app.ui.book.read.ink

/**
 * 槽文本宽度估算 + 安全截断（patch252-w34，纯 JVM 纯函数，不触 Compose / Android / 配置 / FontMetrics）。
 *
 * ## 宽度口径（em 单位；1em = 一个半角字符宽，全角 = 2em）
 *  - 半角 ASCII / 拉丁字母 / 普通符号：1f；
 *  - 全角：CJK 表意 / 日文假名 / 韩文谚文 / 全角标点 / 全角空格 → 2f；
 *  - emoji / 象形符号（表驱动区段）：2f；国旗 = 一对地区指示符，整条旗按 1 个 emoji 计 2f；
 *  - 控制字符、组合附加符号、ZWJ、变体选择符、emoji 肤色修饰符、tag 序列字符 → 0f；
 *  - ZWJ 串联链（如家庭 emoji 👨‍👩‍👧）：ZWJ 之后接续的象形字不再重复计宽，整条链按 1 个
 *    emoji 计 2f，不按链内人头放大。
 *
 * ## 变体选择符口径
 *  - FE0F（VS16）：请求 emoji 呈现，自身 0f；前一个基字若为半角文本宽，升为 emoji 宽 2f；
 *  - FE0E（VS14）：请求文本呈现，自身 0f；前一个基字若为象形 emoji（非全角 CJK），降为文本宽 1f；
 *  - FE00–FE0D 及其补充组 E0100–E01EF：CJK 字形变体选择符，自身 0f，不改动前字宽度。
 *
 * ## 序列覆盖（表驱动，区间比较，无正则）
 *  - 地区指示符 1F1E6–1F1FF：成对组成国旗，首指示符 2f、配对指示符 0f；
 *  - keycap 序列 `[0-9#*] FE0F? 20E3`：整条按键帽 emoji 计 2f，20E3 与可选 FE0F 0f；
 *  - tag 序列 `1F3F4 (E0061–E007A)+ E007F`：旗基 1F3F4 计 2f，tag 字母与 Cancel Tag 0f。
 *
 * ## 边界约束
 *  - 全程按 code point 步进，代理对（surrogate pair）绝不劈开；
 *  - 截断只在 code point 边界落刀；末尾留下 ZWJ / 变体选择符 / 组合附加符号 / 配对指示符 /
 *    按键帽后缀时，连同所属基字一起回退，不产生孤立修饰符；
 *  - 宽度判定全部用区间 / 查表比较，不用正则（无回溯风险、无正则分配）。
 *
 * ## 已知偏差
 * 本件不读 FontMetrics：真机字形宽受字体 / 连字 / 合成字形影响，与离线估算存在偏差，需真机实测
 * 登记，见桶内 `未闭合.md`。
 */
internal object InkChromeTextWidth {

    /** 单字符省略号（与 Compose `TextOverflow.Ellipsis` 同形：U+2026）。 */
    const val ELLIPSIS: String = "…"

    // ---- 区段常量表（表驱动，闭区间表）----

    /** ZWJ（零宽连接符）：emoji 链拼接符，自身零宽。 */
    private const val ZWJ: Int = 0x200D

    /** 零宽空格 / 零宽非连接符。 */
    private const val ZWSP: Int = 0x200B
    private const val ZWNJ: Int = 0x200C

    /** 按键帽后缀 Combining Enclosing Keycap。 */
    private const val KEYCAP_SUFFIX: Int = 0x20E3

    /** Cancel Tag（tag 序列收尾）。 */
    private const val TAG_CANCEL: Int = 0xE007F

    /** 变体选择符：FE0E 文本呈现 / FE0F emoji 呈现。 */
    private const val FE0E: Int = 0xFE0E
    private const val FE0F: Int = 0xFE0F

    /** tag 序列旗基（黑旗）。 */
    private const val WAVING_FLAG_BASE: Int = 0x1F3F4

    /** 零宽组合 / 修饰区段闭区间表。 */
    private val ZERO_WIDTH_BLOCKS: List<IntRange> = listOf(
        0x0300..0x036F,   // Combining Diacritical Marks
        0x1AB0..0x1AFF,   // Combining Diacritical Marks Supplement
        0x20D0..0x20FF,   // Combining Half Marks
        0xFE00..0xFE0F,   // Variation Selectors（含 FE0E / FE0F）
        0xE0100..0xE01EF, // Variation Selectors Supplement
        0x1F3FB..0x1F3FF, // Emoji Modifiers（肤色 / 发型）
        0xE0061..0xE007A, // Tags：a–z tag 字母
    )

    /** 全角 / 表意区段闭区间表。 */
    private val FULL_WIDTH_BLOCKS: List<IntRange> = listOf(
        0x3000..0x303F, // CJK Symbols and Punctuation
        0x3040..0x309F, // Hiragana
        0x30A0..0x30FF, // Katakana
        0x3100..0x312F, // Bopomofo
        0x3130..0x318F, // Hangul Compatibility Jamo
        0x31C0..0x31EF, // CJK Strokes
        0x3200..0x32FF, // Enclosed CJK Letters and Months
        0x3400..0x4DBF, // CJK Unified Ideographs Extension A
        0x4E00..0x9FFF, // CJK Unified Ideographs
        0xA000..0xA4CF, // Yi Syllables
        0x1100..0x11FF, // Hangul Jamo
        0xAC00..0xD7AF, // Hangul Syllables
        0xF900..0xFAFF, // CJK Compatibility Ideographs
        0xFE30..0xFE4F, // CJK Compatibility Forms
        0xFF00..0xFF60, // Halfwidth and Fullwidth Forms（全角 ASCII / 标点）
        0xFFE0..0xFFE6, // 全角字母数字
    )

    /** emoji / 象形区段闭区间表。 */
    private val EMOJI_BLOCKS: List<IntRange> = listOf(
        0x1F300..0x1FAFF, // Misc Symbols and Pictographs … Symbols Extended-A
        0x2600..0x26FF,   // Miscellaneous Symbols
        0x2700..0x27BF,   // Dingbats
        0x1F1E6..0x1F1FF, // Regional Indicator Symbols（国旗）
    )

    /**
     * 全角 CJK 标点显式校正表（与区间表互为兜底；区间漏网的标点按此判 2f）。
     * 半宽一侧：空格、数字、拉丁字母及半角符号落入默认 1f 分支，不在此表内。
     */
    private val FULL_WIDTH_PUNCTUATION: Set<Int> = setOf(
        '，'.code, '。'.code, '、'.code, '；'.code, '：'.code, '？'.code, '！'.code,
        '「'.code, '」'.code, '『'.code, '』'.code, '（'.code, '）'.code,
        '《'.code, '》'.code, '〈'.code, '〉'.code, '【'.code, '】'.code,
        '〔'.code, '〕'.code, '〘'.code, '〙'.code, '〚'.code, '〛'.code,
        '〝'.code, '〞'.code, '〟'.code, '・'.code, '〜'.code, '～'.code, '　'.code,
    )

    /** keycap 基字：数字 0–9、#、*。 */
    private val KEYCAP_BASES: Set<Int> = setOf(
        '0'.code, '1'.code, '2'.code, '3'.code, '4'.code,
        '5'.code, '6'.code, '7'.code, '8'.code, '9'.code,
        '#'.code, '*'.code,
    )

    /**
     * 单 code point 估算宽度（em）。
     *
     * 口径：控制字符 0f；零宽修饰符 0f；全角 / 中日韩 / 假名 / 谚文 2f；emoji 象形 2f；
     * 其余半角 1f。注意：ZWJ 链、国旗配对、keycap / tag 序列、FE0F / FE0E 的上下文升降宽
     * 是上下文规则，由 [textWidthEm] / [truncateToWidth] 在步进时判定；本函数只给孤立
     * code point 的静态宽度。
     *
     * @param cp Unicode code point（非 UTF-16 code unit）。
     * @return 估算宽度 em，非负。
     */
    fun charWidthEm(cp: Int): Float = staticWidth(cp)

    /**
     * 整串宽度估算（em），按 code point 累加；代理对算 1 个字符。
     *
     * 上下文规则：ZWJ 链续件 0f；国旗配对指示符 0f；keycap / tag 序列后缀 0f；
     * FE0F 升前字、FE0E 降前字。
     */
    fun textWidthEm(text: String): Float {
        val widths = resolveWidths(text).second
        var total = 0f
        for (w in widths) total += w
        return total
    }

    /**
     * 按 em 槽宽安全截断：超宽时在 code point 边界落刀并拼省略号。
     *
     * 规则：
     *  - [maxEm] ≤ 0：返回空串；
     *  - 省略号自身宽度超过 [maxEm]：极窄槽，连省略号都放不下，返回空串（不产出半个省略号）；
     *  - 原文放得下：原样返回，不加省略号；
     *  - 放不下：从头保留可容纳的 code point 前缀（预留省略号宽度），再拼 [ellipsis]；
     *  - 末尾若留下 ZWJ / 变体选择符 / 组合附加符号 / 配对指示符 / 按键帽后缀，连同前一个基字
     *    一起回退，不产生孤立修饰符；
     *  - 一个基字都放不下时：省略号单独成串（前提是省略号宽度 ≤ [maxEm]）。
     *
     * RTL 方向（[isRtl] = true）：按镜像方向截断——从逻辑尾端向前容纳可容纳的 code point
     * 后缀，省略号前置到逻辑起点；簇后缀连带回退规则在反转序列上对称复用。[isRtl] 默认
     * `false`，既有 LTR 调用路径的输出逐字节不变。混排 bidi 段（阿拉伯文内嵌拉丁 / 数字）
     * 的精确簇裁切未建模，偏差登记在 W34 未闭合台账。
     *
     * @param text 原槽文本。
     * @param maxEm 槽宽上限（em）；≤0 视为非法槽。
     * @param ellipsis 收尾省略号串，默认 [ELLIPSIS]。
     * @param isRtl 槽段落是否 RTL 方向；默认 `false`（LTR 前缀保留 + 尾端省略号）。
     * @return 截断后的串；宽度不超过 [maxEm]（省略号自身宽度计入）。
     */
    fun truncateToWidth(
        text: String,
        maxEm: Float,
        ellipsis: String = ELLIPSIS,
        isRtl: Boolean = false,
    ): String {
        if (maxEm <= 0f) return ""
        val ellipsisWidth = textWidthEm(ellipsis)
        if (ellipsisWidth > maxEm) return ""
        if (textWidthEm(text) <= maxEm) return text

        val cps = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            cps.add(cp)
            i += Character.charCount(cp)
        }
        val widths = resolveWidths(cps).second

        if (!isRtl) {
            var kept = 0
            var width = 0f
            while (kept < cps.size) {
                val w = widths[kept]
                if (width + w + ellipsisWidth > maxEm) break
                width += w
                kept++
            }

            // 末尾簇后缀连带基字一起回退：不留孤立 ZWJ / VS / 组合符 / 配对指示符 / 按键帽后缀。
            while (kept > 0 && isClusterSuffix(cps, kept - 1)) {
                kept--
                if (kept > 0 && !isClusterSuffix(cps, kept - 1)) kept--
            }

            if (kept == 0) return ellipsis
            val builder = StringBuilder(cps.size)
            for (index in 0 until kept) builder.appendCodePoint(cps[index])
            builder.append(ellipsis)
            return builder.toString()
        }

        // RTL 镜像路径：反转 code point 序列后复用 LTR 前缀保留逻辑，再反转还原，
        // 得到「逻辑后缀保留 + 省略号前置」的镜像截断；簇后缀回退在反转序列上对称判定。
        val reversed = cps.asReversed()
        val reversedWidths = widths.asReversed()
        var kept = 0
        var width = 0f
        while (kept < reversed.size) {
            val w = reversedWidths[kept]
            if (width + w + ellipsisWidth > maxEm) break
            width += w
            kept++
        }

        while (kept > 0 && isClusterSuffix(reversed, kept - 1)) {
            kept--
            if (kept > 0 && !isClusterSuffix(reversed, kept - 1)) kept--
        }

        if (kept == 0) return ellipsis
        val builder = StringBuilder(cps.size)
        builder.append(ellipsis)
        for (index in kept - 1 downTo 0) builder.appendCodePoint(reversed[index])
        return builder.toString()
    }

    /**
     * 文本是否放得下给定槽宽（em）。
     *
     * 边界相等为 true：宽度恰好等于 [slotWidthEm] 视为放得下；槽宽 ≤0 时仅空串放得下。
     */
    fun fitsInSlot(text: String, slotWidthEm: Float): Boolean = textWidthEm(text) <= slotWidthEm

    /**
     * 槽宽 dp / 字号 sp / 字体倍率 → 槽内可容半角字符数（em），纯 JVM 换算。
     *
     * Compose 语义：`px = dp · density`，`px = sp · fontScale · density`；两式相除
     * density 约去，槽内可容字符数 `maxEm = slotDp / (fontSizeSp · fontScale)`。
     * fontScale=1 时 sp 与 dp 同尺；fontScale≠1 时可容字符数按 `1 / fontScale` 收缩。
     * 宽度 / 字号 / 倍率任一 ≤0 → 0f（非法槽，预截断落空串），不产负 em。
     *
     * 非有限值（NaN / ±Inf）同样落 0f：原守卫只比 `<= 0f`，NaN 比较恒 false 会
     * 绕过守卫进除法，`slotDp / NaN = NaN`、`+Inf / 有限 = +Inf`，NaN / Inf em 原样
     * 透传给预截断；现入口先 [Float.isFinite] 守卫，非法槽不进除法。
     */
    fun slotWidthEm(slotDp: Float, fontSizeSp: Float, fontScale: Float = 1f): Float {
        if (slotDp <= 0f || fontSizeSp <= 0f || fontScale <= 0f) return 0f
        if (!slotDp.isFinite() || !fontSizeSp.isFinite() || !fontScale.isFinite()) return 0f
        return slotDp / (fontSizeSp * fontScale)
    }

    // ---- 私有判定 ----

    /** 闭区间表命中判定（线性扫描，表长 ≤ 8，无二分无正则）。 */
    private fun inBlocks(cp: Int, blocks: List<IntRange>): Boolean {
        for (range in blocks) if (cp in range) return true
        return false
    }

    /** 控制字符：C0 / C1 控制区（含制表、换行、回车等），宽度 0f。 */
    private fun isControl(cp: Int): Boolean = Character.isISOControl(cp)

    /** 零宽修饰符：组合附加符号、零宽连接符 / 非连接符、变体选择符、肤色修饰符、tag 字符。 */
    private fun isZeroWidthModifier(cp: Int): Boolean =
        cp == ZWSP || cp == ZWNJ || cp == ZWJ ||
            cp == KEYCAP_SUFFIX || cp == TAG_CANCEL ||
            inBlocks(cp, ZERO_WIDTH_BLOCKS)

    /** 全角 / 中日韩：`Character.isIdeographic` 命中，或落入全角 / 假名 / 谚文区段表，或显式标点校正表。 */
    private fun isFullWidth(cp: Int): Boolean =
        Character.isIdeographic(cp) ||
            inBlocks(cp, FULL_WIDTH_BLOCKS) ||
            cp in FULL_WIDTH_PUNCTUATION

    /** emoji / 象形符号：落入 emoji 区段表。 */
    private fun isPictographic(cp: Int): Boolean = inBlocks(cp, EMOJI_BLOCKS)

    /** 地区指示符（国旗配对件）。 */
    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    /** 孤立 code point 静态宽度（不看上下文）。 */
    private fun staticWidth(cp: Int): Float = when {
        isControl(cp) -> 0f
        isZeroWidthModifier(cp) -> 0f
        isFullWidth(cp) -> 2f
        isPictographic(cp) -> 2f
        else -> 1f
    }

    /** 末位 code point 是否为某字符簇的后缀件（截断回退用）。 */
    private fun isClusterSuffix(cps: List<Int>, idx: Int): Boolean {
        val cp = cps[idx]
        if (isZeroWidthModifier(cp)) return true
        if (isRegionalIndicator(cp)) {
            // 配对指示符（与前一指示符成旗）算后缀；落单首指示符不算。
            return idx > 0 && isRegionalIndicator(cps[idx - 1])
        }
        return false
    }

    /**
     * 上下文宽度解析：先给静态宽度，再按 ZWJ 链 / 国旗配对 / keycap / tag / FE0F / FE0E
     * 规则就地修正。返回 code point 列表与逐字宽度列表（等长、同序）。
     */
    private fun resolveWidths(text: String): Pair<List<Int>, List<Float>> {
        val cps = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            cps.add(cp)
            i += Character.charCount(cp)
        }
        return resolveWidths(cps)
    }

    private fun resolveWidths(cps: List<Int>): Pair<List<Int>, List<Float>> {
        val widths = cps.map { staticWidth(it) }.toMutableList()

        // ZWJ 链：ZWJ 之后的接续象形字 0f，整条链只为首象形字计 2f。
        var prevWasZwj = false
        for (idx in cps.indices) {
            val cp = cps[idx]
            if (prevWasZwj && isPictographic(cp)) widths[idx] = 0f
            prevWasZwj = cp == ZWJ
        }

        // 国旗：地区指示符成对，首字 2f、配对字 0f；串中落单指示符按 2f。
        var riOpen = false
        for (idx in cps.indices) {
            if (isRegionalIndicator(cps[idx])) {
                if (riOpen) {
                    widths[idx] = 0f
                    riOpen = false
                } else {
                    widths[idx] = 2f
                    riOpen = true
                }
            } else {
                riOpen = false
            }
        }

        // keycap 序列：基字 [FE0F] 20E3，整条 2f；后缀件 0f。
        var idx = 0
        while (idx < cps.size) {
            if (cps[idx] in KEYCAP_BASES) {
                var next = idx + 1
                if (next < cps.size && cps[next] == FE0F) next++
                if (next < cps.size && cps[next] == KEYCAP_SUFFIX) {
                    widths[idx] = 2f
                    widths[next] = 0f
                    idx = next + 1
                    continue
                }
            }
            idx++
        }

        // tag 序列：旗基 1F3F4 计 2f；tag 字母 / Cancel Tag 已在零宽表内 0f。
        var tagOpen = false
        for (idx in cps.indices) {
            val cp = cps[idx]
            if (cp == WAVING_FLAG_BASE) {
                widths[idx] = 2f
                tagOpen = true
            } else if (tagOpen && cp in 0xE0061..0xE007A) {
                widths[idx] = 0f
            } else if (tagOpen && cp == TAG_CANCEL) {
                widths[idx] = 0f
                tagOpen = false
            }
        }

        // FE0F 升前字为 emoji 宽；FE0E 降象形前字为文本宽（全角 CJK 不动）。
        for (pos in cps.indices) {
            if (pos == 0) continue
            when (cps[pos]) {
                FE0F -> if (widths[pos - 1] == 1f) widths[pos - 1] = 2f
                FE0E -> if (widths[pos - 1] == 2f && isPictographic(cps[pos - 1])) {
                    widths[pos - 1] = 1f
                }
            }
        }

        return cps to widths
    }
}
