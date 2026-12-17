package io.legado.app.ui.config.b3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 墨水屏「关粒子 / 关 3D」降级态契约测试（纯 JVM，无 Android / Compose 依赖）。
 *
 * 覆盖：
 * - AppConfig.no3D 访问器缺省回落 false（源码契约，防懒读改造把回落表达式丢成硬编码）；
 * - [B3EInkState] 摘要罗列已生效降级项（含关粒子 / 关 3D），四项相互独立、不绑主开关；
 * - 全关显「标准模式」，计数为 0。
 *
 * 注：选项真键 / landed 断言由 [B3SettingModelsTest] 同名单测收口，本件不重复。
 */
class B3EInkRowsContractTest {

    @Test
    fun `no3D accessor falls back to false when preference missing`() {
        val source = readProjectFile(
            "app/src/main/java/io/legado/app/help/config/AppConfig.kt"
        )
        assertTrue(source.contains("getPrefBoolean(PreferKey.no3D, false)"))
    }

    @Test
    fun `state summary lists active particle and threeD degradations`() {
        val disabled = B3EInkState(
            animDisabled = false,
            particlesDisabled = true,
            threeDDisabled = true,
            grayPalette = false,
        )
        assertEquals(2, disabled.degradedCount)
        assertTrue(disabled.summary.contains("关粒子"))
        assertTrue(disabled.summary.contains("关 3D"))

        val standard = B3EInkState(
            animDisabled = false,
            particlesDisabled = false,
            threeDDisabled = false,
            grayPalette = false,
        )
        assertEquals("标准模式", standard.summary)
        assertEquals(0, standard.degradedCount)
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
