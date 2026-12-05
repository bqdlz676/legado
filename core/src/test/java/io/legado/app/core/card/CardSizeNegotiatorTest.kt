package io.legado.app.core.card

import io.legado.app.core.card.CardType
import io.legado.app.core.card.CardSizeResult.InvalidWidth
import io.legado.app.core.card.CardSizeResult.MissingTitle
import io.legado.app.core.card.CardSizeResult.OverUpperBound
import io.legado.app.core.card.CardSizeResult.RaisedToFloor
import io.legado.app.core.card.CardSizeResult.UnknownType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardSizeNegotiator] 卡片尺寸协商单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：12 类常量表；标题 ≤2 行 / 描述 ≤3 行 / 出处 ≤1 行截断留痕；
 * 自然高低于最小高抬到下限；超最大高给超出量；宽非法 / 未知类型 / 标题缺失各有封闭分支；
 * 纯函数同输入两次一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class CardSizeNegotiatorTest {

    /** 夹具快捷协商；未给文本时按短内容构造，非法边界用例单独覆盖。 */
    private fun negotiate(
        typeKey: String,
        title: String = "标题",
        desc: String = "描述",
        source: String = "出处",
        widthDp: Float = 300f,
    ) = CardSizeNegotiator.negotiate(typeKey, title, desc, source, widthDp)

    @Test
    fun `战役横卡短内容自然高不足96dp抬到固定高下限`() {
        // 红点：固定高卡被按自然高放行（未抬限），或下限取值取错，子类型与 floorHeightDp 断言会红。
        val result = negotiate(CardType.CAMPAIGN_FEATURED_ROW.specKey, title = "书名", desc = "一句描述", source = "副标题")
        val raised = result as RaisedToFloor
        assertEquals(96f, raised.floorHeightDp, 1e-6f)
        assertEquals(96f, raised.layout.finalHeightDp, 1e-6f)
        assertTrue(raised.layout.naturalHeightDp < 96f)
    }

    @Test
    fun `名物条目卡短内容自然高不足60dp抬到自适应下限`() {
        // 红点：60-80dp 区间卡下限被漏掉，或抬限后落定高仍记自然高，floorHeightDp / finalHeightDp 断言会红。
        val result = negotiate(CardType.OBJECT_ENTRY.specKey, title = "短标题", desc = "一句描述", source = "出处")
        val raised = result as RaisedToFloor
        assertEquals(60f, raised.floorHeightDp, 1e-6f)
        assertEquals(60f, raised.layout.finalHeightDp, 1e-6f)
    }

    @Test
    fun `标题超两行截断展示两行并标被截字符数`() {
        // 红点：标题未按 2 行上限截断，或被截字符数算错，shownLines / truncatedChars 断言会红。
        val longTitle = "字".repeat(50)
        val result = negotiate(CardType.OBJECT_ENTRY.specKey, title = longTitle, widthDp = 200f)
        val laid = result as CardSizeResult.Laid
        val title = laid.layout.title
        assertEquals(12, title.charsPerLine)
        assertEquals(5, title.totalLines)
        assertEquals(2, title.shownLines)
        assertEquals(24, title.shownChars)
        assertEquals(26, title.truncatedChars)
        assertTrue(title.ellipsisAppended)
    }

    @Test
    fun `描述超三行截断展示三行并标被截字符数`() {
        // 红点：描述未按 3 行上限截断，或截断字数取整行口径出错，shownLines / truncatedChars 断言会红。
        val longDesc = "字".repeat(80)
        val result = negotiate(CardType.OBJECT_ENTRY.specKey, desc = longDesc, widthDp = 200f)
        val layout = when (result) {
            is CardSizeResult.OverUpperBound -> result.layout
            is CardSizeResult.Laid -> result.layout
            else -> error("unexpected result $result")
        }
        val desc = layout.desc
        assertEquals(16, desc.charsPerLine)
        assertEquals(5, desc.totalLines)
        assertEquals(3, desc.shownLines)
        assertEquals(48, desc.shownChars)
        assertEquals(32, desc.truncatedChars)
        assertTrue(desc.ellipsisAppended)
    }

    @Test
    fun `出处超一行截断展示一行并标被截字符数`() {
        // 红点：出处未按 1 行上限截断，或被截字符数漏算，shownLines / truncatedChars 断言会红。
        val longSource = "字".repeat(30)
        val result = negotiate(CardType.OBJECT_ENTRY.specKey, source = longSource, widthDp = 200f)
        val layout = when (result) {
            is CardSizeResult.RaisedToFloor -> result.layout
            is CardSizeResult.Laid -> result.layout
            else -> error("unexpected result $result")
        }
        val source = layout.source
        assertEquals(19, source.charsPerLine)
        assertEquals(2, source.totalLines)
        assertEquals(1, source.shownLines)
        assertEquals(19, source.shownChars)
        assertEquals(11, source.truncatedChars)
        assertTrue(source.ellipsisAppended)
    }

    @Test
    fun `名物条目长内容超80dp上限给超出量且不缩字号`() {
        // 红点：超上限被误判成容纳 / 抬限，或超出量算成负，子类型、upperBoundDp、excessDp 断言会红。
        val result = negotiate(
            CardType.OBJECT_ENTRY.specKey,
            title = "字".repeat(50),
            desc = "字".repeat(80),
            source = "字".repeat(30),
            widthDp = 200f,
        )
        val over = result as OverUpperBound
        assertEquals(80f, over.upperBoundDp, 1e-6f)
        assertTrue(over.excessDp > 0f)
        assertEquals(over.layout.naturalHeightDp, over.layout.finalHeightDp, 1e-6f)
        assertEquals(over.layout.naturalHeightDp - over.upperBoundDp, over.excessDp, 1e-6f)
    }

    @Test
    fun `抬到下限态落定高等于下限高且自然高原样留痕`() {
        // 红点：抬限后自然高被改写，或落定高未取下限，两个高度字段断言会红。
        val result = negotiate(CardType.SETTING_ROW.specKey, title = "行", desc = "值", source = "", widthDp = 200f)
        val raised = result as RaisedToFloor
        assertEquals(48f, raised.floorHeightDp, 1e-6f)
        assertEquals(48f, raised.layout.finalHeightDp, 1e-6f)
        assertTrue(raised.layout.naturalHeightDp < 48f)
    }

    @Test
    fun `未知类型走未知类型态不兜底成默认档`() {
        // 红点：未知名被静默兜底成某默认卡，子类型或原始键名断言会红。
        val result = negotiate("雷电卡片")
        val unknown = result as UnknownType
        assertEquals("雷电卡片", unknown.rawKey)
    }

    @Test
    fun `可用宽为零走宽非法态`() {
        // 红点：零宽被静默按合法宽测算，子类型断言会红。
        val result = negotiate(CardType.SEARCH_RESULT.specKey, widthDp = 0f)
        val invalid = result as InvalidWidth
        assertEquals(0f, invalid.widthDp, 1e-6f)
    }

    @Test
    fun `可用宽为负走宽非法态并带回数值`() {
        // 红点：负宽被当成合法宽，或原因串丢了负数值，子类型与 reason 断言会红。
        val result = negotiate(CardType.SEARCH_RESULT.specKey, widthDp = -8f)
        val invalid = result as InvalidWidth
        assertEquals(-8f, invalid.widthDp, 1e-6f)
        assertTrue(invalid.reason.contains("-8"))
    }

    @Test
    fun `标题空白走标题缺失态`() {
        // 红点：空标题被按空串折行放行，子类型断言会红。
        val result = negotiate(CardType.OBJECT_ENTRY.specKey, title = "   ")
        assertTrue(result is MissingTitle)
    }

    @Test
    fun `未截断行省略号标记为假`() {
        // 红点：短文本被误标截断省略号，接线层会在单行尾硬加省略号，布尔断言会红。
        val result = negotiate(CardType.CAMPAIGN_FEATURED_ROW.specKey, title = "书名", desc = "描述", source = "出处")
        val layout = when (result) {
            is CardSizeResult.RaisedToFloor -> result.layout
            is CardSizeResult.Laid -> result.layout
            else -> error("unexpected result $result")
        }
        assertFalse(layout.title.ellipsisAppended)
        assertFalse(layout.desc.ellipsisAppended)
        assertFalse(layout.source.ellipsisAppended)
    }

    @Test
    fun `同输入两次协商结果一致确定性`() {
        // 红点：协商读了时钟 / 无序遍历导致两次结果分叉，相等断言会红。
        val first = negotiate(CardType.OBJECT_ENTRY.specKey, title = "字".repeat(50), desc = "字".repeat(80), source = "字".repeat(30))
        val second = negotiate(CardType.OBJECT_ENTRY.specKey, title = "字".repeat(50), desc = "字".repeat(80), source = "字".repeat(30))
        assertEquals(first, second)
    }

    @Test
    fun `扣双边内边距后版心宽为负走宽非法态`() {
        // 红点：窄宽下内边距被静默吃掉，版心宽按负宽折行，子类型断言会红。
        val result = negotiate(CardType.SEARCH_RESULT.specKey, widthDp = 10f)
        assertTrue(result is InvalidWidth)
    }

    @Test
    fun `十二类枚举键名齐全且互不重复`() {
        // 红点：枚举被增删一类，或键名重复导致 fromKey 命中歧义，size 与键名集合断言会红。
        val types = CardType.values()
        assertEquals(12, types.size)
        val keys = types.map { it.specKey }
        assertEquals(keys.toSet().size, keys.size)
        assertEquals(
            listOf(
                "bookshelf-book",
                "campaign-featured-row",
                "classic-vertical",
                "topic-bar",
                "marx-party-history",
                "search-result",
                "object-index-entry",
                "object-entry",
                "relation-node",
                "share-excerpt",
                "empty-state",
                "setting-row",
            ),
            keys,
        )
    }

    @Test
    fun `每行字数按版心宽与字号折算`() {
        // 红点：每行字数按字号 / 宽折算口径出错（未扣内边距或未向下取整），charsPerLine 断言会红。
        val result = negotiate(CardType.CAMPAIGN_FEATURED_ROW.specKey, widthDp = 300f)
        val layout = when (result) {
            is CardSizeResult.RaisedToFloor -> result.layout
            is CardSizeResult.Laid -> result.layout
            else -> error("unexpected result $result")
        }
        assertEquals(17, layout.title.charsPerLine)
        assertEquals(25, layout.desc.charsPerLine)
        assertEquals(23, layout.source.charsPerLine)
    }

    @Test
    fun `空描述空出处记零行零高`() {
        // 红点：空槽位被算成一行占位高，纵向留白虚增，shownLines / heightDp 断言会红。
        val result = negotiate(CardType.SHARE_EXCERPT.specKey, title = "文段", desc = "", source = "出处")
        val laid = result as CardSizeResult.Laid
        assertEquals(0, laid.layout.desc.shownLines)
        assertEquals(0f, laid.layout.desc.heightDp, 1e-6f)
        assertEquals(1, laid.layout.source.shownLines)
    }

    @Test
    fun `规格无出处行的卡片出处槽零字号零行`() {
        // 红点：无出处行的类被赋了默认字号，出处槽凭空占高，sourceSp / shownLines 断言会红。
        assertEquals(0f, CardType.TOPIC_HORIZONTAL_BAR.sourceSp, 1e-6f)
        val result = negotiate(CardType.TOPIC_HORIZONTAL_BAR.specKey, title = "标题", desc = "预览", source = "不该出现")
        val layout = when (result) {
            is CardSizeResult.RaisedToFloor -> result.layout
            is CardSizeResult.Laid -> result.layout
            else -> error("unexpected result $result")
        }
        assertEquals(0, layout.source.shownLines)
        assertEquals(0f, layout.source.heightDp, 1e-6f)
    }

    @Test
    fun `超上限态三段截断留痕与展示行数符合上限`() {
        // 红点：超上限分支绕过截断测算，展示行数越过槽位上限，shownLines 断言会红。
        val result = negotiate(
            CardType.OBJECT_ENTRY.specKey,
            title = "字".repeat(50),
            desc = "字".repeat(80),
            source = "字".repeat(30),
            widthDp = 200f,
        )
        val over = result as OverUpperBound
        assertEquals(2, over.layout.title.shownLines)
        assertEquals(3, over.layout.desc.shownLines)
        assertEquals(1, over.layout.source.shownLines)
        assertTrue(over.layout.title.ellipsisAppended)
        assertTrue(over.layout.desc.ellipsisAppended)
        assertTrue(over.layout.source.ellipsisAppended)
    }
}
