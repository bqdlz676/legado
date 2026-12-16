package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * S-10 书架参数单测：纯 JVM，只用 org.junit 与 kotlin 语言层，
 * 不引用任何平台类型，不读资源（避免测试类 NoClassDefFoundError）。
 * 规格：docs/锚点/S-10-书架页.md 参数表；切片-10 第 8、9、22 行；
 * 粒子保底口径对齐 docs/立项-补条款-第二批.md 条文 1.2。
 */
class ShelfParamsTest {

    private val delta = 1e-9

    @Test
    fun `进度为0时线长记0`() {
        assertEquals(0.0, progressLineHeight(0f, 200.0), delta)
    }

    @Test
    fun `进度为负数时夹到0`() {
        assertEquals(0.0, progressLineHeight(-0.5f, 200.0), delta)
    }

    @Test
    fun `进度大于1时夹到满卡高`() {
        assertEquals(200.0, progressLineHeight(1.5f, 200.0), delta)
    }

    @Test
    fun `进度为NaN时记0不抛异常`() {
        val line = progressLineHeight(Float.NaN, 200.0)
        assertEquals(0.0, line, delta)
        assertFalse(line.isNaN())
        assertFalse(line.isInfinite())
    }

    @Test
    fun `进度0点5时线长为卡高一半`() {
        assertEquals(100.0, progressLineHeight(0.5f, 200.0), delta)
    }

    @Test
    fun `卡高非正数时线长记0`() {
        assertEquals(0.0, progressLineHeight(0.5f, -10.0), delta)
        assertEquals(0.0, progressLineHeight(0.5f, 0.0), delta)
    }

    @Test
    fun `常规档粒子取上限20粒`() {
        assertEquals(ShelfParams.PARTICLE_MAX, particleCount(2))
        assertEquals(ShelfParams.PARTICLE_MAX, particleCount(3))
    }

    @Test
    fun `降级档减半后按15保底且恒在区间内`() {
        // 上限 20 减半 = 10，低于切片下限 15，必须按 15 保底（条文 1.2 阶梯不击穿下限）
        assertEquals(ShelfParams.PARTICLE_MIN, particleCount(1))
        assertEquals(ShelfParams.PARTICLE_MIN, particleCount(0))
        for (level in -2..4) {
            val count = particleCount(level)
            assertTrue("粒子数 $count 越出 15-20 区间", count in ShelfParams.PARTICLE_MIN..ShelfParams.PARTICLE_MAX)
        }
    }

    @Test
    fun `倾角恒为5点0度`() {
        assertEquals(5.0, cardTiltDegrees(), delta)
        assertEquals(ShelfParams.CARD_TILT_DEGREES, cardTiltDegrees(), delta)
    }

    @Test
    fun `书名作者进度竖线颜色分别取token单源`() {
        assertEquals(ComponentPalette.TEXT_PRIMARY, ShelfParams.titleColor)
        // 裁定 §二.2、切片-25:19：作者行石青 STONE_BLUE（与 ShelfTokens.stoneBlue 同源）。
        assertEquals(ComponentPalette.STONE_BLUE, ShelfParams.authorColor)
        // 裁定 §二.3：进度字云灰 TEXT_TERTIARY；古铜只留在读强调态。
        assertEquals(ComponentPalette.TEXT_TERTIARY, ShelfParams.progressColor)
        assertEquals(ComponentPalette.TEXT_ACCENT, ShelfParams.progressLineColor)
    }

    @Test
    fun `作者色源码守卫只引石青单源不回退云灰`() {
        // 静态护栏：authorColor getter 声明行必须转发 ComponentPalette.STONE_BLUE，
        // 不得再挂 TEXT_TERTIARY；防止后续改动把作者行色回退成云灰（SHELFGETTER 收口项）。
        val authorLine = File(sourceRoot, paramsPath).readText().lines()
            .first { it.trimStart().startsWith("val authorColor") }
        assertTrue("authorColor 必须引用石青 STONE_BLUE", authorLine.contains("STONE_BLUE"))
        assertFalse("authorColor 不得回退云灰 TEXT_TERTIARY", authorLine.contains("TEXT_TERTIARY"))
    }

    @Test
    fun `阴影色金RGB派生自BRAND_GOLD透明度0点3`() {
        val goldRgb = ComponentPalette.BRAND_GOLD and 0xFFFFFFL
        val shadowRgb = ShelfParams.shadowColor and 0xFFFFFFL
        assertEquals(goldRgb, shadowRgb)
        // 0.3 × 255 ≈ 76.5，四舍五入 alpha = 77（0x4D），与冻结暖金辉光 token 一致
        assertEquals(77, (ShelfParams.shadowColor ushr 24).toInt())
        assertEquals(ComponentPalette.COLOR_GLOW, ShelfParams.shadowColor)
    }

    @Test
    fun `常量与锚点卡参数表逐一吻合`() {
        assertEquals(22.0, ShelfParams.TITLE_FONT_SIZE_SP, delta)
        assertTrue(ShelfParams.TITLE_BOLD)
        assertEquals(11.0, ShelfParams.AUTHOR_FONT_SIZE_SP, delta)
        // 裁定 §二.3：进度字 11sp（旧 10sp 档已废）。
        assertEquals(11.0, ShelfParams.PROGRESS_FONT_SIZE_SP, delta)
        assertEquals(2.0, ShelfParams.PROGRESS_LINE_WIDTH_DP, delta) // 书架卡片竖线 2dp（切片-25:19）；阅读页 1dp 是另一根线
        assertEquals(5.0, ShelfParams.CARD_TILT_DEGREES, delta)
        assertEquals(15, ShelfParams.PARTICLE_MIN)
        assertEquals(20, ShelfParams.PARTICLE_MAX)
        assertEquals(12.0, ShelfParams.SHADOW_BLUR_DP, delta)
        assertEquals(0.3, ShelfParams.SHADOW_ALPHA, delta)
    }

    @Test
    fun `书名按列数切档两列22三列18`() {
        // 裁定 §二.1：2 列 22sp、3 列 18sp。
        assertEquals(22.0, bookTitleSp(2), delta)
        assertEquals(18.0, bookTitleSp(3), delta)
    }

    @Test
    fun `书名列数边界兜底取最近档不返零不崩溃`() {
        // 1 列按最近大档取 22sp；4 列及以上按最近小档取 18sp；非正数列数兜底两列档。
        assertEquals(22.0, bookTitleSp(1), delta)
        assertEquals(18.0, bookTitleSp(4), delta)
        assertEquals(18.0, bookTitleSp(99), delta)
        assertEquals(22.0, bookTitleSp(0), delta)
        assertEquals(22.0, bookTitleSp(-3), delta)
        for (columns in intArrayOf(1, 2, 3, 4, 0, -5)) {
            val sp = bookTitleSp(columns)
            assertTrue("书名档位 $sp 非正", sp > 0.0)
            assertFalse(sp.isNaN())
            assertFalse(sp.isInfinite())
        }
    }

    /** 源码根目录：单测在 app 模块目录或仓库根目录启动都能定位到 main 源码（与相邻守卫测试同口径）。 */
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        const val paramsPath = "io/legado/app/ui/components/ShelfParams.kt"
    }
}
