package io.legado.app.ui.config.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 无障碍 / 权限计划两入口注册点收口断言（纯 JVM，无 Compose / Android 依赖）。
 *
 * 断言链路（读既有注册文件源码，证明注册点真实指向面板）：
 *  - OtherSection 注册行 `ValueRow(...)` 赋值目标枚举常量；
 *  - 同文件分派 `when` 把该枚举常量映射到对应面板 Composable；
 *  - 面板 Composable 内部把状态委托给对应桥，桥再单向调 core Host。
 * 新增入口时必须同时补注册行、分派分支与面板桥，缺一侧即变红。
 */
class A11yPermPlanRegistrationTest {

    private fun resolveFile(relative: String): File =
        listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve(relative)

    private fun sectionSource(): String =
        resolveFile("io/legado/app/ui/config/sections/OtherSection.kt").readText()

    private fun sheetSource(): String =
        resolveFile("io/legado/app/ui/config/preview/A11yPermPlanSheets.kt").readText()

    @Test
    fun `a11y row assigns check target and dispatch routes to a11y sheet`() {
        val section = sectionSource()

        // 注册行：标题字面量 + 目标枚举赋值落在同一 ValueRow 块内。
        val rowStart = section.indexOf("ValueRow(\"无障碍适配检查\"")
        assertTrue(rowStart >= 0)
        val rowBlock = section.substring(rowStart, section.indexOf("},", rowStart) + 2)
        assertTrue(rowBlock.contains("a11yPreviewTarget = A11yPreviewTarget.Check"))
        assertTrue(rowBlock.contains("a11yPreviewExit.open()"))

        // 分派：枚举常量映射到面板 Composable。
        val dispatch = section.substringAfter("A11yPreviewTarget.Check ->")
            .substringBefore("}")
        assertTrue(dispatch.contains("A11yCheckPreviewSheet("))
        assertTrue(dispatch.contains("a11yPreviewExit.beginExit()"))

        // 枚举声明仅一个 Check 分支，与分派穷尽对应。
        val enumBlock = section.substringAfter("private enum class A11yPreviewTarget")
            .substringBefore("}")
        assertTrue(enumBlock.contains("Check"))
        assertEquals(1, enumBlock.lines().count { it.trim() == "Check," })
    }

    @Test
    fun `permplan row assigns plan target and dispatch routes to permplan sheet`() {
        val section = sectionSource()

        val rowStart = section.indexOf("ValueRow(\"权限申请计划\"")
        assertTrue(rowStart >= 0)
        val rowBlock = section.substring(rowStart, section.indexOf("},", rowStart) + 2)
        assertTrue(rowBlock.contains("permPlanPreviewTarget = PermPlanPreviewTarget.Plan"))
        assertTrue(rowBlock.contains("permPlanPreviewExit.open()"))

        val dispatch = section.substringAfter("PermPlanPreviewTarget.Plan ->")
            .substringBefore("}")
        assertTrue(dispatch.contains("PermPlanPreviewSheet("))
        assertTrue(dispatch.contains("permPlanPreviewExit.beginExit()"))

        val enumBlock = section.substringAfter("private enum class PermPlanPreviewTarget")
            .substringBefore("}")
        assertTrue(enumBlock.contains("Plan"))
        assertEquals(1, enumBlock.lines().count { it.trim() == "Plan," })
    }

    @Test
    fun `sheets delegate state to their own bridges`() {
        val sheet = sheetSource()
        assertTrue(sheet.contains("fun A11yCheckPreviewSheet("))
        assertTrue(sheet.contains("val bridge = remember { A11yCheckPreviewBridge() }"))
        assertTrue(sheet.contains("fun PermPlanPreviewSheet("))
        assertTrue(sheet.contains("val bridge = remember { PermPlanPreviewBridge() }"))
    }

    @Test
    fun `bridges reference the core a11y and permplan hosts`() {
        val a11yBridge = resolveFile("io/legado/app/ui/config/preview/A11yCheckPreviewBridge.kt").readText()
        assertTrue(a11yBridge.contains("ReadabilityGuard.evaluate("))
        assertTrue(a11yBridge.contains("TouchTargetValidator.validate("))

        val permBridge = resolveFile("io/legado/app/ui/config/preview/PermPlanPreviewBridge.kt").readText()
        assertTrue(permBridge.contains("defaultTimingFor(kind)"))
        assertTrue(permBridge.contains("AskPolicy.decide("))
        assertTrue(permBridge.contains("DenyPick.pick("))
        assertTrue(permBridge.contains("DenyCopy.copy("))
    }
}
