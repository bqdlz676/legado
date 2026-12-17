package io.legado.app.ui.book

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现 / 书架管理两屏字体族收口守卫（纯 JVM，仅 junit + java.io.File，不触达 Android / Compose）。
 *
 * 把守契约：两屏裸 `FontFamily.Serif` / `FontFamily.SansSerif` 必须全部收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 槽位（composeTitleFamily / composeFamily /
 * composeSansFamily）；谁把裸族加回任一屏，本守卫直接红。
 *
 * 仓根解析：从 user.dir 向上逐级查找含 `app/src/main/java` 的目录，再兜底 CI 常见路径
 * /home/runner/work/legado/legado，兼容本地与 GitHub Actions 两种 cwd。
 */
class ExploreShelfFamilyGuardTest {

    private val targets = listOf(
        "app/src/main/java/io/legado/app/ui/book/explore/ExploreShowScreen.kt",
        "app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageScreen.kt",
    )

    @Test
    fun `两屏源码不残留裸 Serif 与 SansSerif 且已接入 InkFonts 槽位`() {
        val root = resolveRepositoryRoot()
        targets.forEach { rel ->
            val file = File(root, rel)
            assertTrue("源码文件必须可读: ${file.absolutePath}", file.isFile)
            val text = file.readText()
            assertFalse("不得残留 FontFamily.Serif: $rel", text.contains("FontFamily.Serif"))
            assertFalse("不得残留 FontFamily.SansSerif: $rel", text.contains("FontFamily.SansSerif"))
            assertTrue("必须引用 InkFonts. 槽位: $rel", text.contains("InkFonts."))
        }
    }

    /** 候选：user.dir 逐级向上 + CI 工作区兜底；判定标记目录为 app/src/main/java。 */
    private fun resolveRepositoryRoot(): File {
        val candidates = LinkedHashSet<File>()
        val cwd = System.getProperty("user.dir")
        if (!cwd.isNullOrBlank()) {
            var dir: File? = File(cwd).absoluteFile
            while (dir != null) {
                candidates += dir
                dir = dir.parentFile
            }
        }
        candidates += File("/home/runner/work/legado/legado")
        candidates += File(".")
        return candidates.firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: error("未解析到仓根（候选须含 app/src/main/java）")
    }
}
