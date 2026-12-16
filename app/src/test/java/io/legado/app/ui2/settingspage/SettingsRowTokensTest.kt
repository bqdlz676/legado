package io.legado.app.ui2.settingspage

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.contract.ComponentSystemParams
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 设置行版式 token 单源单测（切片-25 §十二「设置行卡片」:56）。
 *
 * 纯 JVM：只断言生产常量 [SettingsRowTokens] 与其转发的共享真值，测试内不另写一份数字副本。
 * 规格原文：docs/落文-规格切片/切片-25-卡片设计规格.md:56
 * 「每行 48dp：标题竖排 14sp 墨色 + 当前值 12sp 石青 + 箭头；分组间隔 16dp」。
 */
class SettingsRowTokensTest {

    @Test
    fun `行高恒为四十八 dp 并复用触控下限常量`() {
        assertEquals(48, SettingsRowTokens.ROW_HEIGHT_DP)
        // 48dp 真值只在 ComponentSystemParams 登记一处，设置行不得自造第二份。
        assertEquals(ComponentSystemParams.MIN_TOUCH_TARGET_DP, SettingsRowTokens.ROW_HEIGHT_DP)
    }

    @Test
    fun `分组间隔恒为十六 dp 并复用共享间距 XL 档`() {
        assertEquals(16, SettingsRowTokens.GROUP_GAP_DP)
        assertEquals(ComponentPalette.SPACE_XL_DP, SettingsRowTokens.GROUP_GAP_DP)
    }

    @Test
    fun `标题字号十四 sp 当前值字号十二 sp`() {
        assertEquals(14, SettingsRowTokens.TITLE_FONT_SP)
        assertEquals(12, SettingsRowTokens.VALUE_FONT_SP)
    }
}
