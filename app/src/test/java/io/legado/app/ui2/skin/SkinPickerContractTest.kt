package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 皮肤选择页 / 预览卡源码级契约断言。
 *
 * 口径：纯 JVM 单测，不组合 Compose；运行期锁「注册表全量 = 内置清单」，
 * 源码层锁「卡数与清单一一对应、点选回调真实存在、取色只走 palette / ComponentTokens /
 * ComponentSystemParams、spring 参数复用皮肤 motion、不硬编码裸 hex」。
 */
class SkinPickerContractTest {

    private companion object {
        const val SCREEN_PATH = "src/main/java/io/legado/app/ui2/skin/compose/SkinPickerScreen.kt"
        const val CARD_PATH = "src/main/java/io/legado/app/ui2/skin/compose/SkinPreviewCard.kt"

        /** 裸 hex 色值：0xAARRGGBB / 0xRRGGBB / #RRGGBB，生产件内一律不许出现。 */
        val HEX_COLOR = Regex("(0x[0-9A-Fa-f]{6,8}|#[0-9A-Fa-f]{6,8})")
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).first { it.isFile }

    /** 只读代码行：剔除 KDoc / 行注释，避免注释里出现的标识符把断言误伤。 */
    private fun source(path: String): String =
        projectFile(path).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

    @Test
    fun `registry all equals builtin skin count`() {
        // 页面数据源是注册表；注册表全量必须与内置清单同数，不多不少。
        assertEquals(BuiltinSkins.all.size, SkinRegistry.all.size)
    }

    @Test
    fun `screen renders one preview card per registered skin`() {
        val screen = source(SCREEN_PATH)
        // 页面遍历注册表全量清单，不另存第二份硬编码皮肤清单。
        assertTrue(screen.contains("SkinRegistry.all"))
        // 清单 item 内只装配一个预览卡调用点，一套皮肤一张卡。
        assertEquals(1, Regex("SkinPreviewCard\\(").findAll(screen).count())
    }

    @Test
    fun `pick callback exists on screen and card`() {
        val screen = source(SCREEN_PATH)
        val card = source(CARD_PATH)
        // 页面对宿主暴露真实点选回调（SkinId），不是空 lambda 占位。
        assertTrue(screen.contains("onPick: (SkinId) -> Unit"))
        // 卡片对页面暴露真实点选回调（无参），命中即上交。
        assertTrue(card.contains("onPick: () -> Unit"))
    }

    @Test
    fun `screen routes pick through existing AppConfig skin id chain`() {
        val screen = source(SCREEN_PATH)
        // 走既有偏好键 AppConfig.uiSkinId，不新造存储 / 偏好键。
        assertTrue(screen.contains("AppConfig.uiSkinId"))
        assertFalse(screen.contains("PreferKey.uiSkinId"))
    }

    @Test
    fun `card colors come only from its own palette or component tokens`() {
        val card = source(CARD_PATH)
        // 卡片自绘：不许读当前皮肤 LocalSkin，避免横比时混入宿主配色。
        assertFalse(card.contains("LocalSkin"))
        // 取色入口：皮肤自身 palette 槽位。
        assertTrue(card.contains("palette."))
        // 尺寸 / 圆角 / 触控下限 / 字重走组件 token，不在卡片内另拍数值。
        assertTrue(card.contains("ComponentTokens."))
        assertTrue(card.contains("ComponentSystemParams."))
    }

    @Test
    fun `screen and card carry no bare hex color`() {
        assertFalse(HEX_COLOR.containsMatchIn(source(SCREEN_PATH)))
        assertFalse(HEX_COLOR.containsMatchIn(source(CARD_PATH)))
    }

    @Test
    fun `card spring reuses skin motion params instead of self picking`() {
        val card = source(CARD_PATH)
        // 刚度 / 阻尼复用该皮肤自身 motion，与 SkinSwitcher 同一套 spring 构造。
        assertTrue(card.contains("spec.motion.springStiffness"))
        assertTrue(card.contains("spec.motion.springDamping"))
    }

    @Test
    fun `every builtin palette fills all slots`() {
        BuiltinSkins.all.forEach { spec ->
            assertTrue(
                "${spec.name} 缺色槽: ${spec.palette.missingSlots()}",
                spec.palette.missingSlots().isEmpty(),
            )
        }
    }
}
