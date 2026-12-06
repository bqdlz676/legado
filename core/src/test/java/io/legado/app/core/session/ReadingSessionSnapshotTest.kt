package io.legado.app.core.session

import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.DecodeError
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.Decoded
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.EmptySnapshot
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.EscapingInvalid
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.FieldCountMismatch
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.MissingBookId
import io.legado.app.core.session.ReadingSessionSnapshot.DecodeOutcome.VersionTooNew
import io.legado.app.core.session.ReadingSessionSnapshot.LayoutParams
import io.legado.app.core.session.ReadingSessionSnapshot.PageDirection
import io.legado.app.core.session.ReadingSessionSnapshot.PageOrientation
import io.legado.app.core.session.ReadingSessionSnapshot.RestoreOutcome
import io.legado.app.core.session.ReadingSessionSnapshot.RestoreOutcome.ChapterNotFound
import io.legado.app.core.session.ReadingSessionSnapshot.RestoreOutcome.Restored
import io.legado.app.core.session.ReadingSessionSnapshot.SessionState
import io.legado.app.core.session.ReadingSessionSnapshot.SnapshotOrigin.MigratedFromV1
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ReadingSessionSnapshot] 阅读会话快照编解码 / 迁移 / 恢复单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：v2 字段固定顺序往返逐字段相等；v1 缺朗读进度补默认 0 并标迁移；
 * v3+ 拒收；分隔符 / 反斜杠转义往返；偏移越界钳文末留痕；章不存在给最近有效章；空串 / 字段数
 * 不符 / 转义非法 / 缺书标识各落对应 sealed 态。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ReadingSessionSnapshotTest {

    /** 测试夹具：版式 18pt 竖排、行距 1.8、标准分页档。 */
    private fun layout() = LayoutParams(
        fontSize = 18f,
        orientation = PageOrientation.Vertical,
        lineSpacing = 1.8f,
        paginationTier = 1,
    )

    /** 测试夹具：书 book-001，第 2 章，偏移 340，向后翻，朗读进度 1200。 */
    private fun stateOf(speech: Long = 1200L) = SessionState(
        bookId = "book-001",
        chapterIndex = 2,
        chapterOffset = 340,
        direction = PageDirection.Forward,
        layout = layout(),
        speechProgress = speech,
    )

    /** 3 章章长表：[100, 250, 340]，序号 0 起始。 */
    private val chapterLengths = listOf(100, 250, 340)

    private fun decodedOf(outcome: DecodeOutcome): Decoded = outcome as Decoded

    private fun restoredOf(outcome: RestoreOutcome): Restored = outcome as Restored

    /** 拼一条 v1 原始串（9 字段，无朗读进度）；字段值按夹具口径写死。 */
    private fun v1Raw(bookId: String = "book-001"): String = listOf(
        "1", bookId, "2", "340", "Forward", "18.0", "Vertical", "1.8", "1",
    ).joinToString(ReadingSessionSnapshot.FIELD_SEPARATOR)

    @Test
    fun `v2 全字段编解码往返逐字段相等`() {
        // 红点：任一字段顺序错位 / 转义丢失，回环后对应字段断言会红。
        val state = stateOf()
        val raw = ReadingSessionSnapshot.encode(state)
        val outcome = ReadingSessionSnapshot.decode(raw)
        val decoded = decodedOf(outcome)
        assertEquals(state, decoded.state)
        assertEquals(ReadingSessionSnapshot.SnapshotOrigin.CurrentV2, decoded.origin)
    }

    @Test
    fun `v1 快照迁移补朗读进度默认值并标迁移留痕`() {
        // 红点：v1 未补默认朗读进度，或来源未标 MigratedFromV1，字段 / 来源断言会红。
        val outcome = ReadingSessionSnapshot.decode(v1Raw())
        val decoded = decodedOf(outcome)
        assertEquals("book-001", decoded.state.bookId)
        assertEquals(2, decoded.state.chapterIndex)
        assertEquals(340, decoded.state.chapterOffset)
        assertEquals(PageDirection.Forward, decoded.state.direction)
        assertEquals(18f, decoded.state.layout.fontSize, 0.0001f)
        assertEquals(PageOrientation.Vertical, decoded.state.layout.orientation)
        assertEquals(1.8f, decoded.state.layout.lineSpacing, 0.0001f)
        assertEquals(1, decoded.state.layout.paginationTier)
        assertEquals(ReadingSessionSnapshot.DEFAULT_SPEECH_PROGRESS, decoded.state.speechProgress)
        val origin = decoded.origin as MigratedFromV1
        assertEquals("v1 快照迁移：无朗读进度字段，补默认 0", origin.note)
    }

    @Test
    fun `v3 及以上版本整串拒收不猜字段`() {
        // 红点：v3 被当成 v2 解码或落别的态，类型断言会红。
        val raw = listOf(
            "3", "book-001", "2", "340", "Forward", "18.0", "Vertical", "1.8", "1", "1200",
        ).joinToString(ReadingSessionSnapshot.FIELD_SEPARATOR)
        val outcome = ReadingSessionSnapshot.decode(raw)
        val rejected = outcome as VersionTooNew
        assertEquals(3, rejected.version)
    }

    @Test
    fun `值含分隔符与反斜杠转义后往返相等`() {
        // 红点：转义规则漏反转义分隔符 / 反斜杠，切分错位或回环值断言会红。
        val state = stateOf().copy(bookId = "a|b\\c")
        val raw = ReadingSessionSnapshot.encode(state)
        val decoded = decodedOf(ReadingSessionSnapshot.decode(raw))
        assertEquals("a|b\\c", decoded.state.bookId)
        assertEquals(state, decoded.state)
    }

    @Test
    fun `偏移超出本章长度钳到文末并留痕`() {
        // 红点：越界偏移未钳到章长，或留痕缺失，偏移 / 备注断言会红。
        val state = stateOf().copy(chapterIndex = 2, chapterOffset = 400)
        val outcome = ReadingSessionSnapshot.restore(state, chapterLengths)
        val restored = restoredOf(outcome)
        assertEquals(340, restored.state.chapterOffset)
        assertEquals(1, restored.notes.size)
        assertEquals("字符偏移 400 超出本章长度 340，钳到章末 340", restored.notes.first())
    }

    @Test
    fun `章序号超出末章返回章不存在并给最近有效末章`() {
        // 红点：越界章号被静默落首章，或最近章算错，类型 / 序号断言会红。
        val outcome = ReadingSessionSnapshot.restore(stateOf().copy(chapterIndex = 9), chapterLengths)
        val notFound = outcome as ChapterNotFound
        assertEquals(9, notFound.chapterIndex)
        assertEquals(2, notFound.nearestValidChapter)
    }

    @Test
    fun `章序号为负返回章不存在并给最近有效首章`() {
        // 红点：负章号被当成 0 落位，类型断言会红。
        val outcome = ReadingSessionSnapshot.restore(stateOf().copy(chapterIndex = -3), chapterLengths)
        val notFound = outcome as ChapterNotFound
        assertEquals(-3, notFound.chapterIndex)
        assertEquals(0, notFound.nearestValidChapter)
    }

    @Test
    fun `空字符串与纯空白落空快照态`() {
        // 红点：空串被切出空字段继续解码，类型断言会红。
        val blank = ReadingSessionSnapshot.decode("   ")
        assertEquals(EmptySnapshot::class, blank::class)
        val empty = ReadingSessionSnapshot.decode("")
        assertEquals(EmptySnapshot::class, empty::class)
    }

    @Test
    fun `字段数不符给期望与实际条数`() {
        // 红点：v2 串少给字段被按 v1 迁移，或期望 / 实际条数记反，断言会红。
        val raw = listOf(
            "2", "book-001", "2", "340", "Forward", "18.0", "Vertical", "1.8", "1",
        ).joinToString(ReadingSessionSnapshot.FIELD_SEPARATOR)
        val outcome = ReadingSessionSnapshot.decode(raw)
        val mismatch = outcome as FieldCountMismatch
        assertEquals(ReadingSessionSnapshot.V2_FIELD_COUNT, mismatch.expected)
        assertEquals(9, mismatch.actual)
    }

    @Test
    fun `行尾残留反斜杠落转义非法态`() {
        // 红点：尾随反斜杠被吞掉继续解码，类型断言会红。
        val raw = "2|book-001|2|340|Forward|18.0|Vertical|1.8|1|1200\\"
        val outcome = ReadingSessionSnapshot.decode(raw)
        assertEquals(EscapingInvalid::class, outcome::class)
    }

    @Test
    fun `反斜杠尾随非法字符落转义非法态`() {
        // 红点：非法转义序列被放行，类型断言会红。
        val raw = "2|book-001|2|340|Forward|18.0|Vertical|1.8|1|1200\\x"
        val outcome = ReadingSessionSnapshot.decode(raw)
        assertEquals(EscapingInvalid::class, outcome::class)
    }

    @Test
    fun `书 id 为空落缺书标识态`() {
        // 红点：空书号被补默认值继续解码，类型断言会红。
        val raw = listOf(
            "2", "", "2", "340", "Forward", "18.0", "Vertical", "1.8", "1", "1200",
        ).joinToString(ReadingSessionSnapshot.FIELD_SEPARATOR)
        val outcome = ReadingSessionSnapshot.decode(raw)
        assertEquals(MissingBookId::class, outcome::class)
    }

    @Test
    fun `翻页方向三态枚举往返相等`() {
        // 红点：方向枚举名映射错位，回环方向断言会红。
        PageDirection.entries.forEach { direction ->
            val state = stateOf().copy(direction = direction)
            val decoded = decodedOf(ReadingSessionSnapshot.decode(ReadingSessionSnapshot.encode(state)))
            assertEquals(direction, decoded.state.direction)
        }
    }

    @Test
    fun `朗读进度大值往返相等`() {
        // 红点：朗读进度字段在 v2 串里错位或被截断，回环值断言会红。
        val state = stateOf(speech = 9_876_543_210L)
        val decoded = decodedOf(ReadingSessionSnapshot.decode(ReadingSessionSnapshot.encode(state)))
        assertEquals(9_876_543_210L, decoded.state.speechProgress)
    }

    @Test
    fun `同输入两次编码与解码结果一致（确定性）`() {
        // 红点：编码混入时钟 / 随机态，两次串不等，断言会红。
        val state = stateOf()
        val firstRaw = ReadingSessionSnapshot.encode(state)
        val secondRaw = ReadingSessionSnapshot.encode(state)
        assertEquals(firstRaw, secondRaw)
        assertEquals(ReadingSessionSnapshot.decode(firstRaw), ReadingSessionSnapshot.decode(secondRaw))
    }

    @Test
    fun `负偏移钳到章首并留痕`() {
        // 红点：负偏移未钳到 0，或留痕缺失，偏移 / 备注断言会红。
        val outcome = ReadingSessionSnapshot.restore(
            stateOf().copy(chapterIndex = 1, chapterOffset = -17),
            chapterLengths,
        )
        val restored = restoredOf(outcome)
        assertEquals(0, restored.state.chapterOffset)
        assertEquals(1, restored.notes.size)
        assertEquals("字符偏移为负（-17），钳到章首 0", restored.notes.first())
    }

    @Test
    fun `未知翻页方向落解码错误态`() {
        // 红点：未知方向被兜底成 Unknown，类型断言会红。
        val raw = listOf(
            "2", "book-001", "2", "340", "Sideways", "18.0", "Vertical", "1.8", "1", "1200",
        ).joinToString(ReadingSessionSnapshot.FIELD_SEPARATOR)
        val outcome = ReadingSessionSnapshot.decode(raw)
        assertEquals(DecodeError::class, outcome::class)
    }

    @Test
    fun `目录为空章不存在最近有效章取哨兵值`() {
        // 红点：空目录下最近章被假装成 0，哨兵断言会红。
        val outcome = ReadingSessionSnapshot.restore(stateOf(), emptyList())
        val notFound = outcome as ChapterNotFound
        assertEquals(ReadingSessionSnapshot.NO_VALID_CHAPTER, notFound.nearestValidChapter)
    }

    @Test
    fun `v1 迁移快照恢复后正常落位且朗读进度为默认值`() {
        // 红点：迁移态进恢复时丢了补默认的朗读进度，落位字段断言会红。
        val decoded = decodedOf(ReadingSessionSnapshot.decode(v1Raw()))
        val outcome = ReadingSessionSnapshot.restore(decoded.state, chapterLengths)
        val restored = restoredOf(outcome)
        assertEquals(2, restored.state.chapterIndex)
        assertEquals(340, restored.state.chapterOffset)
        assertEquals(ReadingSessionSnapshot.DEFAULT_SPEECH_PROGRESS, restored.state.speechProgress)
    }

    @Test
    fun `页面朝向枚举往返相等`() {
        // 红点：朝向枚举名映射错位，回环朝向断言会红。
        PageOrientation.entries.forEach { orientation ->
            val state = stateOf().copy(layout = layout().copy(orientation = orientation))
            val decoded = decodedOf(ReadingSessionSnapshot.decode(ReadingSessionSnapshot.encode(state)))
            assertEquals(orientation, decoded.state.layout.orientation)
        }
    }
}
