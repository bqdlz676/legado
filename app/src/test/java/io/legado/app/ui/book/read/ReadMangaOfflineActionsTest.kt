package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadMangaOfflineActionsTest {

    @Test
    fun `manga reader exposes offline cache and long press image saving`() {
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/manga/ReadMangaActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val viewModel = projectFile(
            "src/main/java/io/legado/app/ui/book/manga/ReadMangaViewModel.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        // 旧 book_manga.xml 菜单与 BaseReadBookActivity.showBookDownloadDialog 随旧壳拆除：
        // 批量离线缓存收口 Compose 面板 MangaDownloadPanel，长按存图入口在宿主选项行。
        val panel = projectFile(
            "src/main/java/io/legado/app/ui/book/manga/ink/MangaDownloadPanel.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val preferKey = projectFile("src/main/java/io/legado/app/constant/PreferKey.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val appConfig = projectFile("src/main/java/io/legado/app/help/config/AppConfig.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val cacheBook = projectFile("src/main/java/io/legado/app/model/CacheBook.kt").readText()
        val mangaViewHolder = projectFile(
            "src/main/java/io/legado/app/ui/book/manga/recyclerview/MangaVH.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val bookCover = projectFile("src/main/java/io/legado/app/model/BookCover.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 离线缓存面板承接旧菜单 menu_download：面板签名就位，宿主打开面板置 downloadPanelVisible。
        assertTrue(panel.contains("fun MangaDownloadPanel("))
        assertTrue(panel.contains("onDownload: (List<Int>) -> Unit"))
        // 长按存图入口承接旧 menu_manga_long_click_save_image：宿主选项行 long_save。
        assertTrue(activity.contains("MangaOptionRow(\"long_save\""))
        assertTrue(activity.contains("downloadPanelVisible = true"))
        assertTrue(activity.contains("longTapListener ="))
        assertTrue(activity.contains("AppConfig.mangaLongClickSaveImage"))
        assertTrue(activity.contains("as? MangaPage"))
        assertTrue(viewModel.contains("BookHelp.saveImage(ReadManga.bookSource, book, src)"))
        assertTrue(viewModel.contains("createFileIfNotExist(image.name).writeFile(image)"))
        val cacheSuccess = cacheBook.substringAfter("val ticket = downloads.claimManual(index)")
            // Ordinary offline caching still finishes only after its images are saved.
            // Theme resource refresh now has a separate staged transaction above this branch.
            .substringAfter("} else {")
            .substringBefore("private fun startManual")
        assertTrue(cacheSuccess.contains("val content = BookHelp.getContent(requestBook, chapter)"))
        assertTrue(cacheSuccess.contains("BookHelp.saveImages(source, requestBook, chapter, content, 1)"))
        assertTrue(cacheSuccess.contains("val currentContent = BookHelp.getContent(requestBook, chapter) ?: content"))
        assertTrue(cacheSuccess.indexOf("BookHelp.saveImages") < cacheSuccess.indexOf("onSuccess(ticket"))
        assertTrue(mangaViewHolder.contains("mangaImagePath(imageUrl)"))
        assertTrue(mangaViewHolder.contains("takeIf { it.isFile }?.absolutePath ?: imageUrl"))
        assertTrue(bookCover.contains("ImageLoader.loadFile(context, path).apply(options)"))
        assertTrue(preferKey.contains("mangaLongClickSaveImage = \"mangaLongClickSaveImage\""))
        assertTrue(appConfig.contains("getPrefBoolean(PreferKey.mangaLongClickSaveImage, true)"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
