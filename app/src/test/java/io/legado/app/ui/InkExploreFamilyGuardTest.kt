package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现页裸字体族收口守卫（SCREEN-SERIF-117）。
 *
 * 纯 JVM 单测：仅依赖 junit 与 java.io.File，不引用 android.* / robolectric / mockk / Assume。
 * 口径：目标文件不得再出现裸 `FontFamily.Serif` / `FontFamily.SansSerif`，且必须接入
 * `InkFonts.` 槽位；等宽 `FontFamily.Monospace` 不在本单测收口范围。
 */
class InkExploreFamilyGuardTest {

    @Test
    fun `explore screen has no bare serif or sans serif family`() {
        val source = readSource(REL_PATH)

        assertTrue("target source missing: $REL_PATH", File(sourceRoot, REL_PATH).isFile)
        assertFalse("bare FontFamily.Serif must be closed", source.contains("FontFamily.Serif"))
        assertFalse("bare FontFamily.SansSerif must be closed", source.contains("FontFamily.SansSerif"))
        assertTrue("source must route through InkFonts slots", source.contains("InkFonts."))
    }

    /** 读取目标源码；返回 String，禁止在 File 上直接调用 contains。 */
    private fun readSource(relativePath: String): String =
        File(sourceRoot, relativePath).readText()

    /**
     * 源码根：兼容本地与 CI（/home/runner/work/legado/legado）两种工作目录。
     * 先从 user.dir 向上逐级查找含 `app/src/main/java` 的目录；找不到再回退相对候选。
     */
    private val sourceRoot: File by lazy {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        val climbed = generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
        climbed ?: sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        // 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀，避免路径翻倍。
        const val REL_PATH = "io/legado/app/ui/main/explore/InkExploreScreen.kt"
    }
}
