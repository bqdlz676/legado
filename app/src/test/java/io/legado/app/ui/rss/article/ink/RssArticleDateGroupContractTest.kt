package io.legado.app.ui.rss.article.ink

import io.legado.app.data.entities.RssArticle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Method

/**
 * 落文 · RSS 日期分组归一键与封面取图优先级守门单测（R64 / R69 接线件）。
 *
 * 覆盖口径（纯 JVM，不实例化 Compose）：
 * - 日期归一组四情形：ISO 前缀直取；RFC822 带时区 / 不带时区 / 分钟精度三档；
 *   解析失败整串成组、标签截 12 字；空串 / null / 纯空白归「日期不详」；
 * - 封面优先级：独立 image 非空 → description 首图 → content 首图 → 全空 null；
 * - 首图正则：抽到双引号 src；无 `<img>` / null / 空串返回 null。
 *
 * 生产件 `articleDateKey` / `articleThumbUrl` / `firstImageSrc` 为壳内私有纯函数，
 * 经 JDK 反射直调真实实现（仓内既有先例：VerticalFrozenApiContractTest 等），不引
 * Compose / Android 类型，不起 Robolectric。
 *
 * 未覆盖：`RssArticleThumb` 桥件内 override 尺寸下限 1px 钳制位于私有 `bindRssThumb`，
 * 形参持有 AppCompatImageView 与上下文密度，纯 JVM 无法直调；按规格不改生产结构，
 * 该钳制列入回执覆盖缺口。
 */
class RssArticleDateGroupContractTest {

    private val shellFacade: Class<*> =
        Class.forName("io.legado.app.ui.rss.article.ink.RssSortShellKt")

    private fun shellMethod(name: String, vararg params: Class<*>): Method =
        shellFacade.getDeclaredMethod(name, *params).apply { isAccessible = true }

    @Suppress("UNCHECKED_CAST")
    private fun articleDateKey(pubDate: String?): Pair<String, String> =
        shellMethod("articleDateKey", String::class.java)
            .invoke(null, pubDate) as Pair<String, String>

    private fun articleThumbUrl(article: RssArticle): String? =
        shellMethod("articleThumbUrl", RssArticle::class.java)
            .invoke(null, article) as String?

    private fun firstImageSrc(html: String?): String? =
        shellMethod("firstImageSrc", String::class.java)
            .invoke(null, html) as String?

    @Test
    fun `iso prefix date becomes group key and label`() {
        assertEquals(
            "2024-05-01" to "2024-05-01",
            articleDateKey("2024-05-01T10:00:00"),
        )
        assertEquals(
            "2024-05-02" to "2024-05-02",
            articleDateKey("2024/05/02 08:00:00"),
        )
    }

    @Test
    fun `rfc822 three formats normalize to iso date`() {
        assertEquals(
            "2024-05-01" to "2024-05-01",
            articleDateKey("Wed, 01 May 2024 10:00:00 +0800"),
        )
        assertEquals(
            "2024-05-01" to "2024-05-01",
            articleDateKey("Wed, 01 May 2024 10:00:00"),
        )
        assertEquals(
            "2024-05-01" to "2024-05-01",
            articleDateKey("Wed, 01 May 2024 10:00 +0800"),
        )
    }

    @Test
    fun `unparseable string keeps whole string and truncates label to twelve`() {
        val raw = "昨天深夜更新的那条订阅条目详情页"
        val (key, label) = articleDateKey(raw)

        assertEquals(raw, key)
        assertEquals(raw.take(12), label)
    }

    @Test
    fun `blank date falls back to unknown group`() {
        assertEquals("unknown" to "日期不详", articleDateKey(""))
        assertEquals("unknown" to "日期不详", articleDateKey(null))
        assertEquals("unknown" to "日期不详", articleDateKey("   "))
    }

    @Test
    fun `thumb url prefers image then description image then content image`() {
        assertEquals(
            "https://x/a.jpg",
            articleThumbUrl(
                RssArticle(
                    image = "https://x/a.jpg",
                    description = "<img src=\"https://x/b.jpg\">",
                    content = "<img src=\"https://x/c.jpg\">",
                ),
            ),
        )
        // image 为纯空白时按 isNotBlank 落空，回退 description 首图。
        assertEquals(
            "https://x/b.jpg",
            articleThumbUrl(
                RssArticle(
                    image = "  ",
                    description = "<img src=\"https://x/b.jpg\">",
                    content = "<img src=\"https://x/c.jpg\">",
                ),
            ),
        )
        assertEquals(
            "https://x/c.jpg",
            articleThumbUrl(
                RssArticle(
                    image = null,
                    description = "正文无图",
                    content = "<img src=\"https://x/c.jpg\">",
                ),
            ),
        )
    }

    @Test
    fun `thumb url null when every source is blank`() {
        assertNull(
            articleThumbUrl(RssArticle(image = null, description = null, content = null)),
        )
        assertNull(
            articleThumbUrl(RssArticle(image = "", description = "", content = "")),
        )
    }

    @Test
    fun `first image src extracts quoted src and misses absent or blank html`() {
        assertEquals(
            "https://x/1.jpg",
            firstImageSrc("<p><img src=\"https://x/1.jpg\" alt=\"x\"></p>"),
        )
        assertNull(firstImageSrc("<p>这段正文没有图片</p>"))
        assertNull(firstImageSrc(null))
        assertNull(firstImageSrc(""))
    }
}
