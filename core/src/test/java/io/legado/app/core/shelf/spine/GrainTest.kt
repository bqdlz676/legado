package io.legado.app.core.shelf.spine

import io.legado.app.core.shelf.spine.grain.SpineGrainBook
import io.legado.app.core.shelf.spine.grain.SpineGrainCalculator
import io.legado.app.core.shelf.spine.grain.SpineGrainConstants
import io.legado.app.core.shelf.spine.grain.SpineGrainResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpineGrainCalculator] 纹理颗粒单测（纯 JVM，只用 org.junit，不引 Android / ui / 系统钟类型）。
 *
 * 断言回源生产件 KDoc 口径：时间戳负值闸、书龄越界钳 0、年龄分量饱和、分类归并去重、
 * 强度 0..1 钳制、非法书批量剔除、确定性；每条用例标注「改坏哪条规则会让它红」。浮点带容差 1e-6。
 */
class GrainTest {

    private fun book(
        id: String,
        addedTimeMs: Long,
        nowMs: Long = 100_000L,
        category: String = "诗词",
    ) = SpineGrainBook(id = id, addedTimeMs = addedTimeMs, nowMs = nowMs, category = category)

    private fun computed(result: SpineGrainResult) = result as SpineGrainResult.Computed

    @Test
    fun `negative added time goes to insufficient data branch`() {
        // 红点：负时间戳被钳成 0 静默兜底，分支断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = -1L))
        assertTrue(result is SpineGrainResult.InsufficientData)
    }

    @Test
    fun `negative now timestamp goes to insufficient data branch`() {
        // 红点：负 nowMs 被兜底成 0 钟点，分支断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = 0L, nowMs = -5L))
        assertTrue(result is SpineGrainResult.InsufficientData)
    }

    @Test
    fun `brand new book has zero age component`() {
        // 红点：新书龄被算成正年龄分量，分量断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = 100_000L, nowMs = 100_000L))
        val value = computed(result).value
        assertEquals(0L, value.ageMs)
        assertEquals(0f, value.ageComponent, 1e-6f)
    }

    @Test
    fun `full age book saturates age component to one`() {
        // 红点：满档书龄未饱和，年龄分量断言会红。
        val result = SpineGrainCalculator.compute(
            book("a", addedTimeMs = 0L, nowMs = SpineGrainConstants.REF_AGE_MS),
        )
        val value = computed(result).value
        assertEquals(1f, value.ageComponent, 1e-6f)
        assertTrue(value.intensity >= SpineGrainConstants.AGE_WEIGHT)
    }

    @Test
    fun `age beyond full reference also clamps age component to one`() {
        // 红点：超龄书龄分量突破 1，钳制断言会红。
        val result = SpineGrainCalculator.compute(
            book("a", addedTimeMs = 0L, nowMs = SpineGrainConstants.REF_AGE_MS * 4L),
        )
        assertEquals(1f, computed(result).value.ageComponent, 1e-6f)
    }

    @Test
    fun `future added time clamps negative age to zero`() {
        // 红点：入库晚于当前时间留下负龄，ageMs / 分量断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = 200_000L, nowMs = 100_000L))
        val value = computed(result).value
        assertEquals(0L, value.ageMs)
        assertEquals(0f, value.ageComponent, 1e-6f)
    }

    @Test
    fun `blank category falls back to default category key`() {
        // 红点：空白分类留空串进散列，归并键断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = 0L, category = "   "))
        assertEquals(SpineGrainConstants.DEFAULT_CATEGORY, computed(result).value.category)
    }

    @Test
    fun `category text is trimmed before dedup grouping`() {
        // 红点：分类未折叠空白，同类被拆成两个键，归并键断言会红。
        val result = SpineGrainCalculator.compute(book("a", addedTimeMs = 0L, category = "  诗词 "))
        assertEquals("诗词", computed(result).value.category)
    }

    @Test
    fun `same category books share identical category component`() {
        // 红点：同类书散列到不同分量，去重断言会红。
        val first = computed(SpineGrainCalculator.compute(book("a", 0L, category = "史传"))).value
        val second = computed(SpineGrainCalculator.compute(book("b", 50_000L, category = "史传"))).value
        assertEquals(first.categoryComponent, second.categoryComponent, 1e-6f)
        assertTrue(first.deduplicated)
    }

    @Test
    fun `intensity always stays within zero one closed interval`() {
        // 红点：加权合成越界未钳制，区间断言会红。
        val inputs = listOf(
            book("a", 0L, category = "诗词"),
            book("b", SpineGrainConstants.REF_AGE_MS, category = "史传"),
            book("c", 0L, category = "子部"),
        )
        val report = SpineGrainCalculator.computeAll(inputs)
        report.entries.forEach { value ->
            assertTrue(value.intensity >= 0f)
            assertTrue(value.intensity <= 1f)
        }
    }

    @Test
    fun `computeAll drops invalid books and keeps valid entries in order`() {
        // 红点：非法书半成品强度混入报告，长度 / 次序断言会红。
        val inputs = listOf(
            book("a", 100_000L, category = "诗词"),
            book("b", -1L, category = "史传"),
            book("c", 50_000L, category = "子部"),
        )
        val report = SpineGrainCalculator.computeAll(inputs)
        assertEquals(2, report.entries.size)
        assertEquals("a", report.entries[0].id)
        assertEquals("c", report.entries[1].id)
    }

    @Test
    fun `category profile holds one key per distinct category`() {
        // 红点：去重基准表重复记键或漏键，键数断言会红。
        val inputs = listOf(
            book("a", 0L, category = "诗词"),
            book("b", 0L, category = "诗词"),
            book("c", 0L, category = "史传"),
        )
        val report = SpineGrainCalculator.computeAll(inputs)
        assertEquals(2, report.categoryProfile.size)
        assertTrue(report.categoryProfile.containsKey("诗词"))
        assertTrue(report.categoryProfile.containsKey("史传"))
    }

    @Test
    fun `same input twice yields identical grain result deterministically`() {
        // 红点：强度混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = book("a", 30_000L, nowMs = 100_000L, category = "集部")
        assertEquals(SpineGrainCalculator.compute(input), SpineGrainCalculator.compute(input))
    }
}
