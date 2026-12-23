package io.legado.app.core.notes.ref

import io.legado.app.core.notes.model.NoteSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引用层单测：引用串编码 / 回解析、版本留存、坏格式拒绝；回解析章缺回落、
 * 越界钳回、双回落留痕、空章表兜底；重映射不错位、落删分账；自检三不违例。
 * 纯 JVM 夹具，只用 org.junit。
 */
class NoteRefTest {

    /** ① 编码再解析：版本、章序、起止下标逐项回传，引用串可往返。 */
    @Test
    fun `encode and parse round trip`() {
        val ref = NoteRef.of(chapterIndex = 3, charStart = 5, charEnd = 12)
        val restored = NoteRef.parse(ref.encode())
        assertEquals(ref, restored)
        assertEquals(3, restored?.chapterIndex)
        assertEquals(5, restored?.charStart)
        assertEquals(12, restored?.charEnd)
        assertEquals(NoteRef.CURRENT_VERSION, restored?.version)
    }

    /** ② 坏格式返回 null：前缀错、段数不足、下标非数，都不抛异常。 */
    @Test
    fun `malformed reference parses to null`() {
        assertNull(NoteRef.parse("anchor:v1:ch3:5-12"))
        assertNull(NoteRef.parse("notes:v1:ch3"))
        assertNull(NoteRef.parse("notes:v1:ch三:5-12"))
        assertNull(NoteRef.parse("notes:v1:ch3:5-十二"))
    }

    /** ③ 非当前版本号原样留存，本层不做格式迁移。 */
    @Test
    fun `parse keeps legacy version`() {
        val ref = NoteRef(version = 2, chapterIndex = 0, charStart = 0, charEnd = 1)
        assertEquals(2, NoteRef.parse(ref.encode())?.version)
    }

    /** ④ 原位命中：状态 OK，位置不动，留痕为空。 */
    @Test
    fun `resolve in place keeps position and empty trace`() {
        val ref = NoteRef.of(1, 2, 5)
        val resolved = RefResolve.resolve(ref, listOf(10, 8, 12))
        assertEquals(ResolveStatus.OK, resolved.status)
        assertFalse(resolved.fellBack)
        assertEquals(1, resolved.chapterIndex)
        assertEquals(2, resolved.charStart)
        assertEquals(5, resolved.charEnd)
        assertTrue(resolved.trace.isEmpty())
    }

    /** ⑤ 章序超出章数：回落末章，状态 CHAPTER_MISSING，留痕记回落原因。 */
    @Test
    fun `missing chapter after last falls back to last chapter`() {
        val ref = NoteRef.of(7, 0, 3)
        val resolved = RefResolve.resolve(ref, listOf(10, 8))
        assertEquals(ResolveStatus.CHAPTER_MISSING, resolved.status)
        assertEquals(1, resolved.chapterIndex)
        assertTrue(resolved.fellBack)
        assertEquals(1, resolved.trace.size)
    }

    /** ⑥ 章序为负：回落首章，不把负章序带进结果。 */
    @Test
    fun `negative chapter falls back to first chapter`() {
        val resolved = RefResolve.resolve(NoteRef.of(-2, 1, 4), listOf(9, 9))
        assertEquals(ResolveStatus.CHAPTER_MISSING, resolved.status)
        assertEquals(0, resolved.chapterIndex)
    }

    /** ⑦ 终点超章长：钳回章长，状态 OUT_OF_RANGE，留痕记钳制端点。 */
    @Test
    fun `out of range end clamps to chapter length`() {
        val resolved = RefResolve.resolve(NoteRef.of(0, 2, 20), listOf(6))
        assertEquals(ResolveStatus.OUT_OF_RANGE, resolved.status)
        assertEquals(6, resolved.charEnd)
        assertEquals(2, resolved.charStart)
        assertEquals(1, resolved.trace.size)
    }

    /** ⑧ 起点为负：钳回 0。 */
    @Test
    fun `negative start clamps to zero`() {
        val resolved = RefResolve.resolve(NoteRef.of(0, -5, 3), listOf(8))
        assertEquals(ResolveStatus.OUT_OF_RANGE, resolved.status)
        assertEquals(0, resolved.charStart)
        assertEquals(3, resolved.charEnd)
    }

    /** ⑨ 章缺叠加越界：双回落状态 FALLBACK，两条留痕各自成账。 */
    @Test
    fun `missing chapter plus out of range marks fallback`() {
        val resolved = RefResolve.resolve(NoteRef.of(9, -1, 99), listOf(5))
        assertEquals(ResolveStatus.FALLBACK, resolved.status)
        assertEquals(0, resolved.chapterIndex)
        assertEquals(0, resolved.charStart)
        assertEquals(5, resolved.charEnd)
        // 三条留痕：章缺失一条 + 起点越界钳回一条 + 终点越界钳回一条。
        assertEquals(3, resolved.trace.size)
    }

    /** ⑩ 章表为空：判章缺失，保留原引用字段，不造虚拟章长、不抛异常。 */
    @Test
    fun `empty chapter list reports missing chapter`() {
        val resolved = RefResolve.resolve(NoteRef.of(2, 1, 3), emptyList())
        assertEquals(ResolveStatus.CHAPTER_MISSING, resolved.status)
        assertEquals(2, resolved.chapterIndex)
        assertEquals(1, resolved.charStart)
    }

    /** ⑪ 重映射：旧章按表改写为新章，入参次序保留，区间下标原样携带。 */
    @Test
    fun `renumber remaps chapter and keeps order and offsets`() {
        val refs = listOf(NoteRef.of(0, 1, 2), NoteRef.of(2, 4, 6))
        val result = RefRenumber.renumber(refs, mapOf(0 to 10, 2 to 12))
        assertEquals(2, result.mapped.size)
        assertEquals(10, result.mapped[0].chapterIndex)
        assertEquals(12, result.mapped[1].chapterIndex)
        assertEquals(0, result.mapped[0].oldChapter)
        assertEquals(1, result.mapped[0].charStart)
        assertEquals(2, result.mapped[0].charEnd)
        assertTrue(result.dropped.isEmpty())
    }

    /** ⑫ 落章被删：映射值 -1 与未登记旧章都进 dropped，原样留存引用。 */
    @Test
    fun `dropped chapters land in dropped list`() {
        val refs = listOf(NoteRef.of(1, 0, 2), NoteRef.of(3, 0, 2), NoteRef.of(5, 1, 3))
        val result = RefRenumber.renumber(refs, mapOf(1 to -1, 3 to 4))
        assertEquals(1, result.mapped.size)
        assertEquals(2, result.dropped.size)
        assertEquals(5, result.dropped[1].chapterIndex)
    }

    /** ⑬ 逐条对账：改写 + 落删 = 入参条数，每条只入账一次，禁错位。 */
    @Test
    fun `accounted count matches input one to one`() {
        val refs = listOf(NoteRef.of(0, 0, 1), NoteRef.of(1, 0, 1), NoteRef.of(2, 0, 1))
        val result = RefRenumber.renumber(refs, mapOf(0 to 0, 2 to 2))
        assertEquals(refs.size, result.accounted)
        assertEquals(refs.size, result.mapped.size + result.dropped.size)
    }

    /** ⑭ 自检：合法、有序、不重叠的一批区间报告通过；贴边相接不算重叠。 */
    @Test
    fun `check passes valid ordered non overlapping spans`() {
        val spans = listOf(
            NoteSpan(0, 0, 2),
            NoteSpan(0, 2, 5),
            NoteSpan(1, 0, 3),
        )
        val report = RefCheck.check(spans, listOf(8, 6))
        assertTrue(report.ok)
        assertEquals(0, report.countOf(ViolationKind.OVERLAP))
    }

    /** ⑮ 越界：章不存在与终点超章长都记 OUT_OF_RANGE。 */
    @Test
    fun `check flags out of range spans`() {
        val spans = listOf(
            NoteSpan(9, 0, 2),
            NoteSpan(0, 0, 20),
        )
        val report = RefCheck.check(spans, listOf(8))
        assertFalse(report.ok)
        assertEquals(2, report.countOf(ViolationKind.OUT_OF_RANGE))
    }

    /** ⑯ 乱序：同章内后一件起点早于前一件，记 OUT_OF_ORDER。 */
    @Test
    fun `check flags out of order within chapter`() {
        val spans = listOf(
            NoteSpan(0, 5, 7),
            NoteSpan(0, 1, 3),
        )
        val report = RefCheck.check(spans, listOf(10))
        assertEquals(1, report.countOf(ViolationKind.OUT_OF_ORDER))
        assertFalse(report.ok)
    }

    /** ⑰ 重叠：半开区间相交记 OVERLAP；违例条目带章序与端点。 */
    @Test
    fun `check flags overlapping spans`() {
        val spans = listOf(
            NoteSpan(0, 0, 5),
            NoteSpan(0, 3, 8),
        )
        val report = RefCheck.check(spans, listOf(10))
        assertEquals(1, report.countOf(ViolationKind.OVERLAP))
        val violation = report.violations.first()
        assertEquals(0, violation.chapterIndex)
        assertEquals(3, violation.charStart)
    }
}
