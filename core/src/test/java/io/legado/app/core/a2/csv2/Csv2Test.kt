package io.legado.app.core.a2.csv2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * csv2 三件（CsvParser2 / Quote2 / CsvStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：引号包裹与转义还原；字段内换行承接；不齐行补齐空字段；
 * 首行表头启发式判定；引号未闭合记 INVALID；空文档非法；统计分项对账。
 */
class Csv2Test {

    /** 正常：逗号分隔两行两字段，全 PLAIN。 */
    @Test
    fun plainCommaTwoRecords() {
        val doc = CsvParser2.parse("a,b\nc,d")
        assertEquals(2, doc.records.size)
        assertEquals("a", doc.records[0].fields[0].text)
        assertEquals("d", doc.records[1].fields[1].text)
        assertEquals(Mark2.PLAIN, doc.mark)
    }

    /** 正常：引号内逗号不切段，整段落为一个字段并记 quoted。 */
    @Test
    fun quotedFieldWithComma() {
        val doc = CsvParser2.parse("\"x,y\",z")
        assertEquals(2, doc.records[0].fields.size)
        assertEquals("x,y", doc.records[0].fields[0].text)
        assertTrue(doc.records[0].fields[0].quoted)
    }

    /** 正常：连续双引号转义还原为单个双引号。 */
    @Test
    fun doubledQuoteEscaped() {
        val doc = CsvParser2.parse("\"he said \"\"hi\"\"\"")
        assertEquals("he said \"hi\"", doc.records[0].fields[0].text)
    }

    /** 正常：引号内换行保留在字段文本中，记跨行字段。 */
    @Test
    fun embeddedNewlineInQuoted() {
        val doc = CsvParser2.parse("\"line1\nline2\",x")
        assertEquals(1, doc.records.size)
        assertTrue(doc.records[0].fields[0].text.contains("\n"))
        assertEquals(1, doc.multilineFields)
    }

    /** 边界：短行补齐到最大列数，补位字段记 ASSUMED，行回执 padded。 */
    @Test
    fun raggedRowPadded() {
        val doc = CsvParser2.parse("a,b\nc")
        assertEquals(2, doc.records[1].width)
        assertTrue(doc.records[1].padded)
        assertEquals("", doc.records[1].fields[1].text)
        assertEquals(Mark2.ASSUMED, doc.records[1].fields[1].mark)
    }

    /** 正常：首行全非空且无数值、其余行含数值，检出表头。 */
    @Test
    fun headerDetected() {
        val doc = CsvParser2.parse("name,age\n李白,30\n杜甫,28")
        assertTrue(doc.headerDetected)
        assertEquals(listOf("name", "age"), doc.header)
    }

    /** 正常：首行即数值，不立表头，header 为 null。 */
    @Test
    fun noHeaderWhenFirstRowNumeric() {
        val doc = CsvParser2.parse("1,2\n3,4")
        assertFalse(doc.headerDetected)
        assertNull(doc.header)
    }

    /** 正常：分号分隔符按入参切分。 */
    @Test
    fun semicolonDelimiter() {
        val doc = CsvParser2.parse("a;b;c", ';')
        assertEquals(3, doc.records[0].fields.size)
        assertEquals("c", doc.records[0].fields[2].text)
    }

    /** 正常：制表符分隔符按入参切分。 */
    @Test
    fun tabDelimiter() {
        val doc = CsvParser2.parse("a\tb", '\t')
        assertEquals(2, doc.records[0].fields.size)
    }

    /** 边界：字段内首尾空格随引号保留，不被 trim 掉。 */
    @Test
    fun quotedSpacesPreserved() {
        val doc = CsvParser2.parse("\"  x  \"")
        assertEquals("  x  ", doc.records[0].fields[0].text)
        assertTrue(doc.records[0].fields[0].quoted)
    }

    /** 正常：连续空字段原样保留，不吞列。 */
    @Test
    fun emptyFieldsRetained() {
        val doc = CsvParser2.parse(",,a")
        assertEquals(3, doc.records[0].fields.size)
        assertEquals("", doc.records[0].fields[0].text)
        assertEquals("", doc.records[0].fields[1].text)
        assertEquals("a", doc.records[0].fields[2].text)
    }

    /** 边界：CRLF 与裸 LF 都按记录分隔处理。 */
    @Test
    fun crlfRecordBreak() {
        val doc = CsvParser2.parse("a,b\r\nc,d")
        assertEquals(2, doc.records.size)
        assertEquals("c", doc.records[1].fields[0].text)
    }

    /** 非法：引号到文末未闭合，末条记录记 INVALID，字段文本保留。 */
    @Test
    fun unterminatedQuoteInvalid() {
        val doc = CsvParser2.parse("\"abc")
        assertEquals(Mark2.INVALID, doc.records.last().mark)
        assertEquals(Mark2.INVALID, doc.mark)
        assertEquals("abc", doc.records[0].fields[0].text)
    }

    /** 非法：纯空白文档无记录，整体记 INVALID。 */
    @Test
    fun blankDocumentInvalid() {
        val doc = CsvParser2.parse("   ")
        assertTrue(doc.records.isEmpty())
        assertEquals(Mark2.INVALID, doc.mark)
    }

    /** 边界：累加器对账记录数、字段数、表头检出数与三态分桶。 */
    @Test
    fun snapshotBucketsAndRecorder() {
        val doc = CsvParser2.parse("name,age\n李白,30\n杜甫,28")
        val recorder = CsvStats2Recorder()
        recorder.recordDoc(doc)
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(3, stats.recordCount)
        assertEquals(6, stats.fieldCount)
        assertEquals(1, stats.headerDetectedCount)
        assertEquals(0, stats.quotedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(CsvStats2.Empty, CsvStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
