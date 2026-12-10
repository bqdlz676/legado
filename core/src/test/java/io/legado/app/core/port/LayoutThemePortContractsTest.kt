package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 三端口契约与假实现单测（纯 JVM，零平台包依赖）。
 *
 * 本组钉契约语义与内存假实现的确定性推演口径，不锁生产实现；每条用例对应一个端口判据。
 * 断言均可失败：取值逐字段核对，分型按分支成员比对，不断言恒真。
 */
class LayoutThemePortContractsTest {

    // ---- InsetsPort ----

    private fun snapshot(
        left: Int = 0,
        top: Int = 0,
        right: Int = 0,
        bottom: Int = 0,
        keyboard: Int = 0,
        bars: SystemBars = SystemBars.VISIBLE,
        orientation: Orientation = Orientation.PORTRAIT,
        width: Int = 1080,
        height: Int = 1920,
    ) = InsetsSnapshot(left, top, right, bottom, keyboard, bars, orientation, width, height)

    @Test
    fun `all zero insets resolves to valid snapshot with zero edges`() {
        val port = FixedInsets(snapshot())
        val outcome = port.currentSnapshot()

        assertEquals(true, outcome is InsetsOutcome.Valid)
        val snap = (outcome as InsetsOutcome.Valid).snapshot
        assertEquals(0, snap.leftPx)
        assertEquals(0, snap.topPx)
        assertEquals(0, snap.rightPx)
        assertEquals(0, snap.bottomPx)
        assertEquals(0, snap.keyboardHeightPx)
    }

    @Test
    fun `keyboard taller than screen height is classified as keyboard exceeds screen`() {
        val port = FixedInsets(snapshot(keyboard = 2000, height = 1920))
        val outcome = port.currentSnapshot()

        assertEquals(true, outcome is InsetsOutcome.KeyboardExceedsScreen)
        val hit = outcome as InsetsOutcome.KeyboardExceedsScreen
        assertEquals(2000, hit.keyboardHeightPx)
        assertEquals(1920, hit.screenHeightPx)
    }

    @Test
    fun `negative edge inset is rejected as invalid with raw snapshot retained`() {
        val port = FixedInsets(snapshot(left = -1))
        val outcome = port.currentSnapshot()

        assertEquals(true, outcome is InsetsOutcome.Invalid)
        val hit = outcome as InsetsOutcome.Invalid
        assertNotNull(hit.raw)
        assertEquals(-1, hit.raw!!.leftPx)
    }

    @Test
    fun `orientation switch notifies subscribers with the new snapshot`() {
        val port = FixedInsets(snapshot())
        val received = mutableListOf<Orientation>()
        port.observeSnapshot { received += it.orientation }

        port.setOrientation(Orientation.LANDSCAPE)

        assertEquals(listOf(Orientation.LANDSCAPE), received)
    }

    @Test
    fun `cancelled subscription stops receiving updates and drops from subscriber count`() {
        val port = FixedInsets(snapshot())
        val received = mutableListOf<Orientation>()
        val handle = port.observeSnapshot { received += it.orientation }
        assertEquals(1, port.subscriberCount())

        port.cancelSubscription(handle)
        assertEquals(0, port.subscriberCount())
        port.setOrientation(Orientation.LANDSCAPE)

        assertEquals(0, received.size)
    }

    // ---- ThemeTokenPort ----

    @Test
    fun `resolved color token carries packed argb from spec palette`() {
        val port = StaticThemeTokens()
        val outcome = port.resolve("color.text.primary")

        assertEquals(true, outcome is ThemeTokenOutcome.Resolved)
        val hit = outcome as ThemeTokenOutcome.Resolved
        assertEquals(ThemeTokenValue.ColorToken(0xFF1A1410L.toInt()), hit.value)
    }

    @Test
    fun `resolved size line radius and blur tokens carry spec numeric values`() {
        val port = StaticThemeTokens()

        assertEquals(
            ThemeTokenValue.FontSizeToken(18.0),
            (port.resolve("font.size.body") as ThemeTokenOutcome.Resolved).value,
        )
        assertEquals(
            ThemeTokenValue.LineHeightRatioToken(1.8),
            (port.resolve("line.height.body") as ThemeTokenOutcome.Resolved).value,
        )
        assertEquals(
            ThemeTokenValue.RadiusToken(16.0),
            (port.resolve("radius.card") as ThemeTokenOutcome.Resolved).value,
        )
        assertEquals(
            ThemeTokenValue.BlurRadiusToken(8.0),
            (port.resolve("blur.glass") as ThemeTokenOutcome.Resolved).value,
        )
    }

    @Test
    fun `unknown token is rejected and recorded in rejection log`() {
        val port = StaticThemeTokens()
        val outcome = port.resolve("color.not-in-palette")

        assertEquals(true, outcome is ThemeTokenOutcome.UnknownToken)
        val hit = outcome as ThemeTokenOutcome.UnknownToken
        assertEquals("color.not-in-palette", hit.rawName)
        assertEquals(listOf("color.not-in-palette"), port.rejectedNames())
    }

    @Test
    fun `token name match is case sensitive and uppercase spelling is rejected`() {
        val port = StaticThemeTokens()

        val upper = port.resolve("COLOR.TEXT.PRIMARY")
        assertEquals(true, upper is ThemeTokenOutcome.UnknownToken)

        val exact = port.resolve("color.text.primary")
        assertEquals(true, exact is ThemeTokenOutcome.Resolved)
    }

    @Test
    fun `batch resolve partitions resolved and unknown entries and empty batch is rejected`() {
        val port = StaticThemeTokens()
        val mixed = port.resolveAll(listOf("font.size.body", "bogus.token"))

        assertEquals(true, mixed is ThemeTokenBatchOutcome.BatchResolved)
        val hit = mixed as ThemeTokenBatchOutcome.BatchResolved
        assertEquals(1, hit.resolved.size)
        assertEquals(1, hit.unknown.size)

        val empty = port.resolveAll(emptyList())
        assertEquals(true, empty is ThemeTokenBatchOutcome.BatchEmpty)
    }

    // ---- ImageDecodePort ----

    private fun decodeRequest(
        ref: String,
        width: Int = 300,
        height: Int = 400,
        attempt: Int = 1,
    ) = ImageDecodeRequest(ref, ByteArray(8), width, height, SampleTier.HALF, attempt)

    @Test
    fun `decoded image reports target dimensions pixel count and applied sample tier`() {
        val decoder = ScriptedImageDecoder()
        val outcome = decoder.decode(decodeRequest("ok:cover"))

        assertEquals(true, outcome is ImageDecodeOutcome.Decoded)
        val hit = outcome as ImageDecodeOutcome.Decoded
        assertEquals(300, hit.image.width)
        assertEquals(400, hit.image.height)
        assertEquals(120_000L, hit.image.pixelCount)
        assertEquals(SampleTier.HALF, hit.image.sampleApplied)
    }

    @Test
    fun `corrupt bytes are classified as corrupt without guessing a bitmap`() {
        val decoder = ScriptedImageDecoder()
        val outcome = decoder.decode(decodeRequest("corrupt:cover"))

        assertEquals(true, outcome is ImageDecodeOutcome.Corrupt)
        assertEquals("corrupt:cover", (outcome as ImageDecodeOutcome.Corrupt).sourceRef)
    }

    @Test
    fun `oversize image hits too large branch with recorded side and pixel limit`() {
        val decoder = ScriptedImageDecoder()
        val outcome = decoder.decode(decodeRequest("oversize:cover"))

        assertEquals(true, outcome is ImageDecodeOutcome.TooLarge)
        val hit = outcome as ImageDecodeOutcome.TooLarge
        assertEquals(100_000, hit.sourceWidth)
        assertEquals(100_000, hit.sourceHeight)
        assertEquals(100_000L * 100_000L, hit.pixelLimit)
    }

    @Test
    fun `foreign format is classified as unsupported without defaulting to another format`() {
        val decoder = ScriptedImageDecoder()
        val outcome = decoder.decode(decodeRequest("unsupported:cover"))

        assertEquals(true, outcome is ImageDecodeOutcome.UnsupportedFormat)
        assertEquals("unsupported:cover", (outcome as ImageDecodeOutcome.UnsupportedFormat).sourceRef)
    }

    @Test
    fun `zero target dimension is invalid target and does not fall back to source size`() {
        val decoder = ScriptedImageDecoder()
        val outcome = decoder.decode(decodeRequest("ok:cover", width = 0, height = 400))

        assertEquals(true, outcome is ImageDecodeOutcome.InvalidTarget)
        val hit = outcome as ImageDecodeOutcome.InvalidTarget
        assertEquals(0, hit.targetWidth)
        assertEquals(400, hit.targetHeight)
    }

    @Test
    fun `retry attempts are logged and failure outcome carries the attempt number`() {
        val decoder = ScriptedImageDecoder()
        val first = decoder.decode(decodeRequest("corrupt:cover", attempt = 1))
        val second = decoder.decode(decodeRequest("corrupt:cover", attempt = 2))

        assertEquals(true, first is ImageDecodeOutcome.Corrupt)
        assertEquals(true, second is ImageDecodeOutcome.Corrupt)
        assertEquals(1, (first as ImageDecodeOutcome.Corrupt).attempt)
        assertEquals(2, (second as ImageDecodeOutcome.Corrupt).attempt)
        assertEquals(listOf("corrupt:cover" to 1, "corrupt:cover" to 2), decoder.attemptLog())
    }

    @Test
    fun `supported formats registry lists jpeg png and webp`() {
        val decoder = ScriptedImageDecoder()

        assertEquals(listOf("jpeg", "png", "webp"), decoder.supportedFormats())
    }
}
