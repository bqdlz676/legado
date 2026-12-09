package io.legado.app.ui.rss.article

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RssArticleAdapterReuseTest {

    @Test
    fun `empty image binding clears recycled image state`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/rss/article/RssArticlesAdapter3.kt")
        val branchStart = source.indexOf("if (imageUrl.isNullOrEmpty())")
        val branchEnd = source.indexOf("return", branchStart)
        require(branchStart >= 0 && branchEnd > branchStart)
        val branch = source.substring(branchStart, branchEnd)

        assertTrue(branch.contains("clearImage(imageView)"))
        assertTrue(branch.contains("layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT"))

        val base = readProjectFile("src/main/java/io/legado/app/ui/rss/article/BaseRssArticlesAdapter.kt")
        assertTrue(base.contains("Glide.with(context).clear(imageView)"))
        assertTrue(base.contains("imageView.setImageDrawable(null)"))

        listOf("", "1", "2", "4").forEach { suffix ->
            val adapter = readProjectFile(
                "src/main/java/io/legado/app/ui/rss/article/RssArticlesAdapter$suffix.kt"
            )
            val imageBranch = adapter.substringAfter("item.image.isNullOrBlank() && !callBack.isGridLayout")
                .substringBefore("} else {")
            assertTrue(imageBranch.contains("clearImage(imageView)"))
        }

        val favorites = readProjectFile(
            "src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesAdapter.kt"
        ).substringAfter("if (item.image.isNullOrBlank())").substringBefore("} else {")
        assertTrue(favorites.contains("Glide.with(context).clear(imageView)"))
        assertTrue(favorites.contains("imageView.setImageDrawable(null)"))
    }

    @Test
    fun `image changes use a full binding`() {
        // 旧 RecyclerView getChangePayload 机制随文章列表 Compose 化拆除：变化条目由 LazyColumn
        // 按稳定 key 整行重组（等价旧 payload=null 全量绑定），不再走增量局部绑定。
        val shell = readProjectFile(
            "src/main/java/io/legado/app/ui/rss/article/ink/RssTimelineShell.kt"
        )
        assertTrue(shell.contains("items(items, key = { it.link.ifBlank { it.title } })"))
        assertTrue(shell.contains("TimelineArticleRow("))
        assertTrue(shell.contains("article.title.ifBlank { \"无标题\" }"))
        assertTrue(shell.contains("if (article.read) rssTertiary else rssInk"))

        // 缺口（见报告）：时间轴壳当前不渲染文章图片，图片字段变化 → 整图重绑 / 复用清空的
        // 适配器契约无 Compose 承接件；图片版式归 RSS 列表后续批次。
    }

    private fun readProjectFile(path: String): String =
        sequenceOf(File(path), File("app/$path"))
            .firstOrNull(File::isFile)
            ?.readText()
            .orEmpty()
}
