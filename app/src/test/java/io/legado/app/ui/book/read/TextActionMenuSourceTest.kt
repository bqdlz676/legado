package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 选区动作气泡定位契约（Compose 重写后口径）。
 *
 * 旧壳：`TextActionMenu`（PopupWindow）+ `ReadBookActivity` 根视图高度口径，随旧横排阅读通道
 * 拆除。定位能力保留在纯函数层 [io.legado.app.ui.book.read.ink.BubblePlacer]，宿主自绘气泡
 * [InkBubble] 测量自身尺寸后把锚点 / 宽高 / 壳尺寸灌入定位器。断言强度对齐旧测试：
 * 气泡默认贴原字行上方、上方放不下翻下方；纵向坐标按壳可用高度夹取，不取导航栏高度。
 */
class TextActionMenuSourceTest {

    @Test
    fun `selection popup stays bottom anchored above selected text`() {
        val placer = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/BubblePlacement.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 气泡默认贴原字行上方：行顶 - 间距 - 气泡高；翻下方时贴行底 + 间距。
        assertTrue(placer.contains("val aboveY = anchor.lineTopY - gapPx - bubbleH"))
        assertTrue(placer.contains("val belowY = anchor.lineBottomY + gapPx"))
        // 上方放不下才翻下方；两侧都放不下优先下方再夹回安全区。
        assertTrue(placer.contains("val aboveFits = aboveY >= topSafePx"))
        assertTrue(placer.contains("val belowFits = belowY <= belowMaxY"))
        // 尖角水平中心对准原字中心，越界夹在屏内。
        assertTrue(placer.contains("clamp(anchor.centerX, marginPx + arrowHalf, viewW - marginPx - arrowHalf)"))

        val bubble = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        // 宿主把锚点 / 实测尺寸 / 壳尺寸交给定位器；气泡尺寸由 onSizeChanged 实测得到，
        // 不允许旧 PopupWindow 那种先 measure 内容视图再摆位的旁路。
        assertTrue(bubble.contains("BubblePlacer.place("))
        assertTrue(bubble.contains("anchor = anchor,"))
        assertTrue(bubble.contains("bubbleH = bubbleSize.height.toFloat()"))
        assertTrue(bubble.contains("onSizeChanged { bubbleSize = it }"))
        assertFalse(bubble.contains("contentView.measure("))
        assertFalse(bubble.contains("contentView.measuredHeight"))
    }

    @Test
    fun `reader popups use the popup window coordinate height`() {
        val placer = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/BubblePlacement.kt"
        ).readText()
        val bubble = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt"
        ).readText()

        // 下方最大可用 Y 按壳高度减去底部保留区与气泡高，不取导航栏高度。
        assertTrue(placer.contains("val belowMaxY = viewH - bottomReservedPx - bubbleH"))
        assertTrue(placer.contains("else -> min(max(belowY, topSafePx), belowMaxY)"))
        // 壳高度来自 Compose 约束 maxHeight（等价旧 rootView.height 口径），不叠 root.height。
        assertTrue(bubble.contains("val viewH = with(density) { maxHeight.toPx() }"))
        assertFalse(bubble.contains("navigationBar.height"))
        assertFalse(bubble.contains("root.height +"))
    }

    private fun projectFile(pathInApp: String): File {
        return sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Project file not found: $pathInApp")
    }
}
