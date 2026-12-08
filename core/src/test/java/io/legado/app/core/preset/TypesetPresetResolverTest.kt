package io.legado.app.core.preset

import io.legado.app.core.preset.TypesetPresetResolver.Background
import io.legado.app.core.preset.TypesetPresetResolver.PresetDecision
import io.legado.app.core.preset.TypesetPresetResolver.PresetLayer
import io.legado.app.core.preset.TypesetPresetResolver.ResolvedTypeset
import io.legado.app.core.preset.TypesetPresetResolver.TypesetLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TypesetPresetResolver] 四层叠合纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：四层顺序 DEFAULT → DEVICE → USER → BOOK，上层非空覆盖下层，
 * `null` 不覆盖；每个参数带来源层与被覆盖次数；一致性收束（行距 ≥ 字号×1.0、段距 ≥0、
 * 页边距 ≥0 且左右合计 ≤ 最小可用宽 60%）；边界态：无参数 / 字号非法 / 设备档非法 /
 * 背景缺失兜底；同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TypesetPresetResolverTest {

    /** 空白层快照：所有字段 `null`，表示此层不覆盖任何参数。 */
    private fun emptyLayer(): TypesetLayer = TypesetLayer()

    /** 取叠合成功态的参数树；非 Resolved 态直接断言红。 */
    private fun resolvedOf(decision: PresetDecision): ResolvedTypeset {
        assertEquals(true, decision is PresetDecision.Resolved, "应落 Resolved 态，实际：$decision")
        return (decision as PresetDecision.Resolved).resolved
    }

    /**
     * 仅默认层给值：最终参数来源 DEFAULT，被覆盖次数 0。
     * 改坏哪条：叠合取错层（把默认值当成用户值）会让来源层断言红。
     */
    @Test
    fun defaultLayerOnly_sourceIsDefault() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, fontFamily = "Noto Serif SC", background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.DEFAULT, resolved.fontSize.source)
        assertEquals(0, resolved.fontSize.overriddenCount)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(18.0, fontSize, 1e-9)
        assertEquals(PresetLayer.DEFAULT, resolved.fontFamily.source)
    }

    /**
     * 设备档覆盖默认层：字号取 DEVICE 值，来源 DEVICE，被覆盖次数 1。
     * 改坏哪条：设备层未参与叠合或被默认层反压，会让来源 / 数值断言红。
     */
    @Test
    fun deviceLayerOverridesDefault() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, background = Background.PAPER),
            deviceTierId = "MID",
            deviceLayer = TypesetLayer(fontSize = 16.0),
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.DEVICE, resolved.fontSize.source)
        assertEquals(1, resolved.fontSize.overriddenCount)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(16.0, fontSize, 1e-9)
    }

    /**
     * 用户全局覆盖设备档：字号取 USER 值，来源 USER，被覆盖次数 2（默认 + 设备）。
     * 改坏哪条：用户层未压过设备层，会让来源 USER 与计数 2 断言红。
     */
    @Test
    fun userLayerOverridesDevice() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, background = Background.PAPER),
            deviceTierId = "HIGH",
            deviceLayer = TypesetLayer(fontSize = 16.0),
            userLayer = TypesetLayer(fontSize = 20.0),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.USER, resolved.fontSize.source)
        assertEquals(2, resolved.fontSize.overriddenCount)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(20.0, fontSize, 1e-9)
    }

    /**
     * 单书覆盖用户全局：字号取 BOOK 值，来源 BOOK，被覆盖次数 3。
     * 改坏哪条：单书层优先级低于用户层，会让来源 BOOK 与计数 3 断言红。
     */
    @Test
    fun bookLayerOverridesUser() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, background = Background.PAPER),
            deviceTierId = "LOW",
            deviceLayer = TypesetLayer(fontSize = 16.0),
            userLayer = TypesetLayer(fontSize = 20.0),
            bookLayer = TypesetLayer(fontSize = 22.0),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.BOOK, resolved.fontSize.source)
        assertEquals(3, resolved.fontSize.overriddenCount)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(22.0, fontSize, 1e-9)
    }

    /**
     * 来源标注逐参数落层：字号来自 BOOK，行距来自 USER，背景来自 DEVICE，各记各的来源。
     * 改坏哪条：来源层串参数（字号来源被套到行距）会让对应断言红。
     */
    @Test
    fun sourceLabelIsPerParameter() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, lineHeight = 24.0, background = Background.PAPER),
            deviceTierId = "MID",
            deviceLayer = TypesetLayer(background = Background.NIGHT),
            userLayer = TypesetLayer(lineHeight = 30.0),
            bookLayer = TypesetLayer(fontSize = 21.0),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.BOOK, resolved.fontSize.source)
        assertEquals(PresetLayer.USER, resolved.lineHeight.source)
        assertEquals(PresetLayer.DEVICE, resolved.background.source)
        assertEquals(Background.NIGHT, resolved.background.value)
    }

    /**
     * 被覆盖计数：四层都给字号，单书胜出；下层三个非空值各被覆盖一次，计数 3。
     * 改坏哪条：把 `null` 不覆盖误计成覆盖，或漏计下层覆盖，计数断言红。
     */
    @Test
    fun overriddenCountCountsLowerNonNull() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, background = Background.PAPER),
            deviceTierId = "MID",
            deviceLayer = TypesetLayer(fontSize = 17.0),
            userLayer = TypesetLayer(fontSize = 19.0),
            bookLayer = TypesetLayer(fontSize = 23.0),
        )
        val resolved = resolvedOf(decision)
        assertEquals(3, resolved.fontSize.overriddenCount)
        val overrideTraces = resolved.traces.filter { it.action == "override" && it.paramName == "字号" }
        assertEquals(3, overrideTraces.size)
    }

    /**
     * 行距低于字号 ×1.0：按最近合法值（字号 ×1.0）收束并留痕，clamped=true。
     * 改坏哪条：行距下限闸缺失或收束到 0，会让收束值 / clamped 断言红。
     */
    @Test
    fun lineHeightBelowFontSize_clampedToFloor() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, lineHeight = 10.0, background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        val lineHeight = resolved.lineHeight.value
        assertNotNull(lineHeight)
        assertEquals(18.0, lineHeight, 1e-9)
        assertEquals(true, resolved.lineHeight.clamped)
        val note = resolved.lineHeight.note
        assertNotNull(note)
        assertTrue(note.contains("行距"))
        assertTrue(resolved.traces.any { it.action == "clamp" && it.paramName == "行距" })
    }

    /**
     * 段距为负：收束到 0 并留痕，clamped=true。
     * 改坏哪条：段距非负闸缺失，负值透传会让数值 / clamped 断言红。
     */
    @Test
    fun paragraphSpacingNegative_clampedToZero() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, paragraphSpacing = -4.0, background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        val paragraphSpacing = resolved.paragraphSpacing.value
        assertNotNull(paragraphSpacing)
        assertEquals(0.0, paragraphSpacing, 1e-9)
        assertEquals(true, resolved.paragraphSpacing.clamped)
        assertTrue(resolved.traces.any { it.action == "clamp" && it.paramName == "段距" })
    }

    /**
     * 左右边距合计超最小可用宽 60%：等比缩到上限（360 × 0.6 = 216），两侧各 108。
     * 改坏哪条：比例上限闸缺失或单边截断，会让收束值断言红。
     */
    @Test
    fun sideMarginsExceedRatio_clampedProportionally() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, marginLeft = 150.0, marginRight = 150.0, background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        val cap = TypesetPresetResolver.MIN_USABLE_WIDTH * TypesetPresetResolver.SIDE_MARGIN_MAX_RATIO
        val marginLeft = resolved.marginLeft.value
        val marginRight = resolved.marginRight.value
        assertNotNull(marginLeft)
        assertNotNull(marginRight)
        assertEquals(cap, marginLeft + marginRight, 1e-9)
        assertEquals(108.0, marginLeft, 1e-9)
        assertEquals(108.0, marginRight, 1e-9)
        assertEquals(true, resolved.marginLeft.clamped)
        assertEquals(true, resolved.marginRight.clamped)
        assertTrue(resolved.traces.any { it.action == "clamp" && it.paramName == "左右边距" })
    }

    /**
     * 左边距为负：先收束到 0，不参与超限比例缩放。
     * 改坏哪条：边距非负闸缺失，负值透传会让左边距断言红。
     */
    @Test
    fun negativeMargin_clampedToZero() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, marginLeft = -12.0, marginRight = 20.0, background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        val marginLeft = resolved.marginLeft.value
        val marginRight = resolved.marginRight.value
        assertNotNull(marginLeft)
        assertNotNull(marginRight)
        assertEquals(0.0, marginLeft, 1e-9)
        assertEquals(true, resolved.marginLeft.clamped)
        assertEquals(20.0, marginRight, 1e-9)
        assertEquals(false, resolved.marginRight.clamped)
    }

    /**
     * 四层全空：落「无参数」态，不产参数树。
     * 改坏哪条：空态被当成空树成功返回，会让状态断言红。
     */
    @Test
    fun allLayersEmpty_emptyState() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = emptyLayer(),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val empty = decision as PresetDecision.Empty
        assertEquals(true, decision is PresetDecision.Empty)
        assertTrue(empty.reason.isNotBlank())
    }

    /**
     * 字号为 0：落「字号非法」态。
     * 改坏哪条：字号下限闸缺失，零字号透传会让状态断言红。
     */
    @Test
    fun fontSizeZero_fontSizeInvalid() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 0.0),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val invalid = decision as PresetDecision.FontSizeInvalid
        assertEquals(true, decision is PresetDecision.FontSizeInvalid)
        assertNotNull(invalid.size)
        assertEquals(0.0, invalid.size, 1e-9)
    }

    /**
     * 字号超过 200：落「字号非法」态。
     * 改坏哪条：字号上限闸缺失，超大字号透传会让状态断言红。
     */
    @Test
    fun fontSizeTooLarge_fontSizeInvalid() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 201.0),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val invalid = decision as PresetDecision.FontSizeInvalid
        assertEquals(true, decision is PresetDecision.FontSizeInvalid)
        assertNotNull(invalid.size)
        assertEquals(201.0, invalid.size, 1e-9)
    }

    /**
     * 设备档标识无法识别：落「设备档非法」态，不继续叠合。
     * 改坏哪条：档位解析闸缺失，未知档位被静默当成某一档会让状态断言红。
     */
    @Test
    fun unknownDeviceTier_deviceTierInvalid() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0),
            deviceTierId = "ULTRA",
            deviceLayer = TypesetLayer(fontSize = 16.0),
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val invalid = decision as PresetDecision.DeviceTierInvalid
        assertEquals(true, decision is PresetDecision.DeviceTierInvalid)
        assertNotNull(invalid.tierId)
        assertEquals("ULTRA", invalid.tierId)
    }

    /**
     * 四层都未给背景：落「背景缺失」态，兜底 PAPER 并留痕，其余参数照常叠合。
     * 改坏哪条：背景兜底缺失或静默成 `null`，会让兜底背景 / 状态断言红。
     */
    @Test
    fun backgroundMissing_fallbackPaper() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val missing = decision as PresetDecision.BackgroundMissing
        assertEquals(true, decision is PresetDecision.BackgroundMissing)
        assertEquals(Background.PAPER, missing.fallback)
        assertEquals(Background.PAPER, missing.resolved.background.value)
        assertNull(missing.resolved.background.source)
        assertTrue(missing.resolved.traces.any { it.action == "fallback" && it.paramName == "背景" })
    }

    /**
     * 单书覆盖优先级最高：默认 / 设备 / 用户三层都给不同字号，单书值最终胜出。
     * 改坏哪条：叠合顺序反向（低层压高层），会让最终字号断言红。
     */
    @Test
    fun bookOverrideWinsOverAllLayers() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 14.0, background = Background.PAPER),
            deviceTierId = "HIGH",
            deviceLayer = TypesetLayer(fontSize = 16.0),
            userLayer = TypesetLayer(fontSize = 19.0),
            bookLayer = TypesetLayer(fontSize = 24.0),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.BOOK, resolved.fontSize.source)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(24.0, fontSize, 1e-9)
        assertEquals(3, resolved.fontSize.overriddenCount)
    }

    /**
     * 确定性：同一入参两次调用，逐字段相等；不依赖时钟或遍历序。
     * 改坏哪条：解析引入可变全局态或哈希序，两次结果不等会让断言红。
     */
    @Test
    fun sameInputTwice_isDeterministic() {
        val first = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, lineHeight = 30.0, background = Background.SEPIA),
            deviceTierId = "MID",
            deviceLayer = TypesetLayer(letterSpacing = 1.0),
            userLayer = TypesetLayer(paragraphSpacing = 6.0, indent = 2.0),
            bookLayer = TypesetLayer(marginLeft = 24.0, marginRight = 24.0),
        )
        val second = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, lineHeight = 30.0, background = Background.SEPIA),
            deviceTierId = "MID",
            deviceLayer = TypesetLayer(letterSpacing = 1.0),
            userLayer = TypesetLayer(paragraphSpacing = 6.0, indent = 2.0),
            bookLayer = TypesetLayer(marginLeft = 24.0, marginRight = 24.0),
        )
        assertEquals(first, second)
    }

    /**
     * 字体族原样透传：未被收束规则改写，来源与取值一致。
     * 改坏哪条：字体族被错误叠合或兜底替换，会让取值断言红。
     */
    @Test
    fun fontFamilyPassedThrough() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, fontFamily = "Noto Serif SC", background = Background.PAPER),
            deviceTierId = null,
            deviceLayer = null,
            userLayer = TypesetLayer(fontFamily = "Source Han Serif"),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        assertEquals("Source Han Serif", resolved.fontFamily.value)
        assertEquals(PresetLayer.USER, resolved.fontFamily.source)
        assertEquals(1, resolved.fontFamily.overriddenCount)
    }

    /**
     * 设备档标识大小写不敏感：`mid` 解析为 MID，设备层正常参与叠合。
     * 改坏哪条：解析区分大小写导致合法档位被误判非法，会让来源断言红。
     */
    @Test
    fun deviceTierIdIsCaseInsensitive() {
        val decision = TypesetPresetResolver.resolve(
            defaultLayer = TypesetLayer(fontSize = 18.0, background = Background.PAPER),
            deviceTierId = " mid ",
            deviceLayer = TypesetLayer(fontSize = 17.0),
            userLayer = emptyLayer(),
            bookLayer = emptyLayer(),
        )
        val resolved = resolvedOf(decision)
        assertEquals(PresetLayer.DEVICE, resolved.fontSize.source)
        val fontSize = resolved.fontSize.value
        assertNotNull(fontSize)
        assertEquals(17.0, fontSize, 1e-9)
    }
}
