package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleContextEnricher] 气泡上下文富化单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：同场人物距离升序与首次偏移、本人排除、名册缺席者不入选、
 * 前后缀频次降序 / 位置并列 / 角色标注 / 标点不入组合、首末偏移与摘录对齐、长句截断标注、
 * 空正文 / 未命中 / 空白词 / 别名多形 / 同名子串 / 超长六类边界显式分支、上限截断、确定性；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleContextEnricherTest {

    /** 取 Ready 分支结论；非 Ready 态直接红，避免空断言冒充通过。 */
    private fun ready(result: BubbleContextResult): BubbleContextResult.Ready {
        assertTrue(result is BubbleContextResult.Ready)
        return result as BubbleContextResult.Ready
    }

    @Test
    fun `同场人物按与命中词距离升序排列并带首次偏移`() {
        // 红点：排序未按距离而按名册序 / 出现序，或首次偏移与正文对不上，本断言红。
        val body = "曹操与刘备饮酒。刘备叹曰。关羽在侧侍立。张飞守于帐外。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "刘备",
            knownNames = listOf("曹操", "关羽", "张飞"),
        )
        val people = ready(result).coPresence
        assertEquals(listOf("曹操", "关羽", "张飞"), people.map { it.name })
        assertEquals(body.indexOf("曹操"), people.first().firstOffset)
        assertTrue(people.first().distance <= people[1].distance)
        assertTrue(people[1].distance <= people.last().distance)
    }

    @Test
    fun `同场名单排除命中词本人`() {
        // 红点：本人写法混进同场名单，气泡把当事人自己再列一遍，本断言红。
        val body = "刘备与曹操对坐。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "刘备",
            knownNames = listOf("刘备", "曹操"),
        )
        val names = ready(result).coPresence.map { it.name }
        assertEquals(listOf("曹操"), names)
    }

    @Test
    fun `未在正文出现的名册写法不进同场名单`() {
        // 红点：名册条目未在正文核对偏移就入选，同场名单混进本章没出场的人，本断言红。
        val body = "曹操按剑而坐。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "曹操",
            knownNames = listOf("曹操", "孙权"),
        )
        val names = ready(result).coPresence.map { it.name }
        assertTrue(names.isEmpty())
    }

    @Test
    fun `前后缀组合按出现次数降序`() {
        // 红点：组合按窗口位置而非频次排序，或计数漏算 / 重复计，本断言红。
        val body = "晋国。晋国。晋国。晋文。晋文。"
        val result = BubbleContextEnricher.enrich(body = body, token = "晋")
        val prefixes = ready(result).prefixes
        assertEquals("晋国", prefixes.first().combo)
        assertEquals(3, prefixes.first().count)
        val wen = prefixes.first { it.combo == "晋文" }
        assertEquals(2, wen.count)
        assertTrue(prefixes.first().count >= wen.count)
    }

    @Test
    fun `频次相同按首次出现位置先后收口`() {
        // 红点：并列频次下按哈希序 / 字典序而非正文位置排，位置靠后的组合排到前面，本断言红。
        val body = "晋文先语。三晋后应。"
        val result = BubbleContextEnricher.enrich(body = body, token = "晋")
        val prefixes = ready(result).prefixes
        val wen = prefixes.first { it.combo == "晋文" }
        val san = prefixes.first { it.combo == "三晋" }
        assertEquals(0, wen.firstOffset)
        assertEquals(body.indexOf("三晋"), san.firstOffset)
        assertTrue(prefixes.indexOf(wen) < prefixes.indexOf(san))
    }

    @Test
    fun `首末次偏移与出现次数逐字对齐正文`() {
        // 红点：首末偏移取反、末次漏算或次数少计，本断言红。
        val body = "初闻晋于北。再闻晋于西。终见晋于东。"
        val appearance = ready(BubbleContextEnricher.enrich(body = body, token = "晋")).appearance
        assertEquals(body.indexOf("晋"), appearance.firstOffset)
        assertEquals(body.lastIndexOf("晋"), appearance.lastOffset)
        assertEquals(3, appearance.occurrenceCount)
    }

    @Test
    fun `长句摘录超预算截断并置截断标志`() {
        // 红点：长句未截断撑破字数上限，或截断标志未置位，渲染层不补省略号，本断言红。
        val body = "前".repeat(30) + "晋" + "后".repeat(30)
        val appearance = ready(BubbleContextEnricher.enrich(body = body, token = "晋")).appearance
        assertTrue(appearance.firstExcerpt.truncated)
        assertTrue(appearance.firstExcerpt.text.length <= BubbleContextEnricher.DEFAULT_EXCERPT_CHARS)
    }

    @Test
    fun `空正文返回 NoBody 不出空集合`() {
        // 红点：空正文被静默兜底出 Ready 空名单，上层收不到无正文分支，本断言红。
        val result = BubbleContextEnricher.enrich(body = "", token = "晋")
        assertTrue(result is BubbleContextResult.NoBody)
        assertTrue((result as BubbleContextResult.NoBody).reason.contains("正文"))
    }

    @Test
    fun `纯空白正文返回 NoBody`() {
        // 红点：纯空白串被当成有效正文去扫命中，本断言拿到 Ready / Miss 即红。
        val result = BubbleContextEnricher.enrich(body = "   \n\t ", token = "晋")
        assertTrue(result is BubbleContextResult.NoBody)
    }

    @Test
    fun `命中词本章零出现返回 Miss 不冒充无上下文`() {
        // 红点：未命中被压成 Ready 空三类，上层误以为本章查过一遍无人无词，本断言红。
        val result = BubbleContextEnricher.enrich(body = "曹操与刘备对坐。", token = "孙权")
        assertTrue(result is BubbleContextResult.Miss)
        assertTrue((result as BubbleContextResult.Miss).reason.contains("未出现"))
    }

    @Test
    fun `别名组多种写法同时在场返回 Ambiguous 并列候选留痕`() {
        // 红点：多形被静默归并成一条本名，或候选丢失，上层无法切换称呼，本断言红。
        val body = "苏轼字子瞻。苏子瞻执笔填词。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "苏轼",
            aliasGroups = listOf(listOf("苏轼", "苏子瞻")),
        )
        assertTrue(result is BubbleContextResult.Ambiguous)
        val ambiguous = result as BubbleContextResult.Ambiguous
        assertTrue(ambiguous.candidates.contains("苏轼"))
        assertTrue(ambiguous.candidates.contains("苏子瞻"))
        assertTrue(ambiguous.reason.isNotEmpty())
    }

    @Test
    fun `正文超阈值返回 TooLong 不静默截断照算`() {
        // 红点：超长正文被截一段后照常出 Ready，长章上下文口径失真，本断言红。
        val body = "甲".repeat(BubbleContextEnricher.MAX_BODY_CHARS + 1)
        val result = BubbleContextEnricher.enrich(body = body, token = "甲")
        assertTrue(result is BubbleContextResult.TooLong)
        val tooLong = result as BubbleContextResult.TooLong
        assertEquals(BubbleContextEnricher.MAX_BODY_CHARS + 1, tooLong.bodyLength)
        assertTrue(tooLong.reason.contains("超出"))
    }

    @Test
    fun `距离并列按首次偏移先后收口`() {
        // 红点：距离并列时未按首偏移而按名册序 / 字典序排，先出场的人排在后面，本断言红。
        // 夹具用单字名册条目仅为制造等距离并列，生产名册仍为多字写法。
        val body = "魏晋蜀"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "晋",
            knownNames = listOf("蜀", "魏"),
        )
        val names = ready(result).coPresence.map { it.name }
        assertEquals(listOf("魏", "蜀"), names)
    }

    @Test
    fun `相同输入两次调用结果一致确定性`() {
        // 红点：排序 / 计数依赖哈希遍历序或可变状态，两次调用名单顺序或组合不一致，本断言红。
        val body = "晋国在北。晋文在南。"
        val first = BubbleContextEnricher.enrich(body = body, token = "晋")
        val second = BubbleContextEnricher.enrich(body = body, token = "晋")
        assertEquals(first, second)
    }

    @Test
    fun `前缀后缀角色分别标注`() {
        // 红点：前后缀角色混标，上层按角色组词时把居尾词当居首词，本断言红。
        val body = "晋国为盟主。又有三晋之地。"
        val prefixes = ready(BubbleContextEnricher.enrich(body = body, token = "晋")).prefixes
        assertEquals(ComboRole.TOKEN_PREFIX, prefixes.first { it.combo == "晋国" }.role)
        assertEquals(ComboRole.TOKEN_SUFFIX, prefixes.first { it.combo == "三晋" }.role)
    }

    @Test
    fun `空白命中词返回 Miss`() {
        // 红点：空白词被拿去反推前后缀与出场，本断言拿到 Ready 即红。
        val result = BubbleContextEnricher.enrich(body = "晋国一隅。", token = "   ")
        assertTrue(result is BubbleContextResult.Miss)
        assertTrue((result as BubbleContextResult.Miss).reason.contains("命中词"))
    }

    @Test
    fun `单次出现首末偏移相同且两处摘录一致`() {
        // 红点：单次出场被记成首末两处不同偏移，或两份摘录各自切出不同句子，本断言红。
        val appearance = ready(
            BubbleContextEnricher.enrich(body = "惟有晋国一隅。", token = "晋"),
        ).appearance
        assertEquals(appearance.firstOffset, appearance.lastOffset)
        assertEquals(1, appearance.occurrenceCount)
        assertEquals(appearance.firstExcerpt, appearance.lastExcerpt)
    }

    @Test
    fun `标点与空白不进前后缀组合`() {
        // 红点：句读 / 空格滑进二字窗口成为候选组合，气泡列出废词，本断言红。
        val body = "晋，国 晋文。"
        val prefixes = ready(BubbleContextEnricher.enrich(body = body, token = "晋")).prefixes
        for (combo in prefixes) {
            assertTrue(combo.combo.none { it == '，' || it == ' ' || it == '。' })
        }
    }

    @Test
    fun `两名册写法同含命中词返回 Ambiguous 列候选`() {
        // 红点：一名多写被当成两个不同同场人物并列，或歧义信号漏判，本断言红。
        val body = "张仪兄在朝。张仪弟在野。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "张仪",
            knownNames = listOf("张仪兄", "张仪弟"),
        )
        assertTrue(result is BubbleContextResult.Ambiguous)
        assertEquals(2, (result as BubbleContextResult.Ambiguous).candidates.size)
    }

    @Test
    fun `同场与组合条数按上限截断`() {
        // 红点：上限参数被忽略，名单 / 组合整条全量返回撑爆气泡栏，本断言红。
        val body = "乙丙丁戊。己庚辛壬。"
        val result = BubbleContextEnricher.enrich(
            body = body,
            token = "丁",
            knownNames = listOf("乙丙", "己庚", "辛壬", "丁戊"),
            coPresenceLimit = 2,
            prefixLimit = 2,
        )
        val ready = ready(result)
        assertEquals(2, ready.coPresence.size)
        assertEquals(2, ready.prefixes.size)
    }

    @Test
    fun `摘录文本逐字对齐正文源偏移`() {
        // 红点：摘录起点偏移与文本错位，点击回跳跳到错句，本断言红。
        val body = "昨夜东风起。今朝晋州道。"
        val excerpt = ready(
            BubbleContextEnricher.enrich(body = body, token = "晋"),
        ).appearance.lastExcerpt
        val sliced = body.substring(excerpt.sourceOffset, excerpt.sourceOffset + excerpt.text.length)
        assertEquals(excerpt.text, sliced)
        assertTrue(!excerpt.truncated)
    }
}
