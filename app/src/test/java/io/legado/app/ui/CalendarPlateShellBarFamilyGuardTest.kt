package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-57 字体族收口守卫（纯 JVM 静态单测，只用 JUnit 与 java.io.File；
 * 不引入 android / Compose 运行时，也不使用 org.junit.Assume）。
 *
 * 钉住两类事实：
 *  ① 历法牌 CalendarPlate、主壳底栏 ShellBottomBar 的裸字体族已接入 [InkFonts] 槽位；
 *  ② 两份源码不得再残留 `FontFamily.Serif` / `FontFamily.SansSerif` 裸族。
 *
 * 口径：断言一律作用于源码字符串；helper 必须返回 String（readText()），
 * 严禁对 java.io.File 对象直接调 `.contains(...)`。
 */
class CalendarPlateShellBarFamilyGuardTest {

    /** 被测源码：仓库根相对路径（CI cwd = /home/runner/work/legado/legado）。 */
    private data class Target(val relPath: String)

    private val targets: List<Target> = listOf(
        Target("app/src/main/java/io/legado/app/ui/map/globe/astro/ui/cosmo/CalendarPlate.kt"),
        Target("app/src/main/java/io/legado/app/ui/main/shell/ShellBottomBar.kt"),
    )

    // 根解析候选：先仓库根口径 app/src/main/java（CI 与本机仓库根启动均命中），
    // 再 app/ 子目录口径 src/main/java；任一存在即采用，避免 cwd 不同导致守卫空转。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    /** 读取源码为字符串；返回值供断言使用，禁止在 File 上直接调用 contains。 */
    private fun readSource(relPath: String): String =
        File(sourceRoot, relPath).readText().replace("\r\n", "\n")

    @Test
    fun `目标文件存在且已接入 InkFonts 槽位`() {
        targets.forEach { target ->
            val file = File(sourceRoot, target.relPath)
            assertTrue("源码文件缺失：${target.relPath}", file.exists())
            val source = readSource(target.relPath)
            assertTrue("未引用 InkFonts 槽位：${target.relPath}", source.contains("InkFonts."))
        }
    }

    @Test
    fun `目标文件不再残留裸 Serif 或 SansSerif 字体族`() {
        targets.forEach { target ->
            val source = readSource(target.relPath)
            assertFalse("残留 FontFamily.Serif：${target.relPath}", source.contains("FontFamily.Serif"))
            assertFalse("残留 FontFamily.SansSerif：${target.relPath}", source.contains("FontFamily.SansSerif"))
        }
    }
}
