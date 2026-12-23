package io.legado.app.ui.onboarding

import io.legado.app.help.onboarding.OnboardingFocus
import io.legado.app.help.onboarding.OnboardingGuide
import io.legado.app.help.onboarding.shouldShowOnboarding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 首启三步速览 · 守卫测试（纯 JVM，不引 Android / Compose 运行时）。
 *
 * 钉住四类事实：三步模型条目与主位齐备、首启判定纯函数双向、偏好键常量落盘、宿主动作与资源引用
 * 静态存在；模型层源码不得反向依赖 Android / Compose。
 *
 * 文案口径：标题 / 说明 / 按钮词全部在 strings 资源收口，模型层只存主位键，宿主按键取串。
 */
class OnboardingGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun mainSource(path: String): String =
        File(sourceRoot, path).readText().replace("\r\n", "\n")

    private val modelSource: String
        get() = mainSource("io/legado/app/help/onboarding/OnboardingGuide.kt")

    private val hostSource: String
        get() = mainSource("io/legado/app/ui/onboarding/OnboardingActivity.kt")

    private val preferKeySource: String
        get() = mainSource("io/legado/app/constant/PreferKey.kt")

    @Test
    fun guideHasExactlyThreeStepsWithKnownFocuses() {
        assertEquals(3, OnboardingGuide.stepCount)
        val focuses = OnboardingGuide.steps.map { it.focus }
        assertEquals(
            listOf(OnboardingFocus.BOOKSHELF, OnboardingFocus.READER, OnboardingFocus.MAP),
            focuses,
        )
        // 模型层只存主位键；标题 / 说明文案由宿主按资源取，模型内不得持有可见字段或字面量
        assertFalse("模型层不得声明 title 字段", modelSource.contains("val title"))
        assertFalse("模型层不得声明 description 字段", modelSource.contains("val description"))
    }

    @Test
    fun gateShowsOnFirstLaunchAndHidesAfterSeen() {
        assertTrue("未看过必须展示引导", shouldShowOnboarding(seen = false))
        assertFalse("已看过不得再弹引导", shouldShowOnboarding(seen = true))
    }

    @Test
    fun preferenceKeyConstantIsDeclared() {
        assertTrue(
            "PreferKey 必须声明 onboardingSeen 常量",
            preferKeySource.contains("const val onboardingSeen = \"onboardingSeen\""),
        )
    }

    @Test
    fun hostDeclaresCopySkipAndFinishActions() {
        assertTrue("宿主必须装配 OnboardingGuideScreen", hostSource.contains("OnboardingGuideScreen("))
        // B-17：按钮文案已外置 strings 资源；断言改为钉住动作槽位绑定的资源键，不再断言中文字面量。
        assertTrue("宿主必须有跳过动作", hostSource.contains("R.string.onboarding_skip"))
        assertTrue("宿主必须有上一步动作", hostSource.contains("R.string.onboarding_back"))
        assertTrue("宿主必须有下一步动作", hostSource.contains("R.string.onboarding_next"))
        assertTrue("宿主必须有完成动作", hostSource.contains("R.string.onboarding_finish"))
        assertTrue("宿主必须挂收口回调 onComplete", hostSource.contains("onComplete"))
    }

    @Test
    fun modelSourceImportsNoAndroidOrComposeRuntime() {
        modelSource.lineSequence()
            .filter { it.trim().startsWith("import ") }
            .forEach { line ->
                val imported = line.removePrefix("import ").trim()
                assertFalse("模型层不得引 Android：$imported", imported.startsWith("android."))
                assertFalse("模型层不得引 Compose：$imported", imported.startsWith("androidx."))
            }
    }
}
