package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 章内页码 / 进度 / 剩余时长纯计算单测（H03、H02 时长段）。
 */
class InkPageProgressCoreTest {

    @Test
    fun `剩余字数按当前页之后求和空清单与越界回落零`() {
        assertEquals(0, InkPageProgressCore.remainingChars(emptyList(), 0))
        assertEquals(0, InkPageProgressCore.remainingChars(listOf(100), 0))
        assertEquals(300, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 0))
        assertEquals(180, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 1))
        assertEquals(0, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 5))
    }

    @Test
    fun `剩余分钟向上取整无剩余落零`() {
        assertEquals(0, InkPageProgressCore.remainMinutes(0))
        assertEquals(0, InkPageProgressCore.remainMinutes(-10))
        assertEquals(1, InkPageProgressCore.remainMinutes(1))
        assertEquals(1, InkPageProgressCore.remainMinutes(399))
        // 向上取整口径同 core ProgressAnnouncer.kt:77 `(n + speed - 1) / speed`：
        // 整分钟边界不再多加一分钟，400 字 / 400 字每分 = 1 分钟；401 字才进 2 分钟。
        assertEquals(1, InkPageProgressCore.remainMinutes(400))
        assertEquals(2, InkPageProgressCore.remainMinutes(401))
    }

    @Test
    fun `章内进度百分比无章单页多页首末`() {
        assertEquals(0, InkPageProgressCore.percent(0, 0))
        assertEquals(100, InkPageProgressCore.percent(0, 1))
        assertEquals(0, InkPageProgressCore.percent(0, 4))
        assertEquals(100, InkPageProgressCore.percent(3, 4))
        assertEquals(33, InkPageProgressCore.percent(1, 4))
        assertEquals(100, InkPageProgressCore.percent(9, 4))
    }

    @Test
    fun `1 基页码夹取`() {
        assertEquals(0, InkPageProgressCore.pageNumber1(0, 0))
        assertEquals(1, InkPageProgressCore.pageNumber1(0, 5))
        assertEquals(5, InkPageProgressCore.pageNumber1(4, 5))
        assertEquals(5, InkPageProgressCore.pageNumber1(9, 5))
    }

    // ────────────────────────── Float / Int 双路径同值矩阵 ──────────────────────────

    @Test
    fun `Float 与 Int 双进度路径同值同文案`() {
        // 同一进度分数下：
        //  - Float 直路径：[InkProgressFormat.percentOf] → [InkProgressFormat.visibleLabel]；
        //  - Int 页序路径：[InkPageProgressCore.percent] → [InkChromeCore.progressLabel]。
        // 两条路径必须出同一个整数百分比与同一个 `nn%` 文案，不许一边截断一边四舍五入。
        // 三元组：(进度分数, 0 基页序, 总页数)；Int 路径分数 = 页序 / (总页 - 1)。
        val matrix = listOf(
            Triple(0f, 0, 4),
            Triple(0.339f, 339, 1001),
            Triple(0.42f, 21, 51),
            Triple(0.5f, 1, 3),
            Triple(1f, 3, 4),
        )
        matrix.forEach { (progress, index, total) ->
            val floatPercent = InkProgressFormat.percentOf(progress)
            val intPercent = InkPageProgressCore.percent(index, total)
            assertEquals("进度 $progress 两条路径整数值分叉", floatPercent, intPercent)
            assertEquals(
                "进度 $progress 两条路径文案分叉",
                InkProgressFormat.visibleLabel(progress),
                InkChromeCore.progressLabel(intPercent),
            )
        }
    }

    @Test
    fun `0点5 进位两条路径都归 50`() {
        // 0.5 × 100 = 50.0：四舍五入边界点，锁两条路径都出 50，不出 49。
        assertEquals(50, InkProgressFormat.percentOf(0.5f))
        assertEquals(50, InkPageProgressCore.percent(1, 3))
        assertEquals("50%", InkChromeCore.progressLabel(50))
    }
}
