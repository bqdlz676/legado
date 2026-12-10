package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书籍卡封面占位与降级判定单测（纯 JVM，不拉起 Compose / Android 运行时）。
 *
 * 覆盖：缺图稳定取色、同书名重复一致、同书名换作者不变色、跨书名分布；
 * 宽 / 窄源图居中等比裁剪不拉伸；超尺寸 / 零宽 / 零高 / 负尺寸拒绝；
 * 幂等；加载中不降级；失败态带原因码；色板只取规格键；空书名拒绝；
 * 极端宽高比裁剪有界居中；合法已显示态带裁剪框；未加载态；未知卡型；
 * 空书名时作者替补种子；贴边尺寸放行；空引用回退缺图路径。
 * 样例全部为合成串，无语料种子依赖、无网络、无真实史实条目。
 */
class CoverFallbackResolverTest {

    private val resolver = CoverFallbackResolver

    private fun makeInput(
        phase: CoverPhase = CoverPhase.DECODED,
        kindKey: String = "bookshelf-book",
        title: String = "秋日琐记",
        author: String = "佚名",
        imageRef: String? = "cover://sample",
        width: Int = 600,
        height: Int = 900,
    ): CoverInput = CoverInput(
        phase = phase,
        kindKey = kindKey,
        title = title,
        author = author,
        imageRef = imageRef,
        pixelWidth = width,
        pixelHeight = height,
    )

    // ─────────────────────────── 缺图取色稳定与分布 ───────────────────────────

    @Test
    fun `missing cover resolves to fallback block with spec palette key`() {
        val state = resolver.resolve(makeInput(phase = CoverPhase.MISSING, imageRef = null))

        assertTrue(state is CoverFallbackState.FallbackBlock)
        val block = state as CoverFallbackState.FallbackBlock
        assertTrue(CoverPaletteKey.values().contains(block.paletteKey))
        assertTrue(block.seed.isNotEmpty())
    }

    @Test
    fun `same title repeated resolves to identical palette key`() {
        val first = resolver.paletteKeyFor("秋日琐记", "佚名")
        val second = resolver.paletteKeyFor("秋日琐记", "佚名")

        assertEquals(first, second)
    }

    @Test
    fun `same title keeps color when author differs`() {
        val byAuthorA = resolver.paletteKeyFor("城濮之战", "甲")
        val byAuthorB = resolver.paletteKeyFor("城濮之战", "乙")

        assertEquals(byAuthorA, byAuthorB)
    }

    @Test
    fun `different titles spread across at least two palette keys`() {
        val keys = (1..20).map { resolver.paletteKeyFor("书名$it", "作者") }.toSet()

        assertTrue(keys.size >= 2)
    }

    @Test
    fun `blank title falls back to author as stable seed`() {
        val state = resolver.resolve(
            makeInput(phase = CoverPhase.MISSING, title = "   ", author = "鲁迅", imageRef = null),
        )

        assertTrue(state is CoverFallbackState.FallbackBlock)
        assertEquals("鲁迅", (state as CoverFallbackState.FallbackBlock).seed)
    }

    // ─────────────────────────── 等比裁剪不拉伸 ───────────────────────────

    @Test
    fun `wide source center-crops width without stretching`() {
        val crop = resolver.centerCrop(800, 400, CoverAspectTier.PORTRAIT_2_3)

        assertEquals(400, crop.cropHeight)
        assertTrue(crop.cropWidth < 800)
        assertEquals(2f / 3f, crop.cropWidth.toFloat() / crop.cropHeight, 0.02f)
    }

    @Test
    fun `tall source center-crops height without stretching`() {
        val crop = resolver.centerCrop(300, 900, CoverAspectTier.LANDSCAPE_4_3)

        assertEquals(300, crop.cropWidth)
        assertTrue(crop.cropHeight < 900)
        assertEquals(4f / 3f, crop.cropWidth.toFloat() / crop.cropHeight, 0.02f)
    }

    @Test
    fun `extreme wide ratio crop stays positive and centered`() {
        val crop = resolver.centerCrop(3000, 100, CoverAspectTier.PORTRAIT_2_3)

        assertTrue(crop.cropWidth > 0)
        assertTrue(crop.cropHeight > 0)
        assertTrue(crop.cropX > 0)
        assertEquals(0, crop.cropY)
    }

    @Test
    fun `extreme tall ratio crop stays positive and centered`() {
        val crop = resolver.centerCrop(100, 3000, CoverAspectTier.LANDSCAPE_4_3)

        assertTrue(crop.cropWidth > 0)
        assertTrue(crop.cropHeight > 0)
        assertEquals(0, crop.cropX)
        assertTrue(crop.cropY > 0)
    }

    // ─────────────────────────── 尺寸 / 零尺寸拒绝闸 ───────────────────────────

    @Test
    fun `oversized cover is rejected too large`() {
        val state = resolver.resolve(makeInput(width = 2000, height = 1000))

        assertTrue(state is CoverFallbackState.RejectedTooLarge)
        val rejected = state as CoverFallbackState.RejectedTooLarge
        assertEquals(CoverFallbackResolver.MAX_COVER_EDGE_PX, rejected.maxWidthPx)
        assertEquals(CoverFallbackResolver.MAX_COVER_EDGE_PX, rejected.maxHeightPx)
    }

    @Test
    fun `zero width is rejected as zero dimension`() {
        val state = resolver.resolve(makeInput(width = 0, height = 400))

        assertTrue(state is CoverFallbackState.Failed)
        assertEquals(CoverFailureCode.ZeroDimension, (state as CoverFallbackState.Failed).code)
    }

    @Test
    fun `zero height is rejected as zero dimension`() {
        val state = resolver.resolve(makeInput(width = 400, height = 0))

        assertTrue(state is CoverFallbackState.Failed)
        assertEquals(CoverFailureCode.ZeroDimension, (state as CoverFallbackState.Failed).code)
    }

    @Test
    fun `negative dimension is rejected as zero dimension`() {
        val state = resolver.resolve(makeInput(width = -1, height = 400))

        assertTrue(state is CoverFallbackState.Failed)
        assertEquals(CoverFailureCode.ZeroDimension, (state as CoverFallbackState.Failed).code)
    }

    @Test
    fun `edge size exactly at limit is accepted`() {
        val state = resolver.resolve(
            makeInput(width = CoverFallbackResolver.MAX_COVER_EDGE_PX, height = CoverFallbackResolver.MAX_COVER_EDGE_PX),
        )

        assertTrue(state is CoverFallbackState.Shown)
    }

    @Test
    fun `within size limit rejects non positive and caps edge`() {
        assertTrue(resolver.withinSizeLimit(100, 100))
        assertTrue(!resolver.withinSizeLimit(0, 100))
        assertTrue(!resolver.withinSizeLimit(100, CoverFallbackResolver.MAX_COVER_EDGE_PX + 1))
    }

    // ─────────────────────────── 状态分流与幂等 ───────────────────────────

    @Test
    fun `resolver is idempotent for same input`() {
        val input = makeInput()

        assertEquals(resolver.resolve(input), resolver.resolve(input))
    }

    @Test
    fun `loading phase never degrades to fallback`() {
        val state = resolver.resolve(makeInput(phase = CoverPhase.LOADING, title = "", author = ""))

        assertTrue(state is CoverFallbackState.Loading)
    }

    @Test
    fun `failed phase carries failure code and reason`() {
        val state = resolver.resolve(makeInput(phase = CoverPhase.FAILED))

        assertTrue(state is CoverFallbackState.Failed)
        val failed = state as CoverFallbackState.Failed
        assertEquals(CoverFailureCode.DecodeFailure, failed.code)
        assertTrue(failed.reason.isNotEmpty())
    }

    @Test
    fun `unloaded phase returns unloaded state`() {
        val state = resolver.resolve(makeInput(phase = CoverPhase.UNLOADED))

        assertTrue(state is CoverFallbackState.Unloaded)
    }

    @Test
    fun `decoded valid cover returns shown state with crop box`() {
        val state = resolver.resolve(makeInput(width = 600, height = 900))

        assertTrue(state is CoverFallbackState.Shown)
        val shown = state as CoverFallbackState.Shown
        assertTrue(shown.crop.cropWidth > 0)
        assertTrue(shown.crop.cropHeight > 0)
        assertEquals("cover://sample", shown.imageRef)
    }

    @Test
    fun `decoded blank reference falls back through missing path`() {
        val state = resolver.resolve(makeInput(imageRef = ""))

        assertTrue(state is CoverFallbackState.FallbackBlock)
    }

    // ─────────────────────────── 边界卡型与空种子 ───────────────────────────

    @Test
    fun `unknown kind is rejected without default tier`() {
        val state = resolver.resolve(makeInput(kindKey = "not-a-real-kind"))

        assertTrue(state is CoverFallbackState.Failed)
        assertEquals(CoverFailureCode.UnknownKind, (state as CoverFallbackState.Failed).code)
    }

    @Test
    fun `blank title and author are rejected on missing cover`() {
        val state = resolver.resolve(
            makeInput(phase = CoverPhase.MISSING, title = "   ", author = "", imageRef = null),
        )

        assertTrue(state is CoverFallbackState.Failed)
        assertEquals(CoverFailureCode.EmptyTitle, (state as CoverFallbackState.Failed).code)
    }

    @Test
    fun `palette keys only map to spec token names`() {
        val allowed = setOf("TEXT_PRIMARY", "STONE_BLUE", "BRAND_GOLD", "BG_SURFACE", "BG_PAGE")

        CoverPaletteKey.values().forEach { key ->
            assertTrue(allowed.contains(key.tokenName))
        }
    }
}
