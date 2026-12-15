package io.legado.app.ui2.sourcepage

import io.legado.app.core.host.SheetHostContract
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.HalfSheetAnchors
import io.legado.app.ui.components.HalfSheetParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书源详情 Sheet 容器守卫（切片-11 §5.1）。
 *
 * 两条线：
 *  1. 常量锚点：4dp 金杠、屏 ×60% 高度上限直接断言生产真值（HalfSheetParams / ComponentPalette /
 *     core 契约），测试内不复制第二份字面量；
 *  2. 源码守卫：`SourceDetailSheet` 必须接回既有 [io.legado.app.ui.components.InkHalfSheet] 容器，
 *     不得再自写遮罩、自画拖拽条、自钉高度上限。
 *
 * 规格原文：docs/落文-规格切片/切片-11-半屏Sheet.md:18
 * 「顶部 4dp 宽金色横杠（不是圆角条），两端各一粒金点；Sheet 背景 = 纸白 #F7F1E6 + 金色边框 1px；
 *  Sheet 最大高度 = 屏幕 × 60%；跟手下拉关闭」。
 */
class SourceDetailSheetContractTest {

    private val sheetSource = readProjectFile(
        "src/main/java/io/legado/app/ui2/sourcepage/view/SourceDetailSheet.kt"
    )

    // ── 常量锚点（断言生产真值，不写本地副本） ──

    @Test
    fun `金杠横杠高度恒为四 dp`() {
        assertEquals(4, HalfSheetParams.GRABBER_BAR_HEIGHT_DP)
        assertEquals(4, HalfSheetAnchors.GRABBER_BAR_HEIGHT_DP)
    }

    @Test
    fun `Sheet 最大高度恒为屏高百分之六十 三处真值一致`() {
        assertEquals(0.60f, ComponentPalette.SHEET_DETENT_MID, 1e-6f)
        assertEquals(0.60f, SheetHostContract.Contract.MAX_HEIGHT_FRACTION, 1e-6f)
        assertEquals(
            SheetHostContract.Contract.MAX_HEIGHT_FRACTION,
            HalfSheetAnchors.MAX_HEIGHT_FRACTION,
            1e-6f,
        )
    }

    // ── 源码守卫：调用方接回既有容器，不自写第二套 Sheet ──

    @Test
    fun `详情 Sheet 委托给既有 InkHalfSheet 容器`() {
        assertTrue(
            "书源详情必须复用 InkHalfSheet 容器",
            sheetSource.contains("InkHalfSheet("),
        )
    }

    @Test
    fun `详情 Sheet 不再自写遮罩与进退场动画`() {
        assertFalse("遮罩归容器，详情件不得再取 palette.scrim 自写遮罩", sheetSource.contains("palette.scrim"))
        assertFalse("进退场弹簧归容器，详情件不得再挂 AnimatedVisibility", sheetSource.contains("AnimatedVisibility"))
    }

    @Test
    fun `详情 Sheet 不自画拖拽条也不自钉高度上限`() {
        assertFalse("金杠 + 两端金点归容器，详情件不得自绘 Canvas 拖拽条", sheetSource.contains("Canvas("))
        assertFalse("60% 高度上限归容器，详情件不得再写 heightIn", sheetSource.contains("heightIn"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(File(pathInApp), File("app/$pathInApp"))
        return candidates.first { it.isFile }.readText()
    }
}
