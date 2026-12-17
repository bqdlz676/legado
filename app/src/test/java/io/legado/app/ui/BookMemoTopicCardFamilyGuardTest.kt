package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-65 守卫：BookMemoDialog / TopicCard 的裸字体族必须收口到 InkFonts 槽位。
 *
 * 纯 JVM 单测：只读源码文本（java.io.File.readText()），不依赖 Android 运行时；
 * 根解析兼容本地 IDE（src/main/java）与 CI（app/src/main/java，cwd 为仓库根）。
 */
class BookMemoTopicCardFamilyGuardTest {

    private data class Target(val relPath: String, val label: String)

    private val targets = listOf(
        Target("io/legado/app/ui/components/dialog/BookMemoDialog.kt", "BookMemoDialog"),
        Target("io/legado/app/ui/card/TopicCard.kt", "TopicCard"),
    )

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    /** 读取目标源码为字符串；禁止对 java.io.File 直接调 contains，断言只作用于返回的 String。 */
    private fun sourceOf(relPath: String): String = File(sourceRoot, relPath).readText()

    @Test
    fun `memo dialog and topic card families routed to InkFonts slots`() {
        targets.forEach { target ->
            val file = File(sourceRoot, target.relPath)
            assertTrue("${target.label} source missing: ${file.path}", file.isFile)

            val source = sourceOf(target.relPath)

            assertFalse("${target.label} still references FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("${target.label} still references FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertFalse("${target.label} still references bare FontFamily", source.contains("FontFamily."))
            assertTrue("${target.label} must reference InkFonts slot", source.contains("InkFonts."))
        }
    }
}
