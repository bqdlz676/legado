package io.legado.app.help.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AppConfig 懒读改造契约测试：钉住 27 个原 eager 字段改造后的默认值表达式不漂移，
 * 且不再以属性初始器形式在对象首次触碰时批量读 SP。
 *
 * 说明：AppConfig 绑定 splitties appCtx（Android 上下文），普通 JVM 单测无法实例化；
 * 默认值语义由源码契约收口，懒读委托的运行时行为另见 [LazyPrefTest]。
 */
class AppConfigLazyDefaultsContractTest {

    private val source = readProjectFile(
        "app/src/main/java/io/legado/app/help/config/AppConfig.kt"
    )

    /** 基线 a31d8c3bba 各字段默认值表达式（改造后 getter 内必须原样保留）。 */
    private val baselineDefaults = listOf(
        "getPrefBoolean(PreferKey.antiAlias, false)",
        "getPrefUserAgent()",
        "getPrefString(PreferKey.customHosts)",
        "getPrefInt(PreferKey.editTheme, 0)",
        "getPrefInt(PreferKey.editThemeDark, 0)",
        "getPrefBoolean(PreferKey.editTemeAuto, false)",
        "getPrefString(PreferKey.themeMode) == \"3\"",
        "getPrefInt(PreferKey.clickActionTL, 2)",
        "getPrefInt(PreferKey.clickActionTC, 2)",
        "getPrefInt(PreferKey.clickActionTR, 1)",
        "getPrefInt(PreferKey.clickActionML, 2)",
        "getPrefInt(PreferKey.clickActionMC, 0)",
        "getPrefInt(PreferKey.clickActionMR, 1)",
        "getPrefInt(PreferKey.clickActionBL, 2)",
        "getPrefInt(PreferKey.clickActionBC, 1)",
        "getPrefInt(PreferKey.clickActionBR, 1)",
        "getPrefString(PreferKey.themeMode, \"0\")",
        "getPrefBoolean(PreferKey.useDefaultCover, false)",
        "getPrefBoolean(PreferKey.optimizeRender, false)",
        "getPrefBoolean(PreferKey.recordLog, false)",
        "getPrefBoolean(PreferKey.recordHttpLog, false)",
        "getPrefInt(PreferKey.editFontScale, 16)",
        "getPrefInt(PreferKey.editNonPrintable, 0)",
        "getPrefBoolean(PreferKey.editAutoWrap, true)",
        "getPrefBoolean(PreferKey.editAutoComplete, true)",
        "getPrefInt(PreferKey.showBoardLine, 1).coerceIn(1, 5)",
        "getPrefBoolean(PreferKey.adaptSpecialStyle, true)",
    )

    /** 基线 eager 初始器声明（改造后不得残留）。 */
    private val eagerDeclarations = listOf(
        "var useAntiAlias = appCtx",
        "var userAgent: String = getPrefUserAgent()",
        "var customHosts = appCtx",
        "var editTheme = appCtx",
        "var editThemeDark = appCtx",
        "var editTemeAuto = appCtx",
        "var isEInkMode = appCtx",
        "var clickActionTL = appCtx",
        "var clickActionTC = appCtx",
        "var clickActionTR = appCtx",
        "var clickActionML = appCtx",
        "var clickActionMC = appCtx",
        "var clickActionMR = appCtx",
        "var clickActionBL = appCtx",
        "var clickActionBC = appCtx",
        "var clickActionBR = appCtx",
        "var themeMode = appCtx",
        "var useDefaultCover = appCtx",
        "var optimizeRender = CanvasRecorderFactory.isSupport",
        "var recordLog = appCtx",
        "var recordHttpLog = appCtx",
        "var editFontScale = appCtx",
        "var editNonPrintable = appCtx",
        "var editAutoWrap = appCtx",
        "var editAutoComplete = appCtx",
        "var showBoardLine = appCtx",
        "var adaptSpecialStyle = appCtx",
    )

    @Test
    fun `converted fields keep baseline default expressions`() {
        baselineDefaults.forEach { expression ->
            assertTrue("缺少默认值表达式：$expression", source.contains(expression))
        }
    }

    @Test
    fun `converted fields are no longer eager initialized`() {
        eagerDeclarations.forEach { declaration ->
            assertFalse("残留 eager 初始器：$declaration", source.contains(declaration))
        }
    }

    @Test
    fun `twenty six mutable fields are wired through lazy pref delegate`() {
        // 27 个原 eager 字段中：26 个可变字段走 LazyPref；isEInkMode 为 themeMode 派生只读值。
        assertEquals(26, source.split("= LazyPref(").size - 1)
    }

    @Test
    fun `isEInkMode stays derived val without own persistence write`() {
        assertTrue(source.contains("val isEInkMode: Boolean"))
        assertFalse(source.contains("var isEInkMode"))
    }

    private fun readProjectFile(path: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        return generateSequence(File(userDir)) { it.parentFile }
            .map { File(it, path) }
            .first { it.isFile }
            .readText()
            .replace("\r\n", "\n")
    }
}
