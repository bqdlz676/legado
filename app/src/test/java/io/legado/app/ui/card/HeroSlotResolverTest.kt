package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Q-855 马恩党史卡槽位解析单测（纯 JVM，不拉起 Compose 运行时）。
 *
 * 覆盖三条路径：
 * 1. 空数据（null / 空列表 / 全空白项）全部落 PENDING 待核态；
 * 2. 部分字段有值时，只有有值槽位落 FILLED，其余槽位仍 PENDING；
 * 3. [SourceLicense] 为空组合（null / 来源名空白 / 字段全空）不崩，落 PENDING；有出处时字段透传。
 *
 * 样例全部为合成串（ASCII 标记），无语料种子依赖、无网络、无真实史实条目。
 */
class HeroSlotResolverTest {

    // ─────────────────────────── 路径 1：空数据全部待核 ───────────────────────────

    @Test
    fun `null blank and empty lists all resolve to pending slots`() {
        val nullSlot = HeroSlot.from(null)
        val emptySlot = HeroSlot.from(emptyList())
        val blankSlot = HeroSlot.from(listOf("   ", "\t", ""))

        assertEquals(HeroSlotState.PENDING, nullSlot.state)
        assertEquals(HeroSlotState.PENDING, emptySlot.state)
        assertEquals(HeroSlotState.PENDING, blankSlot.state)
        assertEquals(emptyList<String>(), nullSlot.lines)
        assertEquals(emptyList<String>(), emptySlot.lines)
        assertEquals(emptyList<String>(), blankSlot.lines)
    }

    @Test
    fun `null license and blank source name resolve to pending license slot`() {
        val nullLicense = HeroLicenseSlot.from(null)
        val blankName = HeroLicenseSlot.from(SourceLicense(sourceName = "   "))
        val emptyFields = HeroLicenseSlot.from(SourceLicense())

        assertEquals(HeroSlotState.PENDING, nullLicense.state)
        assertEquals(HeroSlotState.PENDING, blankName.state)
        assertEquals(HeroSlotState.PENDING, emptyFields.state)
        assertEquals("", nullLicense.sourceName)
        assertFalse(nullLicense.cacheableOffline)
    }

    // ─────────────────────────── 路径 2：部分有值只渲染有值槽位 ───────────────────────────

    @Test
    fun `partial filled inputs keep only provided slot filled`() {
        val events = HeroSlot.from(listOf("  evt-a ", "evt-b"))
        val works = HeroSlot.from(null)
        val concepts = HeroSlot.from(emptyList())
        val tracks = HeroSlot.from(listOf("   "))

        assertEquals(HeroSlotState.FILLED, events.state)
        assertEquals(listOf("evt-a", "evt-b"), events.lines)
        assertEquals(HeroSlotState.PENDING, works.state)
        assertEquals(HeroSlotState.PENDING, concepts.state)
        assertEquals(HeroSlotState.PENDING, tracks.state)
        assertEquals(emptyList<String>(), works.lines)
        assertEquals(emptyList<String>(), concepts.lines)
        assertEquals(emptyList<String>(), tracks.lines)
    }

    @Test
    fun `blank items are trimmed and dropped from filled slot`() {
        val slot = HeroSlot.from(listOf("  ", "  work-x  ", "", "work-y"))
        assertEquals(HeroSlotState.FILLED, slot.state)
        assertEquals(listOf("work-x", "work-y"), slot.lines)
    }

    // ─────────────────────────── 路径 3：许可空组合不崩 + 有出处透传 ───────────────────────────

    @Test
    fun `filled license slot passes through source type url and cache flag`() {
        val license = SourceLicense(
            sourceName = "  synthetic-source ",
            licenseType = "CC0-synthetic",
            licenseUrl = "https://example.invalid/license",
            cacheableOffline = true,
        )
        val slot = HeroLicenseSlot.from(license)

        assertEquals(HeroSlotState.FILLED, slot.state)
        assertEquals("synthetic-source", slot.sourceName)
        assertEquals("CC0-synthetic", slot.licenseType)
        assertEquals("https://example.invalid/license", slot.licenseUrl)
        assertEquals(true, slot.cacheableOffline)
    }

    @Test
    fun `license text joins source and type and tolerates blank type`() {
        val withType = HeroLicenseSlot(
            state = HeroSlotState.FILLED,
            sourceName = "synthetic-source",
            licenseType = "CC0-synthetic",
            licenseUrl = "",
            cacheableOffline = false,
        )
        val blankType = withType.copy(licenseType = "  ")

        assertEquals("synthetic-source · CC0-synthetic", buildLicenseText(withType))
        assertEquals("synthetic-source", buildLicenseText(blankType))
    }
}
