package io.legado.app.core.data.progsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgSyncCodec] 序列化往返单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：四类条目往返无损；根级 / 条目级未知字段保留向前兼容；未知类别跳过；
 * 高版本号不被拒。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgSyncCodecTest {

    private fun progressEntry() = ReadProgressEntry(
        bookId = "book-1",
        chapterId = "ch-001",
        chapterIndex = 2,
        charOffset = 128,
        bookName = "左传",
        author = "左丘明",
        lastModified = 1700000001000L,
        extras = mapOf("futureField" to "v2"),
    )

    private fun vocabEntry() = VocabLogEntry(
        word = "克",
        bookId = "book-1",
        chapterId = "ch-001",
        definition = "战胜",
        note = "批注",
        createdAt = 1700000000000L,
        lastModified = 1700000002000L,
    )

    private fun inkEntry() = InkPageEntry(
        pageId = "ink-9",
        bookId = "book-1",
        chapterId = "ch-001",
        strokesJson = """{"paths":[]}""",
        lastModified = 1700000003000L,
    )

    private fun markerEntry() = BookmarkHighlightEntry(
        marker = ProgMarker.HIGHLIGHT,
        bookId = "book-1",
        chapterId = "ch-001",
        chapterPos = 40,
        chapterPosEnd = 66,
        text = "郑伯克段于鄢",
        note = "篇首",
        styleJson = """{"color":"cinnabar"}""",
        lastModified = 1700000004000L,
    )

    private fun roundTrip(doc: ProgSyncDocument): ProgSyncDocument? =
        ProgSyncCodec.decode(ProgSyncCodec.encode(doc))

    @Test
    fun `阅读进度条目往返字段无损`() {
        // 红点：任一字段回读丢失 / 类型被改，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.READ_PROGRESS,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(progressEntry()),
        )
        val decoded = roundTrip(doc)!!
        assertEquals(ProgSyncKind.READ_PROGRESS, decoded.kind)
        assertEquals("dev-a", decoded.deviceId)
        assertEquals(1700000000000L, decoded.capturedAt)
        assertEquals(progressEntry(), decoded.entries.first())
    }

    @Test
    fun `生字本条目往返字段无损`() {
        // 红点：word / definition / note / createdAt 任一回读丢失，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.VOCAB_LOG,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(vocabEntry()),
        )
        val decoded = roundTrip(doc)!!
        assertEquals(vocabEntry(), decoded.entries.first())
    }

    @Test
    fun `画板条目笔迹 JSON 整段透传往返无损`() {
        // 红点：strokesJson 被解析 / 改写 / 截断，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.INK_PAGE,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(inkEntry()),
        )
        val decoded = roundTrip(doc)!!
        assertEquals(inkEntry(), decoded.entries.first())
    }

    @Test
    fun `书签高亮条目往返字段无损`() {
        // 红点：marker / 起止偏移 / note / styleJson 任一回读丢失，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.BOOKMARK_HIGHLIGHT,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(markerEntry()),
        )
        val decoded = roundTrip(doc)!!
        assertEquals(markerEntry(), decoded.entries.first())
    }

    @Test
    fun `根级未知字段保留到 extras 不丢失`() {
        // 红点：解码丢弃未认识的根字段，向前兼容破口，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.READ_PROGRESS,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(progressEntry()),
            extras = mapOf("futureRootFlag" to 42, "futureRootText" to "ok"),
        )
        val decoded = roundTrip(doc)!!
        assertEquals(42L, decoded.extras["futureRootFlag"])
        assertEquals("ok", decoded.extras["futureRootText"])
    }

    @Test
    fun `条目级未知字段保留到条目 extras 不丢失`() {
        // 红点：条目未知字段在往返中被清掉，本断言红。
        val doc = ProgSyncDocument(
            kind = ProgSyncKind.READ_PROGRESS,
            deviceId = "dev-a",
            capturedAt = 1700000000000L,
            entries = listOf(progressEntry()),
        )
        val decoded = roundTrip(doc)!!
        assertEquals("v2", decoded.entries.first().extras["futureField"])
    }

    @Test
    fun `未知类别文档解码返回 null 不猜测类别`() {
        // 红点：未知 kind 被强行归到某一类，本断言拿到非 null 即红。
        val raw = """{"kind":"future_kind","schemaVersion":9,"deviceId":"x","capturedAt":1,"entries":[]}"""
        assertNull(ProgSyncCodec.decode(raw))
    }

    @Test
    fun `高于本端的 schemaVersion 照常解码不拒绝`() {
        // 红点：高版本被拒 / 版本号丢弃，向前兼容破口，本断言红。
        val raw = """{"kind":"read_progress","schemaVersion":7,"deviceId":"d","capturedAt":1,"entries":[]}"""
        val decoded = ProgSyncCodec.decode(raw)!!
        assertEquals(7, decoded.schemaVersion)
        assertTrue(decoded.entries.isEmpty())
    }
}
