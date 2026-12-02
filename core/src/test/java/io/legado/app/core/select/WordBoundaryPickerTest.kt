package io.legado.app.core.select

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WordBoundaryPicker] 选区词界判定内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：连续汉字成词、连续字母数字成词；标点空白不成词、落点取最近
 * 词并留痕；向左 / 向右逐词扩选、整句扩选；端点不越界；空正文、越界钳位、全标点、方向
 * 非法各落显式 sealed 分支；代理对不被切开；同输入两次结果一致。每条用例标注「改坏哪条
 * 生产规则会让它红」。本文件不改动生产件，不跑编译、不接渲染层。
 */
class WordBoundaryPickerTest {

    /** 取可选中态选区下标；边界分支另由类型断言卡住，状态与下标同时核对。 */
    private fun selectedOf(result: WordPickResult): Pair<Int, Int> = when (result) {
        is WordPickResult.Selected -> result.start to result.endExclusive
        is WordPickResult.OutOfRangeClamped -> result.start to result.endExclusive
        is WordPickResult.EmptyText -> error("用例期望可选中态，实得 EmptyText：${result.reason}")
        is WordPickResult.NoSelectableWord -> error("用例期望可选中态，实得 NoSelectableWord：${result.reason}")
        is WordPickResult.IllegalDirection -> error("用例期望可选中态，实得 IllegalDirection：${result.reason}")
    }

    @Test
    fun `汉字连续段成词按标点断开`() {
        // 红点：汉字被逐字切成单字词，或逗号右侧的词越界纳入左侧，本用例红。
        val text = "花间一壶酒，独酌无相亲"
        val left = WordBoundaryPicker.pickWord(text, 2)
        val (leftStart, leftEnd) = selectedOf(left)
        assertEquals(0, leftStart)
        assertEquals(5, leftEnd)
        assertEquals("花间一壶酒", text.substring(leftStart, leftEnd))

        val right = WordBoundaryPicker.pickWord(text, 8)
        val (rightStart, rightEnd) = selectedOf(right)
        assertEquals(6, rightStart)
        assertEquals(11, rightEnd)
        assertEquals("独酌无相亲", text.substring(rightStart, rightEnd))
    }

    @Test
    fun `英文字母数字连续段成词`() {
        // 红点：英文词被空格 / 数字切断，或字母数字段并入相邻汉字段，本用例红。
        val text = "hello world 中文"
        val first = WordBoundaryPicker.pickWord(text, 0)
        val (firstStart, firstEnd) = selectedOf(first)
        assertEquals(0, firstStart)
        assertEquals(5, firstEnd)
        assertEquals("hello", text.substring(firstStart, firstEnd))

        val second = WordBoundaryPicker.pickWord(text, 7)
        val (secondStart, secondEnd) = selectedOf(second)
        assertEquals(6, secondStart)
        assertEquals(11, secondEnd)
        assertEquals("world", text.substring(secondStart, secondEnd))
    }

    @Test
    fun `落点在标点上取最近词并留痕`() {
        // 红点：标点被当成半个词选中，或最近词判定左右颠倒，或留痕为空，本用例红。
        val text = "花间一壶酒，独酌无相亲"
        val result = WordBoundaryPicker.pickWord(text, 5)
        assertTrue(result is WordPickResult.Selected)
        val selected = result as WordPickResult.Selected
        assertEquals(0, selected.start)
        assertEquals(5, selected.endExclusive)
        assertEquals("花间一壶酒", text.substring(selected.start, selected.endExclusive))
        assertTrue("留痕应说明落点在标点", selected.trace.any { it.contains("标点") })
    }

    @Test
    fun `向左扩一格词纳入上一词`() {
        // 红点：左扩时起点错移到当前词中间，或未纳入上一词，本用例红。
        val text = "春风 又绿 江南岸"
        val current = IntRange(3, 4)
        val result = WordBoundaryPicker.expand(text, current, ExpandDirection.LEFT_WORD)
        val (start, endExclusive) = selectedOf(result)
        assertEquals(0, start)
        assertEquals(5, endExclusive)
        assertEquals("春风 又绿", text.substring(start, endExclusive))
    }

    @Test
    fun `向右扩一格词纳入下一词`() {
        // 红点：右扩时上界错移到当前词末尾，或未纳入下一词，本用例红。
        val text = "春风 又绿 江南岸"
        val current = IntRange(0, 1)
        val result = WordBoundaryPicker.expand(text, current, ExpandDirection.RIGHT_WORD)
        val (start, endExclusive) = selectedOf(result)
        assertEquals(0, start)
        assertEquals(5, endExclusive)
        assertEquals("春风 又绿", text.substring(start, endExclusive))
    }

    @Test
    fun `整句扩选按句末标点收束`() {
        // 红点：整句越过句末标点继续纳入下一句，或漏掉句末标点边界，本用例红。
        val text = "第一句。第二句！第三句"
        val first = WordBoundaryPicker.expand(text, IntRange(1, 1), ExpandDirection.SENTENCE)
        val (firstStart, firstEnd) = selectedOf(first)
        assertEquals(0, firstStart)
        assertEquals(4, firstEnd)
        assertEquals("第一句。", text.substring(firstStart, firstEnd))

        val second = WordBoundaryPicker.expand(text, IntRange(5, 5), ExpandDirection.SENTENCE)
        val (secondStart, secondEnd) = selectedOf(second)
        assertEquals(4, secondStart)
        assertEquals(8, secondEnd)
        assertEquals("第二句！", text.substring(secondStart, secondEnd))
    }

    @Test
    fun `扩选到正文端点保持原选区不越界`() {
        // 红点：左扩 / 右扩越过正文端点多出下标，或端点留痕缺失，本用例红。
        val text = "春风又绿"
        val current = IntRange(0, 3)
        val left = WordBoundaryPicker.expand(text, current, ExpandDirection.LEFT_WORD)
        val (leftStart, leftEnd) = selectedOf(left)
        assertEquals(0, leftStart)
        assertEquals(4, leftEnd)
        assertTrue((left as WordPickResult.Selected).trace.any { it.contains("端点") })

        val right = WordBoundaryPicker.expand(text, current, ExpandDirection.RIGHT_WORD)
        val (rightStart, rightEnd) = selectedOf(right)
        assertEquals(0, rightStart)
        assertEquals(4, rightEnd)
        assertTrue((right as WordPickResult.Selected).trace.any { it.contains("端点") })
    }

    @Test
    fun `空正文返回无正文态`() {
        // 红点：空串被兜底出空选区，或落到无可选词分支，本用例红。
        val pick = WordBoundaryPicker.pickWord("", 0)
        assertTrue(pick is WordPickResult.EmptyText)
        assertTrue((pick as WordPickResult.EmptyText).reason.isNotEmpty())

        val expand = WordBoundaryPicker.expand("", IntRange(0, 0), ExpandDirection.SENTENCE)
        assertTrue(expand is WordPickResult.EmptyText)
    }

    @Test
    fun `落点越界钳到最近端点并留痕`() {
        // 红点：越界抛异常，或钳位后选区下标超出正文，或钳位事实未留痕，本用例红。
        val text = "春风"
        val below = WordBoundaryPicker.pickWord(text, -1)
        assertTrue(below is WordPickResult.OutOfRangeClamped)
        val belowClamped = below as WordPickResult.OutOfRangeClamped
        assertEquals(0, belowClamped.anchor)
        assertEquals(0, belowClamped.start)
        assertEquals(2, belowClamped.endExclusive)
        assertTrue(belowClamped.trace.any { it.contains("钳位") })

        val above = WordBoundaryPicker.pickWord(text, 99)
        assertTrue(above is WordPickResult.OutOfRangeClamped)
        val aboveClamped = above as WordPickResult.OutOfRangeClamped
        assertEquals(1, aboveClamped.anchor)
        assertEquals(0, aboveClamped.start)
        assertEquals(2, aboveClamped.endExclusive)
        assertTrue(aboveClamped.trace.any { it.contains("钳位") })
    }

    @Test
    fun `正文全为标点返回无可选词态`() {
        // 红点：纯标点被切出词选区，或落无正文分支，本用例红。
        val punctuation = WordBoundaryPicker.pickWord("，。！？；」", 2)
        assertTrue(punctuation is WordPickResult.NoSelectableWord)
        assertTrue((punctuation as WordPickResult.NoSelectableWord).reason.isNotEmpty())

        val whitespace = WordBoundaryPicker.pickWord("   \t\n ", 1)
        assertTrue(whitespace is WordPickResult.NoSelectableWord)
    }

    @Test
    fun `方向名无法识别返回方向非法态`() {
        // 红点：未知方向名被默认成某一方向扩选，或抛异常，本用例红。
        val text = "春风又绿江南岸"
        val result = WordBoundaryPicker.expand(text, IntRange(2, 3), "SIDEWAYS")
        assertTrue(result is WordPickResult.IllegalDirection)
        assertTrue((result as WordPickResult.IllegalDirection).reason.contains("方向"))
    }

    @Test
    fun `代理对不被切成半个字符`() {
        // 红点：emoji 代理对被拆成半个字符计入选区，或英文词邻接代理时下标错位，本用例红。
        val text = "A😀B"
        val left = WordBoundaryPicker.pickWord(text, 0)
        val (leftStart, leftEnd) = selectedOf(left)
        assertEquals(0, leftStart)
        assertEquals(1, leftEnd)
        assertEquals("A", text.substring(leftStart, leftEnd))

        val right = WordBoundaryPicker.pickWord(text, 3)
        val (rightStart, rightEnd) = selectedOf(right)
        assertEquals(3, rightStart)
        assertEquals(4, rightEnd)
        assertEquals("B", text.substring(rightStart, rightEnd))

        val sentenceText = "你好😀世界。"
        val sentence = WordBoundaryPicker.expand(sentenceText, IntRange(1, 1), ExpandDirection.SENTENCE)
        val (sentenceStart, sentenceEnd) = selectedOf(sentence)
        assertEquals(0, sentenceStart)
        assertEquals(7, sentenceEnd)
        assertEquals(sentenceText, sentenceText.substring(sentenceStart, sentenceEnd))
    }

    @Test
    fun `同输入两次判定结果一致`() {
        // 红点：判定依赖随机数 / 调用顺序，两次结果下标或留痕不一致，本用例红。
        val text = "花间一壶酒，独酌无相亲"
        val first = WordBoundaryPicker.pickWord(text, 7)
        val second = WordBoundaryPicker.pickWord(text, 7)
        assertEquals(first, second)
        val (start, endExclusive) = selectedOf(first)
        assertEquals(6, start)
        assertEquals(11, endExclusive)
    }

    @Test
    fun `落点在空白上取最近词并留痕`() {
        // 红点：空白被并入相邻词，或留痕未说明落在空白，本用例红。
        val text = "hello world"
        val result = WordBoundaryPicker.pickWord(text, 5)
        assertTrue(result is WordPickResult.Selected)
        val selected = result as WordPickResult.Selected
        assertEquals(0, selected.start)
        assertEquals(5, selected.endExclusive)
        assertTrue(selected.trace.any { it.contains("空白") })
    }

    @Test
    fun `中文与英文数字相遇处互为边界`() {
        // 红点：汉字段与拉丁字母段粘连成一个词，本用例红。
        val text = "古文abc中文"
        val hanzi = WordBoundaryPicker.pickWord(text, 0)
        val (hanziStart, hanziEnd) = selectedOf(hanzi)
        assertEquals(0, hanziStart)
        assertEquals(2, hanziEnd)
        assertEquals("古文", text.substring(hanziStart, hanziEnd))

        val alnum = WordBoundaryPicker.pickWord(text, 3)
        val (alnumStart, alnumEnd) = selectedOf(alnum)
        assertEquals(2, alnumStart)
        assertEquals(5, alnumEnd)
        assertEquals("abc", text.substring(alnumStart, alnumEnd))
    }

    @Test
    fun `右引号作为整句收束界符`() {
        // 红点：」未被识别为句界，整句越过引号纳入后续正文，本用例红。
        val text = "他说「快看」然后走了"
        val result = WordBoundaryPicker.expand(text, IntRange(7, 7), ExpandDirection.SENTENCE)
        val (start, endExclusive) = selectedOf(result)
        assertEquals(6, start)
        assertEquals(10, endExclusive)
        assertEquals("然后走了", text.substring(start, endExclusive))
    }

    @Test
    fun `中文方向名映射到对应扩选方向`() {
        // 红点：「向左」「整句」方向名未映射到枚举，落非法分支，本用例红。
        val text = "春风 又绿"
        val left = WordBoundaryPicker.expand(text, IntRange(3, 4), "向左")
        val (leftStart, leftEnd) = selectedOf(left)
        assertEquals(0, leftStart)
        assertEquals(5, leftEnd)

        val sentence = WordBoundaryPicker.expand(text, IntRange(1, 1), "整句")
        val (sentenceStart, sentenceEnd) = selectedOf(sentence)
        assertEquals(0, sentenceStart)
        assertEquals(5, sentenceEnd)
    }

    @Test
    fun `当前选区越界或倒置返回方向非法态`() {
        // 红点：非法选区被兜底成空选区，或抛异常，本用例红。
        val text = "春风又绿"
        val reversed = WordBoundaryPicker.expand(text, IntRange(3, 1), ExpandDirection.RIGHT_WORD)
        assertTrue(reversed is WordPickResult.IllegalDirection)

        val outOfRange = WordBoundaryPicker.expand(text, IntRange(-1, 1), ExpandDirection.SENTENCE)
        assertTrue(outOfRange is WordPickResult.IllegalDirection)
    }
}
