package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 空状态卡 / 搜索结果列表字体族收口守卫（纯 JVM，Compose 源码断言）。
 *
 * 背景：SCREEN-SERIF-110 单把两文件内裸 `FontFamily.Serif` / `FontFamily.SansSerif` 收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）；本守卫防止后续改动
 * 把裸平台族重新写回这两个屏。
 *
 * 断言纪律：
 *  - 只断言族引用槽名，不复制字号 / 字重 / 颜色副本；
 *  - helper 一律返回 [String]（`File.readText()`），不在 File 上直接 `.contains`；
 *  - relPath 相对 sourceRoot 书写，不带 `app/src/main/java/` 前缀，避免路径翻倍；
 *  - 纯 JVM：仅 junit + java.io.File，不引 android.* / Assume / robolectric / mockk。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * sourceRoot 通过上溯找含 `app/src/main/java` 的仓库根；属性声明必须先于引用它的字段，
 * 否则 Kotlin 构造初始化顺序会让 sourceRoot 的 lazy 委托尚未就绪即被读（NPE）。
 */
class EmptyStateSearchListFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    private val emptyStateCard = readSource("app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt")
    private val searchResultList = readSource("app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt")

    @Test
    fun `empty state card delegates to InkFonts slots and has no bare serif`() {
        assertTrue("EmptyStateCard.kt 必须引用 InkFonts. 槽位", emptyStateCard.contains("InkFonts."))
        assertFalse("EmptyStateCard.kt 不得残留裸 FontFamily.Serif", emptyStateCard.contains("FontFamily.Serif"))
        assertFalse("EmptyStateCard.kt 不得残留裸 FontFamily.SansSerif", emptyStateCard.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `search result list delegates to InkFonts slots and has no bare serif`() {
        assertTrue("SearchResultList.kt 必须引用 InkFonts. 槽位", searchResultList.contains("InkFonts."))
        assertFalse("SearchResultList.kt 不得残留裸 FontFamily.Serif", searchResultList.contains("FontFamily.Serif"))
        assertFalse("SearchResultList.kt 不得残留裸 FontFamily.SansSerif", searchResultList.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `guarded source files exist under source root`() {
        assertTrue(
            "EmptyStateCard.kt 源码必须存在于 sourceRoot",
            File(sourceRoot, "app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt").isFile,
        )
        assertTrue(
            "SearchResultList.kt 源码必须存在于 sourceRoot",
            File(sourceRoot, "app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt").isFile,
        )
    }

    /** 读取相对仓库根的源码文本；文件缺失直接报出具体路径。 */
    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码文件必须存在: ${file.absolutePath}", file.isFile)
        return file.readText(Charsets.UTF_8)
    }
}
