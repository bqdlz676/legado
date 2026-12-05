package io.legado.app.core.bubble

/**
 * 气泡上下文富化纯 JVM 内核（W171；core 侧只补纯函数能力，app/help/bubble 接线留接线单）。
 *
 * 〔分工划界〕本件给定一段章节正文与一个被点中的词，算出气泡需要的三类上下文：同场人物、
 * 常见词前后缀组合、首末次出场摘录；不读人物档案库、不读词典、不起线程、不接平台 API。
 * 人物名册与别名组由上层按章节注入（同 DialogueTurnSplitter 注入说话人表的口径），本件只在
 * 正文内核对偏移、算距离、排序与出摘录；身份归并、别名消歧、皮肤样式均归后置接线层。
 *
 * 〔三类口径〕
 * - 同场人物：注入名册中在本章正文出现过的写法，排除命中词本人；按与最近一次命中的字符距离
 *   升序，每人带首次出现偏移；距离并列按首次偏移、再按写法字典序收口，保证同输入两次一致。
 * - 常见词前后缀：扫描正文合法字符二字 / 三字组合，保留以命中词为前缀或后缀者；按出现次数
 *   降序，频次相同按首次出现位置先后，再按组合字典序收口。
 * - 首末次出场：命中词在本章首次与末次出现的偏移，以及所在句摘录；摘录超预算截断并置截断
 *   标志，不在摘录文本里塞省略号（省略号由渲染层补）。
 *
 * 〔边界口径〕正文空 / 纯空白、命中词不出现、同一人物多种写法无法归并、正文超长，全部落
 * [BubbleContextResult] 显式 sealed 分支；禁 `null` 兜底、禁静默截断、禁空集合冒充「无数据」。
 */
object BubbleContextEnricher {

    /** 同场人物默认返回条数：气泡同场栏一屏可并列的人物经验上限，超出按距离截断。 */
    const val DEFAULT_COPRESENCE_LIMIT: Int = 5

    /** 常见词组合默认返回条数：前后缀候选栏一屏可列上限，超出按频次截断。 */
    const val DEFAULT_PREFIX_LIMIT: Int = 6

    /** 摘录默认字数上限：所在句超出此字数截断并标注；取 40 字约半行，看清语境又不撑长段。 */
    const val DEFAULT_EXCERPT_CHARS: Int = 40

    /** 正文超长拒绝阈值：超过此字符数不静默截断照算，直接落 [BubbleContextResult.TooLong]。 */
    const val MAX_BODY_CHARS: Int = 200_000

    /** 句读边界字符：所在句摘录在这些字符处收口；逗号顿号留在句内，不另切段。 */
    private val SENTENCE_ENDERS: CharArray = charArrayOf('。', '！', '？', '!', '?', '；', ';', '\n')

    /**
     * 富化入口：对一章正文与被点中词出三类上下文结论。
     *
     * 校验顺序：无正文闸 → 超长闸 → 命中词空白闸 → 命中扫描 → 歧义闸 → 三类上下文计算。
     * 任一非法维度落封闭 sealed 分支，禁默认值降级。
     *
     * @param body 章节正文；空串 / 纯空白返回 [BubbleContextResult.NoBody]。
     * @param token 被点中的词；空白或正文内零出现返回 [BubbleContextResult.Miss]。
     * @param knownNames 上层注入的本章可辨人名写法表；空白条目剔除；本人写法不进同场名单。
     * @param aliasGroups 别名组（同一人物的多种写法，姓+名 / 字 / 号）；命中词所在组内多种写法
     *   同时在场时不猜归并，落 [BubbleContextResult.Ambiguous] 并列候选形留痕。
     * @param coPresenceLimit 同场人物返回条数上限；≤ 0 按 [DEFAULT_COPRESENCE_LIMIT] 收口。
     * @param prefixLimit 前后缀组合返回条数上限；≤ 0 按 [DEFAULT_PREFIX_LIMIT] 收口。
     * @param excerptChars 摘录字数上限；≤ 0 按 [DEFAULT_EXCERPT_CHARS] 收口。
     * @return sealed 五分支：[BubbleContextResult.Ready] / [BubbleContextResult.NoBody] /
     *   [BubbleContextResult.Miss] / [BubbleContextResult.Ambiguous] / [BubbleContextResult.TooLong]。
     */
    fun enrich(
        body: String,
        token: String,
        knownNames: List<String> = emptyList(),
        aliasGroups: List<List<String>> = emptyList(),
        coPresenceLimit: Int = DEFAULT_COPRESENCE_LIMIT,
        prefixLimit: Int = DEFAULT_PREFIX_LIMIT,
        excerptChars: Int = DEFAULT_EXCERPT_CHARS,
    ): BubbleContextResult {
        // 边界一：正文为空或纯空白，连字符都没有，信号整体缺失，不补默认上下文。
        if (body.isBlank()) {
            return BubbleContextResult.NoBody("正文为空，无上下文可富化")
        }

        // 边界二：正文超长，不静默截断后照算；显式拒绝并带回实际长度，交上层分段处理。
        if (body.length > MAX_BODY_CHARS) {
            return BubbleContextResult.TooLong(
                reason = "正文 ${body.length} 字超出超长阈值 $MAX_BODY_CHARS，拒绝截断照算",
                bodyLength = body.length,
            )
        }

        // 边界三：命中词空白，属上层查询缺失；不拿空白词反推前后缀与出场。
        if (token.isBlank()) {
            return BubbleContextResult.Miss("命中词为空，须上层回传非空白查询词")
        }

        val hits = occurrencesOf(body, token)

        // 边界四：命中词在本章零出现，落未命中态，不返回空集合了事。
        if (hits.isEmpty()) {
            return BubbleContextResult.Miss("命中词「$token」在本章未出现，无上下文可附")
        }

        // 阈值兜底：≤ 0 的上限按默认值收口，避免一条都留不下的配置非法态混入正常结论。
        val nameLimit = if (coPresenceLimit > 0) coPresenceLimit else DEFAULT_COPRESENCE_LIMIT
        val comboLimit = if (prefixLimit > 0) prefixLimit else DEFAULT_PREFIX_LIMIT
        val excerptBudget = if (excerptChars > 0) excerptChars else DEFAULT_EXCERPT_CHARS

        // 边界五：同一人物多种写法同时在场，或命中词是多个名册写法的子串；不猜身份归并，列候选留痕。
        detectAmbiguity(body, token, knownNames, aliasGroups)?.let { ambiguous ->
            return ambiguous
        }

        val coPresence = coPresenceOf(body, token, knownNames, hits, nameLimit)
        val prefixes = prefixCombosOf(body, token, comboLimit)
        val appearance = appearanceOf(body, token, hits, excerptBudget)

        return BubbleContextResult.Ready(
            token = token,
            coPresence = coPresence,
            prefixes = prefixes,
            appearance = appearance,
        )
    }

    // ---- 内部实现 ----

    /** 命中词全部出现偏移（含重叠命中）；indexOf 步进 1 保证「晋晋」这类重叠词不漏。 */
    private fun occurrencesOf(body: String, token: String): List<Int> {
        val out = mutableListOf<Int>()
        var cursor = body.indexOf(token)
        while (cursor >= 0) {
            out += cursor
            cursor = body.indexOf(token, cursor + 1)
        }
        return out
    }

    /** 歧义检测：别名组多形在场 / 一名多写子串包含；命中即带候选形返回，否则 null 交正常分支。 */
    private fun detectAmbiguity(
        body: String,
        token: String,
        knownNames: List<String>,
        aliasGroups: List<List<String>>,
    ): BubbleContextResult.Ambiguous? {
        // 信号一：命中词所在别名组里，另有写法在本章出现；多种写法指谁不猜，全列交上层切换。
        val groupForms = aliasGroups.firstOrNull { group -> token in group }
            ?.filter { it != token && body.contains(it) }
            .orEmpty()
        if (groupForms.isNotEmpty()) {
            val candidates = linkedSetOf(token).apply { addAll(groupForms) }.toList()
            return BubbleContextResult.Ambiguous(
                reason = "命中词「$token」存在多种写法（${groupForms.joinToString("、")}），不猜身份归并",
                candidates = candidates,
            )
        }

        // 信号二：命中词是两个及以上名册写法的子串（同名 / 一名多写），锚点不足消歧，全列候选。
        val containers = knownNames.map { it.trim() }
            .filter { it.isNotEmpty() && it != token && it.contains(token) }
            .distinct()
        if (containers.size >= 2) {
            return BubbleContextResult.Ambiguous(
                reason = "命中词「$token」同时落多个写法（${containers.joinToString("、")}），锚点不足消歧",
                candidates = containers,
            )
        }
        return null
    }

    /** 同场人物：名册内出现过、排除本人；距离=与最近命中的字符间隔；排序距离→首偏移→写法字典序。 */
    private fun coPresenceOf(
        body: String,
        token: String,
        knownNames: List<String>,
        hits: List<Int>,
        limit: Int,
    ): List<CoPresencePerson> {
        val roster = knownNames.map { it.trim() }.filter { it.isNotEmpty() && it != token }.distinct()
        val people = roster.mapNotNull { name ->
            val offsets = occurrencesOf(body, name)
            if (offsets.isEmpty()) return@mapNotNull null
            val first = offsets.minOf { it }
            val distance = offsets.minOf { off ->
                hits.minOf { h -> if (off >= h) off - h else h - off }
            }
            CoPresencePerson(
                name = name,
                firstOffset = first,
                distance = distance,
                occurrences = offsets.size,
            )
        }
        val sorted = people.sortedWith(
            compareBy({ it.distance }, { it.firstOffset }, { it.name }),
        )
        return sorted.take(limit)
    }

    /** 前后缀组合：二字 / 三字合法字符窗口，保留以命中词为前缀或后缀者；频次降序→首偏移→组合字典序。 */
    private fun prefixCombosOf(body: String, token: String, limit: Int): List<PrefixCombo> {
        if (token.length > 3) return emptyList()
        val count = linkedMapOf<String, Int>()
        val firstAt = linkedMapOf<String, Int>()
        for (n in intArrayOf(2, 3)) {
            if (token.length > n) continue
            var i = 0
            while (i + n <= body.length) {
                val combo = body.substring(i, i + n)
                if (combo.length == n && combo.all(::isComboChar) && combo != token) {
                    val starts = combo.startsWith(token)
                    val ends = combo.endsWith(token)
                    if (starts || ends) {
                        count[combo] = (count[combo] ?: 0) + 1
                        if (combo !in firstAt) firstAt[combo] = i
                    }
                }
                i += 1
            }
        }
        val combos = count.map { (combo, c) ->
            val starts = combo.startsWith(token)
            val ends = combo.endsWith(token)
            PrefixCombo(
                combo = combo,
                count = c,
                firstOffset = firstAt.getValue(combo),
                role = when {
                    starts && ends -> ComboRole.BOTH
                    starts -> ComboRole.TOKEN_PREFIX
                    else -> ComboRole.TOKEN_SUFFIX
                },
            )
        }
        val sorted = combos.sortedWith(
            compareByDescending<PrefixCombo> { it.count }
                .thenBy { it.firstOffset }
                .thenBy { it.combo },
        )
        return sorted.take(limit)
    }

    /** 首末次出场：首末偏移、各自所在句摘录；单次出现时首末同为一处。 */
    private fun appearanceOf(
        body: String,
        token: String,
        hits: List<Int>,
        excerptChars: Int,
    ): WordAppearance {
        val first = hits.first()
        val last = hits.last()
        return WordAppearance(
            firstOffset = first,
            lastOffset = last,
            firstExcerpt = excerptAt(body, first, excerptChars),
            lastExcerpt = excerptAt(body, last, excerptChars),
            occurrenceCount = hits.size,
        )
    }

    /** 所在句摘录：从句读边界起收句；超字数截断并置标志，摘录文本本身不塞省略号。 */
    private fun excerptAt(body: String, offset: Int, budget: Int): Excerpt {
        var start = offset
        while (start > 0 && body[start - 1] !in SENTENCE_ENDERS) start -= 1
        var end = offset
        while (end < body.length && body[end] !in SENTENCE_ENDERS) end += 1
        val rawSegment = body.substring(start, end)
        val raw = rawSegment.trim()
        // 前导空白不计入摘录文本；源偏移随前导空格后移，保证文本与正文偏移逐字对齐。
        var lead = 0
        while (lead < rawSegment.length && rawSegment[lead].isWhitespace()) lead += 1
        val truncated = raw.length > budget
        val text = if (truncated) raw.take(budget) else raw
        return Excerpt(
            text = text,
            sourceOffset = start + lead,
            truncated = truncated,
        )
    }

    /** 组合合法字符：汉字 / 字母 / 数字；标点空白断开组合，不进前后缀候选。 */
    private fun isComboChar(c: Char): Boolean =
        c in '\u4e00'..'\u9fff' || c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'
}

/**
 * 同场人物条目（不可变纯数据；偏移对齐正文字符序列，起始含）。
 *
 * @param name 名册原始写法；归并到本名由上层人物档案层完成，本件不改名。
 * @param firstOffset 该写法在本章首次出现的字符偏移（含）。
 * @param distance 与最近一次命中词的最小字符间隔；同段人物距离小，跨段距离大。
 * @param occurrences 该写法在本章出现次数。
 */
data class CoPresencePerson(
    val name: String,
    val firstOffset: Int,
    val distance: Int,
    val occurrences: Int,
)

/** 前后缀组合与命中词的相对位置：命中词居首 / 居尾 / 两端同时贴合。 */
enum class ComboRole {
    /** 命中词是组合的前缀（命中词居首）。 */
    TOKEN_PREFIX,

    /** 命中词是组合的后缀（命中词居尾）。 */
    TOKEN_SUFFIX,

    /** 组合两端同时贴合命中词（回环写法），保留分支供上层识别。 */
    BOTH,
}

/**
 * 常见词前后缀组合条目（不可变纯数据）。
 *
 * @param combo 二字 / 三字组合原文。
 * @param count 组合在本章出现次数（含重叠命中）。
 * @param firstOffset 组合首次出现的字符偏移（含）；频次并列时按此先后收口。
 * @param role 组合与命中词的相对位置，见 [ComboRole]。
 */
data class PrefixCombo(
    val combo: String,
    val count: Int,
    val firstOffset: Int,
    val role: ComboRole,
)

/**
 * 一处出场摘录（不可变纯数据；文本与正文偏移逐字对齐）。
 *
 * @param text 所在句摘录；超预算已截断，长度 ≤ 摘录预算口径。
 * @param sourceOffset 摘录在正文中的起始偏移（含），供点击回跳定位。
 * @param truncated 原句超字数上限被截断；true 时渲染层在截断侧补省略号。
 */
data class Excerpt(
    val text: String,
    val sourceOffset: Int,
    val truncated: Boolean,
)

/**
 * 命中词本章出场结论（不可变纯数据）。
 *
 * @param firstOffset 首次出现偏移（含）。
 * @param lastOffset 末次出现偏移（含）。
 * @param firstExcerpt 首次出现所在句摘录。
 * @param lastExcerpt 末次出现所在句摘录。
 * @param occurrenceCount 命中词在本章出现总次数。
 */
data class WordAppearance(
    val firstOffset: Int,
    val lastOffset: Int,
    val firstExcerpt: Excerpt,
    val lastExcerpt: Excerpt,
    val occurrenceCount: Int,
)

/**
 * 气泡上下文富化结论（sealed 五分支；四个边界态各带非空理由或候选，供上层逐态消费）。
 *
 * 视觉样式、人物卡片跳转与候选切换入口不在本件，归后置 app/help/bubble 接线层。
 */
sealed class BubbleContextResult {

    /** 正常富化：三类上下文均算出；名单 / 组合条数按上限截断，截断口径由排序与上限参数保证。 */
    data class Ready(
        val token: String,
        val coPresence: List<CoPresencePerson>,
        val prefixes: List<PrefixCombo>,
        val appearance: WordAppearance,
    ) : BubbleContextResult()

    /** 无正文：正文空 / 纯空白；[reason] 非空带定位。 */
    data class NoBody(val reason: String) : BubbleContextResult()

    /** 未命中：命中词空白或本章零出现；[reason] 非空，不拿空集合冒充「无上下文」。 */
    data class Miss(val reason: String) : BubbleContextResult()

    /** 歧义：同一人物多种写法 / 多名落一词，锚点不足消歧；[candidates] 列候选形留痕，不猜归并。 */
    data class Ambiguous(
        val reason: String,
        val candidates: List<String>,
    ) : BubbleContextResult()

    /** 超长拒绝：正文超阈值；[bodyLength] 带回实际长度，交上层分段，不在本件内静默截断。 */
    data class TooLong(
        val reason: String,
        val bodyLength: Int,
    ) : BubbleContextResult()
}
