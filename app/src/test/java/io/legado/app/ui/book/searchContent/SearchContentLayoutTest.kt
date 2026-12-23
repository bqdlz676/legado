package io.legado.app.ui.book.searchContent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 正文搜索结果行契约测试（Compose 重写后口径）。
 *
 * 旧布局 item_search_list.xml 已拆除；断言指向 SearchContentScreen.kt 的 ResultRow 行件与
 * 组件令牌（ComponentTokens）。旧 CardView 平卡 / 文本约束口径由 ResultRow 修饰符链承接。
 */
class SearchContentLayoutTest {

    @Test
    fun searchResultTextIsConstrainedAcrossParentWidth() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 迁移前（item_search_list.xml TextView）：宽 0dp 约束到父宽、高 wrap、singleLine=false、
        // 14sp、start/end 约束到 parent、无右约束。
        // 迁移后（ResultRow）：Row fillMaxWidth 横贯父宽；BasicText(annotated) 多行
        // （章节名 / 正文间 append("\n")），正文结果文字号 13sp（旧 14sp 为排版档位刷新）。
        val rowStart = screen.indexOf("private fun ResultRow(")
        assertTrue(rowStart >= 0)
        val rowEnd = screen.indexOf("private fun buildResultAnnotated", rowStart)
        assertTrue(rowEnd > rowStart)
        val row = screen.substring(rowStart, rowEnd)
        assertTrue(row.contains(".fillMaxWidth()"))
        assertTrue(row.contains("BasicText(text = annotated)"))
        assertFalse(row.contains("singleLine = true"))

        val annotated = screen.substring(rowEnd)
        assertTrue(annotated.contains("append(\"\\n\")"))
        assertTrue(annotated.contains("fontSize = 13.sp"))
    }

    @Test
    fun searchResultItemUsesFlatClickableCard() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 迁移前（item_search_list.xml CardView）：match_parent 宽 / wrap 高、Start/End 10dp、
        // Top/Bottom 3dp、selectableItemBackground 前景、background_card、圆角 8dp、elevation 0dp、
        // 内距 12dp、内容可点背景。
        // 迁移后（ResultRow）：fillMaxWidth 平卡、bgSurface 底色、cardRadius 圆角、clickable 可点
        // 反馈、无 elevation（平卡）、内距 14/10dp；行间距由 LazyColumn spacedBy(spaceXs) 承接。
        val rowStart = screen.indexOf("private fun ResultRow(")
        val rowEnd = screen.indexOf("private fun buildResultAnnotated", rowStart)
        val row = screen.substring(rowStart, rowEnd)
        assertTrue(row.contains(".fillMaxWidth()"))
        assertTrue(row.contains(".clip(RoundedCornerShape(ComponentTokens.cardRadius))"))
        assertTrue(row.contains(".background(ComponentTokens.bgSurface)"))
        assertTrue(row.contains(".clickable(onClick = onClick)"))
        assertTrue(row.contains(".padding(horizontal = 14.dp, vertical = 10.dp)"))
        assertFalse(row.contains(".elevation("))

        // 旧卡片 Start/End/Top/Bottom 边距收口到列表排布间距。
        assertTrue(screen.contains("Arrangement.spacedBy(ComponentTokens.spaceXs)"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SCREEN_PATH =
            "app/src/main/java/io/legado/app/ui/book/searchContent/SearchContentScreen.kt"
    }
}
