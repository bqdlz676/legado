package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-193 书架 token 字体族槽位收口守卫（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 契约：ShelfTokens.kt 内 2 处裸 `FontFamily.Serif` 已收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 槽位——正文常量代理 `composeFamily`、
 * 标题常量代理 `composeTitleFamily`；源码中不得再留 `Serif` / `SansSerif` 裸族表达式，
 * 仍须引用 `InkFonts.` 槽位。`FontFamily` 仅作类型注解保留，不构成裸族。
 *
 * 根解析兼容两种 cwd：本地工程根（`app/src/main/java`）与 CI runner 工作目录
 * （同样以 `app/src/main/java` 为候选）；裸跑在 app 模块内时兜底 `src/main/java`。
 * helper 一律返回源码字符串，断言只作用于 String，不直接对 File 调 contains。
 */
class ShelfTokensFamilyGuardTest {

    // sourceRoot 必须先于引用它的属性声明（readSource / shelfTokens 均依赖它）。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码文件必须存在: $relative", file.isFile)
        return file.readText()
    }

    private val shelfTokens: String
        get() = readSource("io/legado/app/ui/main/bookshelf/ShelfTokens.kt")

    @Test
    fun `shelf tokens route bare serif family through InkFonts slots`() {
        val source = shelfTokens
        assertFalse("不得残留 Serif 裸族表达式", source.contains("Serif"))
        assertFalse("不得残留 SansSerif 裸族表达式", source.contains("SansSerif"))
        assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
    }

    @Test
    fun `referenced InkFonts slots are the contracted compose getters`() {
        val source = shelfTokens
        assertTrue(
            "正文 / 标题常量须分别代理契约槽位 composeFamily / composeTitleFamily",
            source.contains("InkFonts.composeFamily")
                && source.contains("InkFonts.composeTitleFamily"),
        )
    }
}
