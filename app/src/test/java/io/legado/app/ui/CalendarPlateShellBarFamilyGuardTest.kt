package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 日历牌 / 壳底栏字体族收口守卫（纯 JVM 源码字符串断言）。
 *
 * 口径：断言一律作用于源码字符串；helper 必须返回 String（readText()），
 * 严禁对 java.io.File 对象直接调 `.contains(...)`。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * 统一上溯找含 `app/src/main/java` 的仓库根，targets 写仓库根相对全路径，避免与 sourceRoot 翻倍。
 */
class CalendarPlateShellBarFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    private val targets: List<String> = listOf(
        "app/src/main/java/io/legado/app/ui/map/globe/astro/ui/cosmo/CalendarPlate.kt",
        "app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt",
    )

    /** 读取源码为字符串；返回值供断言使用，禁止在 File 上直接调用 contains。 */
    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码文件缺失：$relPath（解析根 ${sourceRoot.absolutePath}）", file.isFile)
        return file.readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    @Test
    fun `目标文件存在且已接入 InkFonts 槽位`() {
        targets.forEach { relPath ->
            val source = readSource(relPath)
            assertTrue("未引用 InkFonts 槽位：$relPath", source.contains("InkFonts."))
        }
    }

    @Test
    fun `目标文件不再残留裸 Serif 或 SansSerif 字体族`() {
        targets.forEach { relPath ->
            val source = readSource(relPath)
            assertFalse("残留 FontFamily.Serif：$relPath", source.contains("FontFamily.Serif"))
            assertFalse("残留 FontFamily.SansSerif：$relPath", source.contains("FontFamily.SansSerif"))
        }
    }
}
