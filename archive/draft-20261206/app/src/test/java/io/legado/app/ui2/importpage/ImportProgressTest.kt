package io.legado.app.ui2.importpage

import io.legado.app.ui2.importpage.state.ImportProgressModel
import org.junit.Assert.assertEquals
import org.junit.Test

/** 进度步进、归一百分比夹取与剩余时长估算的边界兜底。 */
class ImportProgressTest {

    @Test
    fun `fresh model percent is zero`() {
        assertEquals(0f, ImportProgressModel().percent(), 0f)
    }

    @Test
    fun `half step yields half percent`() {
        val model = ImportProgressModel()
        model.step(current = 5, total = 10)
        assertEquals(0.5f, model.percent(), 0f)
    }

    @Test
    fun `overfull current clamps percent to one`() {
        val model = ImportProgressModel()
        model.step(current = 12, total = 10)
        assertEquals(1f, model.percent(), 0f)
    }

    @Test
    fun `negative current clamps percent to zero`() {
        val model = ImportProgressModel()
        model.step(current = -3, total = 10)
        assertEquals(0f, model.percent(), 0f)
    }

    @Test
    fun `zero total percent is zero`() {
        val model = ImportProgressModel()
        model.step(current = 5, total = 0)
        assertEquals(0f, model.percent(), 0f)
    }

    @Test
    fun `eta is zero when all done`() {
        val model = ImportProgressModel()
        model.step(current = 10, total = 10)
        assertEquals(0, model.etaSeconds(500L))
    }

    @Test
    fun `eta with negative average returns zero`() {
        val model = ImportProgressModel()
        model.step(current = 2, total = 10)
        assertEquals(0, model.etaSeconds(-100L))
    }

    @Test
    fun `eta positive average computes remaining seconds`() {
        val model = ImportProgressModel()
        model.step(current = 2, total = 10)
        // 剩 8 条 × 500ms = 4000ms = 4s
        assertEquals(4, model.etaSeconds(500L))
    }

    @Test
    fun `eta with overfull remaining returns zero`() {
        val model = ImportProgressModel()
        model.step(current = 12, total = 10)
        assertEquals(0, model.etaSeconds(500L))
    }

    @Test
    fun `step clamps negative total to zero`() {
        val model = ImportProgressModel()
        model.step(current = 1, total = -5)
        assertEquals(0, model.totalCount)
        assertEquals(0f, model.percent(), 0f)
    }

    @Test
    fun `done and total read back after step`() {
        val model = ImportProgressModel()
        model.step(current = 7, total = 20)
        assertEquals(7, model.done)
        assertEquals(20, model.totalCount)
    }

    @Test
    fun `eta never negative on large average`() {
        val model = ImportProgressModel()
        model.step(current = 0, total = 3)
        val eta = model.etaSeconds(Long.MAX_VALUE)
        assertEquals(true, eta >= 0)
    }

    @Test
    fun `zero total eta returns zero`() {
        val model = ImportProgressModel()
        model.step(current = 0, total = 0)
        assertEquals(0, model.etaSeconds(1000L))
    }
}
