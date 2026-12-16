package io.legado.app.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 落文 · 阅读字号「显式改过」持久化标志接线守卫（纯 JVM，不引 Android / Compose 依赖）。
 *
 * 收口点：配置层 ReadBookConfig 新增独立 SP 布尔标志；用户字号回调置 true；竖排消费点引用该标志；
 * 标志不并入 Config JSON 备份体。本测试读源码文本钉死接线，防止后续重构把标志漏接或并进备份口径。
 */
class TextSizeExplicitFlagContractTest {

    private val root = repositoryRoot()

    private val configSource = file(
        "app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
    ).readText()
    private val controllerSource = file(
        "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt"
    ).readText()
    private val typographyPanelSource = file(
        "app/src/main/java/io/legado/app/ui/book/read/typography/TypographyPanel.kt"
    ).readText()
    private val styleDialogSource = file(
        "app/src/main/java/io/legado/app/ui/book/read/config/ReadStyleDialog.kt"
    ).readText()

    @Test
    fun `配置层声明独立 SP 布尔标志 且经 get 和 putPrefBoolean 接线`() {
        // 字面量键与竖排开关同键族，独立布尔，不挂 PreferKey 既有键族。
        assertTrue(configSource.contains("\"readTextSizeExplicitSet\""))
        assertTrue(configSource.contains("var textSizeExplicitlySet: Boolean"))
        assertTrue(configSource.contains("appCtx.getPrefBoolean(PREF_TEXT_SIZE_EXPLICIT_SET, false)"))
        assertTrue(configSource.contains("appCtx.putPrefBoolean(PREF_TEXT_SIZE_EXPLICIT_SET, value)"))
    }

    @Test
    fun `竖排消费点引用显式标志 作为自定义判定输入`() {
        assertTrue(controllerSource.contains("explicitlySet = ReadBookConfig.textSizeExplicitlySet"))
    }

    @Test
    fun `两处用户字号回调均置标志为真`() {
        // 新壳 Compose 排版面板（活路径）。
        assertTrue(typographyPanelSource.contains("ReadBookConfig.textSizeExplicitlySet = true"))
        // 旧壳字号滑杆回调（当前委派 Compose，保留语义，防重接漏置位）。
        assertTrue(styleDialogSource.contains("ReadBookConfig.textSizeExplicitlySet = true"))
    }

    @Test
    fun `标志不并入 Config 备份 JSON 序列化体`() {
        // 备份 / 导出走 Config 数据类与其 map 序列化（形如 "textSize" to textSize）；
        // 显式标志只落本地 SP，不进该 JSON 映射字段。
        assertFalse(configSource.contains("\"textSizeExplicitlySet\" to"))
    }

    private fun file(path: String) = File(root, path)

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
