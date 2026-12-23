package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 阅读进度百分比唯一格式化来源单测（纯 JVM，不碰 Compose / View）。
 *
 * 锁两类口径：
 *  - 数值口径：NaN 归 0、越界夹回 0..100、四舍五入；0% / 100% / 中间值 / 越界 / NaN 全覆盖；
 *  - 双模板一致：同一进度下可见文本 `nn%` 与读屏文本 `已读 nn%` 抽出的整数百分比必须相等，
 *    不允许可见念「43%」、读屏念「已读 42%」这类分叉。
 *
 * 断言口径：装配规则稳定后逐字钉死；产品若改措辞，先改 [InkProgressFormat] 再同步本测。
 */
class InkProgressFormatTest {

    /** 从可见 `nn%` 文案取整数百分比。 */
    private fun visiblePercent(text: String): Int = text.removeSuffix("%").toInt()

    /** 从读屏 `已读 nn%` 文案取整数百分比。 */
    private fun a11yPercent(text: String): Int =
        text.removePrefix("已读 ").removeSuffix("%").toInt()

    // ────────────────────────── 边界值 ──────────────────────────

    @Test
    fun `零进度出 0pct 双模板一致`() {
        assertEquals(0, InkProgressFormat.percentOf(0f))
        assertEquals("0%", InkProgressFormat.visibleLabel(0f))
        assertEquals("已读 0%", InkProgressFormat.a11yDescription(0f))
    }

    @Test
    fun `满进度出 100pct 双模板一致`() {
        assertEquals(100, InkProgressFormat.percentOf(1f))
        assertEquals("100%", InkProgressFormat.visibleLabel(1f))
        assertEquals("已读 100%", InkProgressFormat.a11yDescription(1f))
    }

    @Test
    fun `中间值四舍五入双模板一致`() {
        assertEquals(42, InkProgressFormat.percentOf(0.42f))
        assertEquals("42%", InkProgressFormat.visibleLabel(0.42f))
        assertEquals("已读 42%", InkProgressFormat.a11yDescription(0.42f))
    }

    // ────────────────────────── 越界与 NaN ──────────────────────────

    @Test
    fun `大于 1 的进度夹到 100pct`() {
        assertEquals(100, InkProgressFormat.percentOf(1.7f))
        assertEquals("100%", InkProgressFormat.visibleLabel(1.7f))
        assertEquals("已读 100%", InkProgressFormat.a11yDescription(1.7f))
    }

    @Test
    fun `小于 0 的进度夹到 0pct`() {
        assertEquals(0, InkProgressFormat.percentOf(-0.3f))
        assertEquals("0%", InkProgressFormat.visibleLabel(-0.3f))
        assertEquals("已读 0%", InkProgressFormat.a11yDescription(-0.3f))
    }

    @Test
    fun `NaN 归 0 不出 NaN 文案`() {
        // NaN 不是合法进度：归 0%，不能出「NaN%」或「已读 NaN%」。
        assertEquals(0, InkProgressFormat.percentOf(Float.NaN))
        assertEquals("0%", InkProgressFormat.visibleLabel(Float.NaN))
        assertEquals("已读 0%", InkProgressFormat.a11yDescription(Float.NaN))
    }

    @Test
    fun `无穷进度按端点夹取`() {
        assertEquals(100, InkProgressFormat.percentOf(Float.POSITIVE_INFINITY))
        assertEquals(0, InkProgressFormat.percentOf(Float.NEGATIVE_INFINITY))
    }

    // ────────────────────────── 双模板数值一致性 ──────────────────────────

    @Test
    fun `同一进度可见与读屏整数百分比相等`() {
        val matrix = listOf(
            0f, 0.1f, 0.25f, 0.339f, 0.42f, 0.5f, 0.75f, 0.99f, 1f,
            1.7f, -0.3f, Float.NaN,
        )
        matrix.forEach { progress ->
            val visible = InkProgressFormat.visibleLabel(progress)
            val a11y = InkProgressFormat.a11yDescription(progress)
            assertEquals(
                "进度 $progress 可见与读屏百分比分叉",
                visiblePercent(visible),
                a11yPercent(a11y),
            )
        }
    }

    @Test
    fun `四舍五入进位而非截断`() {
        // 0.339 × 100 ≈ 33.9：截断得 33，四舍五入得 34；锁四舍五入口径。
        assertEquals(34, InkProgressFormat.percentOf(0.339f))
        assertEquals("34%", InkProgressFormat.visibleLabel(0.339f))
        assertEquals("已读 34%", InkProgressFormat.a11yDescription(0.339f))
    }

    // ────────────────────────── 既有 Int 标签入口回源 ──────────────────────────

    @Test
    fun `ChromeCore 整数百分比标签回源同一格式化入口`() {
        // InkChromeCore.progressLabel 入参已是 0..100 整数百分比，仅做模板包装，数值不许分叉。
        assertEquals("0%", InkChromeCore.progressLabel(-5))
        assertEquals("100%", InkChromeCore.progressLabel(130))
        assertEquals("42%", InkChromeCore.progressLabel(42))
    }
}
