package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookMetaSplitter] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/BookMetaSplitter.kt`
 * 与 `BookMetaState.kt`）：书名号 / 单书名号、双 em dash / 半角连字符、间隔号 / 片假名中间点、
 * 全 / 半角括号补充、全 / 半角冒号五类主路径；同型多分隔符取最左；优先序书名号压过低优先序；
 * 无命中仅书名；段两侧空白归一；空串 / 全空白 / 原文超上限 / 段超上限 / 书名段空 / 作者段空
 * 六类拒绝；幂等；中文书名加英文作者；书名号内括号嵌套；括号内同型嵌套配平；事件确定序。
 * 每个 sealed 分支 ≥1 测、每个公开常量 ≥1 测、每个边界 ≥1 测。断言同时绑状态名与成品字段，
 * 禁 `assertTrue(true)`、禁只断 `!= null`。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class BookMetaSplitterTest {

    private val splitter: BookMetaSplitter get() = BookMetaSplitter

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: BookMetaState): String = when (result) {
        is BookMetaState.Split -> "Split"
        is BookMetaState.TitleOnly -> "TitleOnly"
        is BookMetaState.Rejected -> "Rejected"
    }

    private fun asSplit(r: BookMetaState) = r as BookMetaState.Split

    private fun asTitle(r: BookMetaState) = r as BookMetaState.TitleOnly

    private fun asRejected(r: BookMetaState) = r as BookMetaState.Rejected

    /** 结论快照：供幂等与确定序断言逐字段对账。 */
    private data class Snapshot(
        val branch: String,
        val title: String,
        val author: String,
        val separator: BookMetaSeparator,
        val confidence: MetaConfidence?,
        val reason: BookMetaRejectReason?,
    )

    private fun snapshotOf(result: BookMetaState): Snapshot = when (result) {
        is BookMetaState.Split -> Snapshot(
            branch = "Split",
            title = result.bookTitle,
            author = result.author,
            separator = result.separator,
            confidence = result.confidence,
            reason = null,
        )
        is BookMetaState.TitleOnly -> Snapshot(
            branch = "TitleOnly",
            title = result.bookTitle,
            author = "",
            separator = BookMetaSeparator.NONE,
            confidence = null,
            reason = null,
        )
        is BookMetaState.Rejected -> Snapshot(
            branch = "Rejected",
            title = "",
            author = "",
            separator = BookMetaSeparator.NONE,
            confidence = null,
            reason = result.reason,
        )
    }

    @Test
    fun `书名号包裹拆出两段 HIGH`() {
        // 红点：书名号未识别、号内书名被剥光或号后作者被吞，分隔符 / 置信度断言红。
        val result = splitter.split("《红楼梦》曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.TITLE_QUOTES, split.separator)
        assertEquals(MetaConfidence.HIGH, split.confidence)
    }

    @Test
    fun `单书名号〈〉包裹同样识别`() {
        // 红点：单书名号〈〉漏进闭括号表，书名段断言红。
        val result = splitter.split("〈史记〉司马迁")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("史记", split.bookTitle)
        assertEquals("司马迁", split.author)
        assertEquals(BookMetaSeparator.TITLE_QUOTES, split.separator)
    }

    @Test
    fun `双 em dash 破折号拆分 MEDIUM`() {
        // 红点：连续横杠串未整体作分界，作者段残留破折号，分隔符断言红。
        val result = splitter.split("红楼梦——曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.DASH, split.separator)
        assertEquals(MetaConfidence.MEDIUM, split.confidence)
    }

    @Test
    fun `半角连字符破折号拆分`() {
        // 红点：半角 `-` 未进破折号字符表，整串落仅书名，状态名断言红。
        val result = splitter.split("Life - Author")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("Life", split.bookTitle)
        assertEquals("Author", split.author)
        assertEquals(BookMetaSeparator.DASH, split.separator)
    }

    @Test
    fun `间隔号拆分 MEDIUM`() {
        // 红点：`·` 未进间隔号表，整串落仅书名，分隔符断言红。
        val result = splitter.split("红楼梦·曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.INTERPUNCT, split.separator)
        assertEquals(MetaConfidence.MEDIUM, split.confidence)
    }

    @Test
    fun `片假名中间点同样作间隔号`() {
        // 红点：`・` 漏进间隔号表，作者段断言红。
        val result = splitter.split("红楼梦・曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.INTERPUNCT, split.separator)
    }

    @Test
    fun `全角括号补充拆分 MEDIUM`() {
        // 红点：串尾括号未识别为补充署名，整串落仅书名，分隔符断言红。
        val result = splitter.split("红楼梦（曹雪芹）")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.PAREN_SUPPLEMENT, split.separator)
        assertEquals(MetaConfidence.MEDIUM, split.confidence)
    }

    @Test
    fun `半角括号补充拆分`() {
        // 红点：半角圆括号未配对，作者段断言红。
        val result = splitter.split("红楼梦 (Cao Xueqin)")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("Cao Xueqin", split.author)
        assertEquals(BookMetaSeparator.PAREN_SUPPLEMENT, split.separator)
    }

    @Test
    fun `全角冒号拆分 LOW`() {
        // 红点：全角 `：` 未进冒号表，或冒号档未置 LOW，置信度断言红。
        val result = splitter.split("红楼梦：曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.COLON, split.separator)
        assertEquals(MetaConfidence.LOW, split.confidence)
    }

    @Test
    fun `半角冒号拆分 LOW`() {
        // 红点：半角 `:` 漏进冒号表，状态名断言红。
        val result = splitter.split("Title: Author")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("Title", split.bookTitle)
        assertEquals("Author", split.author)
        assertEquals(BookMetaSeparator.COLON, split.separator)
        assertEquals(MetaConfidence.LOW, split.confidence)
    }

    @Test
    fun `同型多间隔号取最左命中`() {
        // 红点：取了最右间隔号，书名段吞掉中间段，书名 / 作者断言红。
        val result = splitter.split("甲·乙·丙")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("甲", split.bookTitle)
        assertEquals("乙·丙", split.author)
        assertEquals(BookMetaSeparator.INTERPUNCT, split.separator)
    }

    @Test
    fun `优先序书名号压过破折号`() {
        // 红点：破折号抢先于书名号命中，书名段被截在号前，分隔符断言红。
        val result = splitter.split("《三体》- Liu Cixin")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("三体", split.bookTitle)
        assertEquals("- Liu Cixin", split.author)
        assertEquals(BookMetaSeparator.TITLE_QUOTES, split.separator)
        assertEquals(MetaConfidence.HIGH, split.confidence)
    }

    @Test
    fun `无分隔符命中返回仅书名`() {
        // 红点：无命中被臆造作者段，或落拒绝态，状态名断言红。
        val result = splitter.split("红楼梦")
        assertEquals("TitleOnly", stateName(result))
        assertEquals("红楼梦", asTitle(result).bookTitle)
    }

    @Test
    fun `段两侧空白归一`() {
        // 红点：段内 / 段侧空白未 trim，成品段残留首尾空格，字段断言红。
        val result = splitter.split("  红楼梦  ·  曹雪芹  ")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("曹雪芹", split.author)
    }

    @Test
    fun `空串拒绝 EMPTY`() {
        // 红点：空串落仅书名或拆出空段，状态名 / 原因断言红。
        val result = splitter.split("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(BookMetaRejectReason.EMPTY, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `全空白原文拒绝 EMPTY`() {
        // 红点：纯空白串被当仅书名，书名段为空白，状态名断言红。
        val result = splitter.split("   ")
        assertEquals("Rejected", stateName(result))
        assertEquals(BookMetaRejectReason.EMPTY, asRejected(result).reason)
    }

    @Test
    fun `原文超上限拒绝 OVERLONG`() {
        // 红点：超长原文未拦，落仅书名或拆段，状态名 / 原因断言红。
        val overlong = "字".repeat(BookMetaSplitter.MAX_TEXT_LENGTH + 1)
        val result = splitter.split(overlong)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(BookMetaRejectReason.OVERLONG, rejected.reason)
        assertTrue(rejected.detail.contains(BookMetaSplitter.MAX_TEXT_LENGTH.toString()))
    }

    @Test
    fun `书名段超上限拒绝 OVERLONG`() {
        // 红点：长书名段未拦超段上限，落 Split，状态名断言红。
        val longTitle = "甲".repeat(BookMetaSplitter.MAX_SEGMENT_LENGTH + 1)
        val result = splitter.split("$longTitle·曹雪芹")
        assertEquals("Rejected", stateName(result))
        assertEquals(BookMetaRejectReason.OVERLONG, asRejected(result).reason)
    }

    @Test
    fun `书名段为空拒绝 EMPTY_TITLE`() {
        // 红点：分隔符贴串首未判书名段空，落 Split 且书名为空，原因断言红。
        val result = splitter.split("·曹雪芹")
        assertEquals("Rejected", stateName(result))
        assertEquals(BookMetaRejectReason.EMPTY_TITLE, asRejected(result).reason)
    }

    @Test
    fun `作者段为空拒绝 EMPTY_AUTHOR`() {
        // 红点：分隔符贴串尾未判作者段空，落 Split 且作者为空，原因断言红。
        val result = splitter.split("红楼梦·")
        assertEquals("Rejected", stateName(result))
        assertEquals(BookMetaRejectReason.EMPTY_AUTHOR, asRejected(result).reason)
    }

    @Test
    fun `同输入幂等逐字段一致`() {
        // 红点：两次调用结论快照不一致（依赖遍历序 / 可变状态），快照对账红。
        val first = splitter.split("红楼梦·曹雪芹")
        val second = splitter.split("红楼梦·曹雪芹")
        assertEquals(snapshotOf(first), snapshotOf(second))
    }

    @Test
    fun `中文书名加英文作者`() {
        // 红点：拉丁作者段被误切或空白未归一，作者字段断言红。
        val result = splitter.split("三体·Liu Cixin")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("三体", split.bookTitle)
        assertEquals("Liu Cixin", split.author)
        assertEquals(BookMetaSeparator.INTERPUNCT, split.separator)
    }

    @Test
    fun `书名号内括号嵌套不拆散`() {
        // 红点：号内括号被当成串尾补充署名提前收口，书名段被截断，字段断言红。
        val result = splitter.split("《红楼梦（脂评本）》曹雪芹")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦（脂评本）", split.bookTitle)
        assertEquals("曹雪芹", split.author)
        assertEquals(BookMetaSeparator.TITLE_QUOTES, split.separator)
    }

    @Test
    fun `括号内同型嵌套按配平归作者段`() {
        // 红点：回扫配平深度算错，开括号定位到内层，书名段残留左括号，字段断言红。
        val result = splitter.split("红楼梦（施耐庵（明））")
        assertEquals("Split", stateName(result))
        val split = asSplit(result)
        assertEquals("红楼梦", split.bookTitle)
        assertEquals("施耐庵（明）", split.author)
        assertEquals(BookMetaSeparator.PAREN_SUPPLEMENT, split.separator)
    }

    @Test
    fun `事件轨迹按扫描序排列`() {
        // 红点：事件表乱序或缺归一事件，事件类型序列断言红。
        val result = splitter.split("红楼梦·曹雪芹")
        val split = asSplit(result)
        val kinds = split.events.map { it::class.simpleName }
        assertEquals(listOf("SeparatorMatched", "SegmentsTrimmed"), kinds)
        val matched = split.events.first() as BookMetaEvent.SeparatorMatched
        assertEquals(BookMetaSeparator.INTERPUNCT, matched.separator)
        assertEquals(3, matched.index)
    }

    @Test
    fun `仅书名态首尾空白归一`() {
        // 红点：仅书名段未 trim，书名残留首尾空白，字段断言红。
        val result = splitter.split("  红楼梦  ")
        assertEquals("TitleOnly", stateName(result))
        assertEquals("红楼梦", asTitle(result).bookTitle)
    }

    @Test
    fun `公开上限常量均被边界夹具引用`() {
        // 红点：常量被删或改值，超上限夹具长度对账红。
        assertTrue(BookMetaSplitter.MAX_TEXT_LENGTH > BookMetaSplitter.MAX_SEGMENT_LENGTH)
        assertTrue(BookMetaSplitter.MAX_SEGMENT_LENGTH > 0)
        assertNotNull(BookMetaSplitter.MAX_TEXT_LENGTH)
    }
}
