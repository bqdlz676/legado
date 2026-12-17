package io.legado.app.ui.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 顶栏 / 相对论实验室字体族收口守卫（SCREEN-SERIF-TOKEN-20）。
 *
 * 为什么测这两条：GlobeTopBar 与 RelativityLabScreen 此前裸用
 * `FontFamily.Serif` / `FontFamily.SansSerif`，未走 InkFonts 槽位；本单把裸族收口到
 * `composeTitleFamily` / `composeFamily` / `composeSansFamily`。守卫锁死两文件全文：
 *  - 不得再出现 `FontFamily.Serif` / `FontFamily.SansSerif`（Monospace 等其他族不在本单范围，原样保留）；
 *  - 必须出现 `InkFonts.` 槽位引用，防回退到裸族。
 *
 * 纯 JVM：只读源码文件文本，不构造 Context、不碰 Compose 宿主、不做条件跳过。
 */
class GlobeToolFamilyGuardTest {

    private val guardedSources = listOf(
        "io/legado/app/ui/map/globe/host/GlobeTopBar.kt",
        "io/legado/app/ui/tool/relativity/RelativityLabScreen.kt",
    )

    @Test
    fun `guarded screens do not use bare serif or sans-serif families`() {
        guardedSources.forEach { relative ->
            val source = File(sourceRoot, relative).readText()
            assertFalse("$relative 不得再裸用 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relative 不得再裸用 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relative 必须走 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    /**
     * 源码根解析：兼容两种 cwd —— 仓库根（CI: /home/runner/work/legado/legado）与模块目录。
     * 候选依次为 `app/src/main/java`、`src/main/java`，再向上最多三层找 `app/src/main/java`。
     */
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: generateSequence(File(".").canonicalFile) { it.parentFile }
                .map { File(it, "app/src/main/java") }
                .firstOrNull { it.isDirectory }
            ?: error("找不到源码根：候选 app/src/main/java / src/main/java")
    }
}
