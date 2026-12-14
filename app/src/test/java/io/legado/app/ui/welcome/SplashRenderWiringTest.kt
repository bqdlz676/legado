package io.legado.app.ui.welcome

import io.legado.app.ui.splash.contract.SplashParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * X40 启动动画 · 拍板参数「渲染层消费」接线验收（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 本件核对新场景 [X40SplashScene] 与时间线控制器 [X40SplashController] 的接线事实：场景持控制器
 * 帧循环、控制器按固定 2.8s 时间线闭式推进（不走 core 弹簧积分）、阶段常量齐备、一次性收口闸门、
 * 退出 dispose、首帧打点、欢迎层不留旧 token 副本或第二套时长口径。
 *
 * 契约值本身（总时长 2800 / 辉光半径 40dp / 远山浓度 0.25 / 标语 12sp / 云灰色值）由
 * `SplashParamsTest` 与 `SplashGoldDotContractTest` 冻结断言，本单不重复读数，只核接线。
 */
class SplashRenderWiringTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun splashSource(fileName: String): String =
        File(sourceRoot, "io/legado/app/ui/main/splash/$fileName").readText()

    private val scene: String get() = splashSource("X40SplashScene.kt")
    private val controller: String get() = splashSource("X40SplashController.kt")

    @Test
    fun `scene and controller are wired as a pair`() {
        assertTrue("场景必须声明 X40SplashScene 组合函数", scene.contains("fun X40SplashScene("))
        assertTrue("控制器必须声明 X40SplashController 类", controller.contains("class X40SplashController("))
        assertTrue("场景必须持有一份 X40SplashController", scene.contains("X40SplashController("))
    }

    @Test
    fun `stage constants drop burst gather gold hill sweep fade are declared in controller`() {
        assertTrue("控制器必须声明 Stage 枚举", controller.contains("enum class Stage"))
        assertTrue(controller.contains("Stage.DROP"))
        assertTrue(controller.contains("Stage.BURST"))
        assertTrue(controller.contains("Stage.GATHER"))
        assertTrue(controller.contains("Stage.GOLD"))
        assertTrue(controller.contains("Stage.HILL"))
        assertTrue(controller.contains("Stage.SWEEP"))
        assertTrue(controller.contains("Stage.FADE"))
    }

    @Test
    fun `scene drives controller frame loop and disposes on leave`() {
        assertTrue("场景帧循环必须走 withFrameNanos", scene.contains("withFrameNanos"))
        assertTrue("场景每帧必须推进控制器 controller.step", scene.contains("controller.step(dtSec)"))
        assertTrue("退出组合必须挂 DisposableEffect", scene.contains("DisposableEffect"))
        assertTrue("退出必须释放控制器 controller.dispose", scene.contains("controller.dispose()"))
    }

    @Test
    fun `controller advances fixed timeline not spring solver or inkburst core`() {
        assertFalse("时间线控制器不得再走 core 弹簧积分", controller.contains("SpringSolver.step"))
        assertFalse("时间线控制器不得引用 core 弹簧预设", controller.contains("SpringPreset"))
        assertFalse("时间线控制器不得残留 inkburst 内核依赖", controller.contains("inkburst"))
        assertTrue("阶段边界必须回读契约 SplashParams", controller.contains("SplashParams."))
    }

    @Test
    fun `finish gate fires once and short circuits through controller`() {
        assertTrue("场景必须经一次性闸门 tryFire 回调", scene.contains("tryFire"))
        assertTrue("控制器必须暴露 requestFinish 打断入口", controller.contains("fun requestFinish()"))
        assertTrue("控制器必须暴露 isDone 收口事实", controller.contains("val isDone"))
    }

    @Test
    fun `scene marks splash first frame and paints spec-fixed black base`() {
        assertTrue("场景必须打启动首帧点 SPLASH_FIRST_FRAME", scene.contains("SPLASH_FIRST_FRAME"))
        assertTrue("场景必须用契约黑底例外色 SPLASH_BG_HEX", scene.contains("SPLASH_BG_HEX"))
        assertTrue("场景必须画竖排「落 / 文」双字", scene.contains(GLYPH_LUO))
        assertTrue("场景必须画竖排「落 / 文」双字", scene.contains(GLYPH_WEN))
        assertTrue("场景必须画落款小字", scene.contains(SLOGAN_TEXT))
    }

    @Test
    fun `welcome layer keeps no old token copy or second timeline constant`() {
        assertFalse("新场景不得残留旧 LuowenSplash 副本引用", scene.contains("LuowenSplash"))
        assertFalse("新控制器不得残留旧 LuowenSplash 副本引用", controller.contains("LuowenSplash"))
        assertFalse("欢迎场景不得内联裸总时长 2800", scene.contains("2800"))
        assertEquals(2800, SplashParams.TOTAL_MS)
    }

    private companion object {
        const val GLYPH_LUO: String = "落"
        const val GLYPH_WEN: String = "文"
        const val SLOGAN_TEXT: String = "读其文，知其人，通其时。"
    }
}
