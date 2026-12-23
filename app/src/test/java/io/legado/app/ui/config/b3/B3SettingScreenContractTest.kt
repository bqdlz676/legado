package io.legado.app.ui.config.b3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B3 设置主屏 · 屏幕契约源码级断言（纯 JVM，不起 Application / Compose 宿主）。
 *
 * 覆盖四条接线闸：
 *  1. 壳接线：主壳「我的」页挂 [B3SettingHost]，宿主桥接层装配 [B3SettingScreen]；
 *  2. 四档枚举：[B3VisualState] READY / LOADING / EMPTY / ERROR 齐备，屏幕逐档分派；
 *  3. 原控件引用：开关 / 取值 / 三族导航 / 备份工具 / 诊断 / 说明六类行与四类弹层在屏内有引用；
 *  4. 搜索命中路径：过滤纯函数空 query 零过滤、大小写不敏感子串命中、无命中整组裁剪。
 *
 * 字面量逐字抄自生产源（Groups 装配行标题 / 键位），不在测试内自造第二套文案口径。
 */
class B3SettingScreenContractTest {

    // ── 1. 壳接线 ──────────────────────────────────────────────────────────────

    @Test
    fun `宿主桥接层装配纯屏幕`() {
        val host = source("src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt")
        assertTrue("宿主须把状态下发 B3SettingScreen", host.contains("B3SettingScreen("))
        assertTrue("宿主 state 组装入口保留", host.contains("B3SettingUiState("))
    }

    @Test
    fun `主壳第三槽挂载设置宿主`() {
        val profile = source("src/main/java/io/legado/app/ui/main/my/MyProfileScreen.kt")
        assertTrue("我的页须引用 B3SettingHost", profile.contains("B3SettingHost("))
    }

    // ── 2. 四档枚举 ────────────────────────────────────────────────────────────

    @Test
    fun `四档画面枚举齐备`() {
        val state = source("src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt")
        assertTrue(state.contains("enum class B3VisualState"))
        assertTrue(state.contains("READY"))
        assertTrue(state.contains("LOADING"))
        assertTrue(state.contains("EMPTY"))
        assertTrue(state.contains("ERROR"))
    }

    @Test
    fun `屏幕按四档分派画面`() {
        val screen = source("src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt")
        assertTrue(screen.contains("B3VisualState.READY"))
        assertTrue(screen.contains("B3VisualState.LOADING"))
        assertTrue(screen.contains("B3VisualState.EMPTY"))
        assertTrue(screen.contains("B3VisualState.ERROR"))
    }

    // ── 3. 原控件引用 ──────────────────────────────────────────────────────────

    @Test
    fun `设置行在屏内有引用含字体预览行`() {
        val screen = source("src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt")
        val groups = source("src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt")
        assertTrue(screen.contains("B3SwitchRow"))
        assertTrue(screen.contains("B3ValueRow"))
        assertTrue(screen.contains("B3PanelRow"))
        assertTrue(screen.contains("B3BackupToolRow"))
        assertTrue(screen.contains("B3DiagPanelRow"))
        assertTrue(screen.contains("B3InfoRow"))
        assertTrue(screen.contains("B3FontPreviewRow"))
        assertTrue(groups.contains("B3FontPreviewRow"))
    }

    @Test
    fun `阅读字体三选项对齐规格文案落盘值与预览样文`() {
        val state = source("src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt")
        val models = source("src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt")
        assertTrue(state.contains("\"Noto Serif SC\""))
        assertTrue(state.contains("\"霞鹜文楷\""))
        assertTrue(state.contains("\"志安瘦金体\""))
        assertTrue(state.contains("b3FontValues"))
        assertTrue(models.contains("b3NormalizeFontPreset"))
        assertTrue(models.contains("B3_PREVIEW_EXCERPT"))
        assertTrue(models.contains("首次选择时下载"))
    }

    @Test
    fun `四类弹层与搜索条在屏内有引用`() {
        val screen = source("src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt")
        assertTrue(screen.contains("InkSearchField"))
        assertTrue(screen.contains("TextEditSheet"))
        assertTrue(screen.contains("NumberPickerSheet"))
        assertTrue(screen.contains("ListPickSheet"))
        assertTrue(screen.contains("ConfirmSheet"))
    }

    @Test
    fun `分组磨砂面板与暖金描边走组件 token 槽`() {
        val screen = source("src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt")
        assertTrue(screen.contains("FrostPanel"))
        assertTrue(screen.contains("ComponentTokens.borderWidth"))
        assertTrue(screen.contains("palette.gold1"))
        assertTrue(screen.contains("ComponentTokens.sheetRadius"))
        assertTrue(screen.contains("ComponentSystemParams.MIN_TOUCH_TARGET_DP"))
    }

    @Test
    fun `搜索条与分组标题正文回字体族槽`() {
        val controls = source("src/main/java/io/legado/app/ui/config/settings/SettingControls.kt")
        assertTrue(controls.contains("InkFonts.composeFamily"))
    }

    // ── 3.5 WebDAV 测试连接成功态圆点接线闸 ───────────────────────────────────

    @Test
    fun `WebDav 测试连接成功态挂暖金圆点`() {
        val state = source("src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt")
        val models = source("src/main/java/io/legado/app/ui/config/b3/B3SettingModels.kt")
        val groups = source("src/main/java/io/legado/app/ui/config/b3/B3SettingGroups.kt")
        val screen = source("src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt")
        val host = source("src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt")
        val card = source("src/main/java/io/legado/app/ui/card/SettingRowCard.kt")
        val tokens = source("src/main/java/io/legado/app/ui/card/CardTokens.kt")
        assertTrue(state.contains("webDavTestSuccess"))
        assertTrue(models.contains("statusDot: Boolean = false"))
        assertTrue(groups.contains("statusDot = state.webDavTestSuccess"))
        assertTrue(screen.contains("statusDot = row.statusDot"))
        assertTrue(host.contains("webDavTestSuccess = ok"))
        assertTrue(card.contains("statusDot: Boolean = false"))
        assertTrue(tokens.contains("statusDotSize"))
    }

    // ── 3.6 WebDav 凭据变更后旧测试结论复位闸 ─────────────────────────────────

    @Test
    fun `保存 WebDav 凭据后复位旧测试结论`() {
        val host = source("src/main/java/io/legado/app/ui/config/b3/B3SettingHost.kt")
        assertTrue(host.contains("SaveWebDavUrl"))
        assertTrue(host.contains("SaveWebDavAccount"))
        assertTrue(host.contains("SaveWebDavPassword"))
        // 凭据变更后上一次测试结论对新凭据失效：摘要回落未测试空态，成功圆点压回 false。
        assertTrue(host.contains("webDavTestSummary = null"))
        assertTrue(host.contains("webDavTestSuccess = false"))
    }

    // ── 3.7 成功状态点读屏语义标注闸 ──────────────────────────────────────────

    @Test
    fun `成功状态点挂读屏成功描述`() {
        val card = source("src/main/java/io/legado/app/ui/card/SettingRowCard.kt")
        assertTrue(card.contains("semantics { stateDescription = \"成功\" }"))
        assertTrue(card.contains("stateDescription = \"成功\""))
    }

    // ── 4. 搜索命中路径（纯函数实跑） ──────────────────────────────────────────

    private fun sampleGroups(): List<B3SettingGroup> = listOf(
        B3SettingGroup(
            title = "外观",
            rows = listOf(
                B3ValueRow(
                    title = "主题模式",
                    summary = "亮色主题",
                    keywords = listOf("theme"),
                    onClick = {},
                ),
                B3SwitchRow(key = "fontScale", title = "字体大小", summary = "10"),
            ),
        ),
        B3SettingGroup(
            title = "备份与云同步",
            rows = listOf(
                B3ValueRow(
                    title = "WebDav 服务器地址",
                    summary = null,
                    keywords = listOf("webdav", "url"),
                    onClick = {},
                ),
            ),
        ),
    )

    @Test
    fun `空 query 零过滤原分组原顺序保留`() {
        val groups = sampleGroups()
        assertEquals(groups.size, filterB3Groups(groups, "").size)
        assertEquals(groups.size, filterB3Groups(groups, "   ").size)
    }

    @Test
    fun `子串命中标题保留对应行与组`() {
        val filtered = filterB3Groups(sampleGroups(), "主题")
        assertEquals(1, filtered.size)
        assertEquals("外观", filtered.first().title)
        assertEquals(1, filtered.first().rows.size)
    }

    @Test
    fun `无命中整组裁剪落空档`() {
        val filtered = filterB3Groups(sampleGroups(), "zzz-no-match")
        assertTrue(filtered.isEmpty())
        assertTrue(!b3GroupsHaveMatch(sampleGroups(), "zzz-no-match"))
    }

    // ── 源文件读取：兼容 app 模块根与仓根两种测试工作目录。 ─────────────────────

    private fun source(pathInApp: String): String {
        val file = listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
        return file.readText(Charsets.UTF_8)
    }
}
