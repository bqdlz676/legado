package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 无结果空态金点 token 收口守卫（纯 JVM 源码扫描，不依赖 Android 资源运行时 / Compose）。
 *
 * 锚点 NOTFOUND-ALPHA-TOKEN：暖金基色 #D4A54A + 0.55 alpha（前导 0x8C）原裸写在
 * ic_state_notfound.xml 的 fillColor 上，本轮抽为 colors_ink.xml 命名 token ink_brand_gold_dim。
 * 本守卫防止 drawable 回退到裸色值，或 token 名 / 值被改漂移。
 */
class NotfoundGoldDimTokenGuardTest {

    @Test
    fun `无结果金点 drawable 回指 color token 不残留裸色值`() {
        val drawable = File(resourceRoot(), "drawable/ic_state_notfound.xml")
        val source = drawable.readText()
        assertFalse(
            "drawable 不得残留裸 #8CD4A54A，必须回指 color token",
            source.contains("#8CD4A54A", ignoreCase = true),
        )
        assertTrue(
            "drawable 的金点 fillColor 必须引用 @color/ink_brand_gold_dim",
            source.contains("@color/ink_brand_gold_dim"),
        )
    }

    @Test
    fun `颜色资源定义半透明暖金 token 与派生口径一致`() {
        val colorsFile = File(resourceRoot(), "values/colors_ink.xml")
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val document = builder.parse(colorsFile)
        val nodes = document.getElementsByTagName("color")
        val token = (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .firstOrNull { it.getAttribute("name") == "ink_brand_gold_dim" }
        assertNotNull("colors_ink.xml 必须定义 ink_brand_gold_dim", token)
        assertEquals(
            "ink_brand_gold_dim 必须为暖金基色加 0.55 alpha 的 #8CD4A54A",
            "#8CD4A54A",
            token!!.textContent.trim(),
        )
    }

    private fun resourceRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
            .let { File(it, "app/src/main/res") }
    }
}
