package io.legado.app.ui.book.info

import io.legado.app.ui.components.contract.ComponentSystemParams
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书情页视觉守卫（Compose 源码断言，纯 JVM）。
 *
 * 背景：上一单把旧 View 布局换成 Compose 装配时，退役了四个旧 XML 测试（BookInfoIconLayoutTest /
 * BookInfoShelfActionStyleTest / BookIntroCollapseTest 的 XML 守卫 / LabelsBarLayoutTest），其中几何与配色
 * 守卫（图标尺寸、48dp 触达区、圆角半径、按钮/底栏/简介区配色槽、折叠态文案）需要等值迁回 Compose 屏。
 *
 * 断言纪律（见规格切片-04 组件系统 / 切片-16 配色）：
 *  - 几何：圆角 / 触达区只引用生产常量名（CardTokens / ComponentTokens / ComponentSystemParams），
 *    测试里不新写一份数字副本；封面尺寸由生产源码自取自比。
 *  - 配色：只断言屏源码出现 palette 槽名（bgSurface / brandGold / colorGlow …），不断言具体 hex。
 *  - 折叠态：保留箭头朝向 / 文案切换的行为断言。
 */
class BookInfoVisualGuardTest {

    private val screen = readProjectFile(
        "src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt"
    )
    private val inkButton = readProjectFile(
        "src/main/java/io/legado/app/ui/components/InkButton.kt"
    )
    private val activity = readProjectFile(
        "src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt"
    )

    // ---------------------------------------------------------------- 圆角半径（token 名锚点）

    @Test
    fun `cover corner radius delegates to CardTokens cardRadius`() {
        assertTrue(
            "封面圆角必须引用 CardTokens.cardRadius，不许在屏内写半径数字副本",
            screen.contains("RoundedCornerShape(CardTokens.cardRadius)"),
        )
    }

    @Test
    fun `origin tag corner radius delegates to ComponentTokens chipRadius`() {
        assertTrue(
            "来源窄签圆角必须引用 ComponentTokens.chipRadius",
            screen.contains("RoundedCornerShape(ComponentTokens.chipRadius)"),
        )
    }

    @Test
    fun `secondary entry chip corner radius delegates to ComponentTokens buttonRadius`() {
        assertTrue(
            "次阶入口 chip 圆角必须引用 ComponentTokens.buttonRadius",
            screen.contains("RoundedCornerShape(ComponentTokens.buttonRadius)"),
        )
    }

    @Test
    fun `primary button corner radius delegates to ComponentTokens buttonRadius`() {
        assertTrue(
            "暖金主按钮圆角必须引用 ComponentTokens.buttonRadius",
            screen.contains(".clip(RoundedCornerShape(ComponentTokens.buttonRadius))"),
        )
    }

    @Test
    fun `bottom bar shape delegates to ComponentTokens sheetRadius`() {
        assertTrue(
            "底栏 FrostPanel 顶部圆角必须引用 ComponentTokens.sheetRadius",
            screen.contains("topStart = ComponentTokens.sheetRadius") &&
                screen.contains("topEnd = ComponentTokens.sheetRadius"),
        )
    }

    // ---------------------------------------------------------------- 触达区（合同常量）

    @Test
    fun `touch floor contract constant stays at platform minimum`() {
        // 触达下限的唯一数值源在 ComponentSystemParams；测试只对照合同，不复制一份 48dp 几何。
        assertTrue(
            "触达下限不得低于平台最小触达目标",
            ComponentSystemParams.MIN_TOUCH_TARGET_DP >= 48,
        )
    }

    @Test
    fun `InkButton minimum touch target uses contract constant`() {
        assertTrue(
            "InkButton 触达区必须引用 ComponentSystemParams.MIN_TOUCH_TARGET_DP",
            inkButton.contains("heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)"),
        )
    }

    @Test
    fun `GoldButton minimum touch target uses contract constant`() {
        assertTrue(
            "暖金主按钮触达区必须引用 ComponentSystemParams.MIN_TOUCH_TARGET_DP",
            screen.contains("heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)"),
        )
    }

    @Test
    fun `intro collapse toggle minimum touch target uses contract constant`() {
        assertTrue(
            "简介折叠开关触达区必须引用 ComponentSystemParams.MIN_TOUCH_TARGET_DP",
            screen.contains(
                "modifier = Modifier.heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)",
            ),
        )
    }

    // ---------------------------------------------------------------- 配色槽名（不断言 hex）

    @Test
    fun `page background uses bgPage slot`() {
        assertTrue("页面底必须走 ComponentTokens.bgPage 槽", screen.contains("ComponentTokens.bgPage"))
    }

    @Test
    fun `secondary button container uses bgSurface with divider border`() {
        assertTrue(
            "次按钮（书架）容器底必须走 ComponentTokens.bgSurface 槽",
            inkButton.contains("container = ComponentTokens.bgSurface"),
        )
        assertTrue(
            "次按钮描边必须走 ComponentTokens.colorDivider 槽",
            inkButton.contains("border = ComponentTokens.colorDivider"),
        )
    }

    @Test
    fun `primary button solid background uses brandGold slot`() {
        assertTrue(
            "主按钮（阅读）实心底必须走 ComponentTokens.brandGold 槽",
            screen.contains("ComponentTokens.brandGold"),
        )
    }

    @Test
    fun `secondary entry chip background uses colorGlow and text stoneBlue`() {
        assertTrue(
            "次阶芯片底必须走 ComponentTokens.colorGlow 槽",
            screen.contains("ComponentTokens.colorGlow"),
        )
        assertTrue(
            "芯片文字必须走 ComponentTokens.stoneBlue 槽",
            screen.contains("ComponentTokens.stoneBlue"),
        )
    }

    @Test
    fun `origin tag background bgSurface and text stoneBlue`() {
        val originTag = screen.substringAfter("private fun OriginTag").substringBefore("private fun KindRow")
        assertTrue("来源窄签底必须走 ComponentTokens.bgSurface 槽", originTag.contains("ComponentTokens.bgSurface"))
        assertTrue("来源窄签字必须走 ComponentTokens.stoneBlue 槽", originTag.contains("ComponentTokens.stoneBlue"))
    }

    @Test
    fun `intro toggle text uses brandGoldDeep`() {
        assertTrue(
            "折叠开关文字必须走加深金 ComponentTokens.brandGoldDeep 槽",
            screen.contains("ComponentTokens.brandGoldDeep"),
        )
    }

    @Test
    fun `title textPrimary and meta textSecondary`() {
        assertTrue("书名必须走 ComponentTokens.textPrimary 槽", screen.contains("ComponentTokens.textPrimary"))
        assertTrue("元信息行必须走 ComponentTokens.textSecondary 槽", screen.contains("ComponentTokens.textSecondary"))
    }

    // ---------------------------------------------------------------- 折叠态行为

    @Test
    fun `toggle label switches between collapse and expand by introExpanded`() {
        assertTrue(
            "展开态显示收起文案、折叠态显示展开文案",
            screen.contains("if (ui.introExpanded) labels.introCollapse else labels.introExpand"),
        )
    }

    @Test
    fun `activity flips introExpanded on toggle`() {
        assertTrue("点击折叠开关必须翻转 introExpanded", activity.contains("introExpanded = !introExpanded"))
    }

    // ---------------------------------------------------------------- 几何 · 尺寸 / 布局

    @Test
    fun `cover size declared on screen and kept self-consistent`() {
        // 尺寸由生产源码自取自比，测试不内嵌一份宽高副本。
        val match = Regex("\\.size\\(width = (\\d+)\\.dp, height = (\\d+)\\.dp\\)")
            .find(screen)
        assertTrue("封面必须在屏内声明尺寸", match != null)
        val width = match!!.groupValues[1].toInt()
        val height = match.groupValues[2].toInt()
        assertTrue("封面高宽比应在竖版书封合理区间（高大于宽）", height > width)
    }

    @Test
    fun `meta and chip rows use 8dp arrangement spacing`() {
        assertTrue("元信息行间距必须为 8dp", screen.contains("verticalArrangement = Arrangement.spacedBy(8.dp)"))
        assertTrue("标签 / 芯片行间距必须为 8dp", screen.contains("horizontalArrangement = Arrangement.spacedBy(8.dp)"))
    }

    @Test
    fun `label rows fill width and no horizontal scroll ancestor`() {
        assertTrue("标签行必须占满宽度", screen.contains("fillMaxWidth"))
        assertFalse("Compose 屏不得残留旧横向滚动祖先", screen.contains("HorizontalScrollView"))
    }

    @Test
    fun `label row cross axis centers chips`() {
        val kindRow = screen.substringAfter("private fun KindRow").substringBefore("private fun IntroBlock")
        assertTrue(
            "标签行交叉轴必须居中对齐（对应旧 flexbox alignItems=center）",
            kindRow.contains("verticalAlignment = Alignment.CenterVertically"),
        )
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(File(pathInApp), File("app/$pathInApp"))
        return candidates.first { it.isFile }.readText()
    }
}
