package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 契约色 XML 导出对账（纯 JVM，不依赖 Android 资源解析）。
 *
 * 为什么存在：旧 View/XML 页只能吃 `@color`，皮肤契约 26 槽必须在
 * `values/colors_skin.xml`（昼档）与 `values-night/colors_skin.xml`（夜档）
 * 各导出一份；本测试断言两档槽位齐全、命名与 [SkinPalette.SLOT_NAMES]
 * 逐一对应、无重复色名，并核对 XML 十六进制与内置皮肤 Long 值逐槽相等。
 */
class SkinPaletteXmlExportTest {

    private data class ColorEntry(val name: String, val hex: String)

    @Test
    fun `day and night files each export all 26 palette slots`() {
        val expected = expectedResourceNames()
        val day = readColors(File(resRoot(), "values/colors_skin.xml"))
        val night = readColors(File(resRoot(), "values-night/colors_skin.xml"))

        assertEquals("昼档必须导出 26 槽", expected.size, day.size)
        assertEquals("夜档必须导出 26 槽", expected.size, night.size)

        // 无重复色名：条目数与去重后集合数必须相等。
        assertEquals(day.map { it.name }.distinct().size, day.size)
        assertEquals(night.map { it.name }.distinct().size, night.size)

        // 集合与契约字段清单逐一对应（不依赖书写顺序）。
        assertEquals(expected.toSet(), day.map { it.name }.toSet())
        assertEquals(expected.toSet(), night.map { it.name }.toSet())

        // 顺序与 SkinPalette.SLOT_NAMES 声明顺序一致。
        assertEquals(expected, day.map { it.name })
        assertEquals(expected, night.map { it.name })
    }

    @Test
    fun `day xml hex equals ricePaperPure builtin long values`() {
        val palette = BuiltinSkins.ricePaperPure.palette
        val day = readColors(File(resRoot(), "values/colors_skin.xml"))
        val byName = day.associate { it.name to it.hex }

        SkinPalette.SLOT_NAMES.forEachIndexed { index, slot ->
            val resName = expectedResourceNames()[index]
            val expectedHex = formatArgb(slotValue(palette, slot))
            assertEquals("昼档 $resName 与 ricePaperPure.$slot 不一致", expectedHex, byName[resName])
        }
    }

    @Test
    fun `night xml hex equals silkInkGold builtin long values`() {
        val palette = BuiltinSkins.silkInkGold.palette
        val night = readColors(File(resRoot(), "values-night/colors_skin.xml"))
        val byName = night.associate { it.name to it.hex }

        SkinPalette.SLOT_NAMES.forEachIndexed { index, slot ->
            val resName = expectedResourceNames()[index]
            val expectedHex = formatArgb(slotValue(palette, slot))
            assertEquals("夜档 $resName 与 silkInkGold.$slot 不一致", expectedHex, byName[resName])
        }
    }

    private fun expectedResourceNames(): List<String> =
        SkinPalette.SLOT_NAMES.map { slot -> "skin_${camelToSnake(slot)}" }

    private fun camelToSnake(camel: String): String = buildString {
        camel.forEach { ch ->
            if (ch.isUpperCase()) {
                append('_')
                append(ch.lowercaseChar())
            } else {
                append(ch)
            }
        }
    }

    private fun readColors(file: File): List<ColorEntry> {
        assertTrue("资源文件不存在：${file.path}", file.isFile)
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val document = builder.parse(file)
        val nodes = document.getElementsByTagName("color")
        return (0 until nodes.length).map { i ->
            val el = nodes.item(i) as Element
            val name = el.getAttribute("name")
            val hex = el.textContent.trim()
            ColorEntry(name, hex)
        }
    }

    private fun formatArgb(argb: Long): String =
        // XML @color 值是 "#AARRGGBB"，期望串必须同形带 #，否则与实现无关地恒红。
        String.format("#%08X", argb and 0xFFFFFFFFL)

    private fun slotValue(palette: SkinPalette, name: String): Long = when (name) {
        "ink1" -> palette.ink1
        "ink2" -> palette.ink2
        "ink3" -> palette.ink3
        "ink4" -> palette.ink4
        "ink5" -> palette.ink5
        "gold1" -> palette.gold1
        "gold2" -> palette.gold2
        "gold3" -> palette.gold3
        "paperBase" -> palette.paperBase
        "paperRaised" -> palette.paperRaised
        "paperSunken" -> palette.paperSunken
        "surfaceOverlay" -> palette.surfaceOverlay
        "strokeHairline" -> palette.strokeHairline
        "strokeStrong" -> palette.strokeStrong
        "textPrimary" -> palette.textPrimary
        "textSecondary" -> palette.textSecondary
        "textTertiary" -> palette.textTertiary
        "accent" -> palette.accent
        "warn" -> palette.warn
        "success" -> palette.success
        "info" -> palette.info
        "scrim" -> palette.scrim
        "glowWarm" -> palette.glowWarm
        "glowCool" -> palette.glowCool
        "particleInk" -> palette.particleInk
        "particleGold" -> palette.particleGold
        else -> throw IllegalArgumentException(name)
    }

    private fun resRoot(): File {
        val root = repositoryRoot()
        return File(root, "app/src/main/res")
    }

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
