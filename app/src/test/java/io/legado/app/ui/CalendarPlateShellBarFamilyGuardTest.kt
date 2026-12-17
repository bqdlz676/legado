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
 *
 * 路径约定（与仓库内 SelectionIntervalGuardTest 对齐）：
 *  sourceRoot 是源码根候选（`src/main/java` / `app/src/main/java`），
 *  relPath 是相对源码根的包路径（`io/legado/...`），不带 `app/src/main/java/` 全前缀；
 *  根与 relPath 只拼接一次，避免前缀翻倍导致 CI（仓库根 cwd）下文件定位失败。
 */
class CalendarPlateShellBarFamilyGuardTest {

    /** 被测源码：相对源码根的包路径（不含 app/src/main/java/ 前缀）。 */
    private data class Target(val relPath: String)

    private val targets: List<Target> = listOf(
        Target("io/legado/app/ui/map/globe/astro/ui/cosmo/CalendarPlate.kt"),
        Target("io/legado/app/ui/main/shell/ShellBottomBar.kt"),
    )

    // 根解析候选：先 app/ 子目录口径 src/main/java，再仓库根口径 app/src/main/java；
    // 任一存在即采用，兼容 CI 仓库根 cwd 与本机在 app/ 下启动两种口径。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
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
