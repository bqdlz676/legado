package io.legado.app.ui.motion.contract

import io.legado.app.ui.components.ComponentPalette
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * S-15 动效规格单测：七组 spring 可解析、reduce-motion 降级、未知名回退、大小写不敏感、
 * 时长分档取值。纯 JVM，不触 Android 动画类。
 */
class MotionSpecTest {

    @Test
    fun `allSevenSpecsAreResolvable`() {
        val names = listOf("PRESS", "SHEET", "BUBBLE", "PAGE", "PANEL", "TOAST", "MAP_RISE")
        for (name in names) {
            val spec = springSpecFor(name, reduceMotion = false)
            assertTrue("stiffness positive for $name", spec.stiffness > 0f)
            assertTrue("damping positive for $name", spec.dampingRatio > 0f)
            assertTrue("label not blank for $name", spec.label.isNotBlank())
        }
    }

    @Test
    fun `reduceMotionDampingRatioIsOne`() {
        val spec = springSpecFor("BUBBLE", reduceMotion = true)
        assertEquals(1.0f, spec.dampingRatio, 0f)
        assertEquals(1000f, spec.stiffness, 0f)
    }

    @Test
    fun `reduceMotionDurationIsZero`() {
        assertEquals(0, motionDurationMs("PAGE", reduceMotion = true))
        assertEquals(0, motionDurationMs("SHEET", reduceMotion = true))
        assertEquals(0, motionDurationMs("MAP_RISE", reduceMotion = true))
    }

    @Test
    fun `unknownMotionFallsBackToPressWithoutThrowing`() {
        val spec = springSpecFor("no_such_motion", reduceMotion = false)
        assertEquals(MotionSpec.PRESS, spec)
        assertEquals(MotionSpec.PRESS.stiffness, spec.stiffness, 0f)
        assertEquals(120, motionDurationMs("no_such_motion", reduceMotion = false))
    }

    @Test
    fun `motionNameLookupIsCaseInsensitive`() {
        assertEquals(MotionSpec.BUBBLE, springSpecFor("bubble", reduceMotion = false))
        assertEquals(MotionSpec.MAP_RISE, springSpecFor("Map_Rise", reduceMotion = false))
        assertEquals(MotionSpec.PRESS, springSpecFor("press", reduceMotion = false))
    }

    @Test
    fun `pressStiffnessMatchesConfig`() {
        val spec = springSpecFor("PRESS", reduceMotion = false)
        assertEquals(MotionSpec.PRESS.stiffness, spec.stiffness, 0f)
        assertEquals(MotionSpec.PRESS.dampingRatio, spec.dampingRatio, 0f)
    }

    @Test
    fun `mapRiseSpecExists`() {
        val spec = springSpecFor("MAP_RISE", reduceMotion = false)
        assertEquals(MotionSpec.MAP_RISE, spec)
        assertTrue(spec.stiffness > 0f)
        assertTrue(spec.dampingRatio > 0f)
        assertEquals("map_rise", spec.label)
    }

    @Test
    fun `durationTiersResolveCorrectly`() {
        assertEquals(120, motionDurationMs("PRESS", reduceMotion = false))
        assertEquals(250, motionDurationMs("SHEET", reduceMotion = false))
        assertEquals(250, motionDurationMs("BUBBLE", reduceMotion = false))
        // PAGE 为翻页掀角档，取 400ms；PANEL / MAP_RISE 仍走 350ms 转场档。
        assertEquals(400, motionDurationMs("PAGE", reduceMotion = false))
        assertEquals(350, motionDurationMs("PANEL", reduceMotion = false))
        assertEquals(350, motionDurationMs("MAP_RISE", reduceMotion = false))
    }

    /**
     * 掀角档静态契约（GAP-20261218-13，切片-15：翻页掀角 400ms / cubic-bezier(0.4,0,0.2,1)）。
     * 纯函数断言：PAGE 时长必须回 DURATION_PAGE_TURN（400），不得并入 350ms 转场档；
     * 掀角曲线常量必须逐条等于规格四系数。
     */
    @Test
    fun `peelTierReadsPageTurnConstantAndCurve`() {
        // 时长：掀角档 = 400ms，与 350ms 页面转场档语义分离，两常量不得同值。
        assertEquals(400, ComponentPalette.DURATION_PAGE_TURN)
        assertEquals(350, ComponentPalette.DURATION_PAGE)
        assertTrue("掀角档与转场档时长必须分列", ComponentPalette.DURATION_PAGE_TURN != ComponentPalette.DURATION_PAGE)
        assertEquals(
            ComponentPalette.DURATION_PAGE_TURN,
            motionDurationMs("PAGE", reduceMotion = false),
        )

        // 缓动曲线：0.4, 0, 0.2, 1（匀速掀、急落）。
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.2f, 1f),
            ComponentPalette.PAGE_TURN_EASING,
            1e-6f,
        )
    }

    /**
     * 源码静态护栏：契约层 durationFor 的 PAGE 分支必须直引 DURATION_PAGE_TURN，
     * 不允许再把 PAGE 与 PANEL / MAP_RISE 并到 DURATION_PAGE 档。
     * 仅 File 读源码，不引 Android / Compose 运行时。
     */
    @Test
    fun `motionSpecSourceWiresPeelBranchToPageTurnConstant`() {
        val source = File(sourceRoot, "io/legado/app/ui/motion/contract/MotionSpec.kt").readText()
        assertTrue(
            "PAGE 分支必须接 ComponentPalette.DURATION_PAGE_TURN",
            source.contains("\"PAGE\" -> ComponentPalette.DURATION_PAGE_TURN"),
        )
        assertTrue(
            "PANEL / MAP_RISE 仍走 DURATION_PAGE 转场档",
            source.contains("\"PANEL\", \"MAP_RISE\" -> ComponentPalette.DURATION_PAGE"),
        )
        assertFalse(
            "PAGE 不得再与 PANEL / MAP_RISE 并档到 350ms",
            source.contains("\"PAGE\", \"PANEL\", \"MAP_RISE\""),
        )
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
