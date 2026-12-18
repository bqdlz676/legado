package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 相机弹簧与惯性滑行单测（纯 JVM，不依赖任何 Android 测试框架）。
 *
 * 手感这种东西最容易「看着差不多就过」，所以这里全部用数值断言：
 * 收敛时间窗、过冲上限、量程夹取、最短路径、fling 滑行上限、巨卡步长不爆炸。
 */
class SandboxCameraSpringTest {

    private companion object {
        // 量程：tilt 0~55，distance 90~560（与 SandboxConfig 一致）。
        private const val DIST_MIN = SandboxConfig.CAMERA_MIN_DISTANCE
        private const val DIST_MAX = SandboxConfig.CAMERA_MAX_DISTANCE
        private const val TILT_MAX = SandboxConfig.TILT_MAX_DEG

        // 3% 量程过冲上限：distance 量程 470，3% = 14.1。
        private const val OVERSHOOT_DIST = (DIST_MAX - DIST_MIN) * 0.03

        private const val EPS = 1e-6
    }

    @Test
    fun `distance弹簧收敛时间落在120到180ms且过冲不超3%量程`() {
        val spring = SandboxCameraSpring()
        spring.aim(distance = 120.0)

        var minDistance = 300.0
        var bandHitMs: Long? = null
        var frame = 0
        while (frame < 60) {
            spring.advance(16L)
            frame++
            val d = spring.pose.distance
            if (d < minDistance) minDistance = d
            if (bandHitMs == null && abs(d - 120.0) <= 1.8) {
                bandHitMs = (frame * 16).toLong()
            }
        }

        assertTrue("1% 收敛带应在 120~180ms 内命中，实际 $bandHitMs", bandHitMs != null)
        val ms = bandHitMs!!
        assertTrue("收敛时间 $ms ms 应 ≥120ms", ms >= 120L)
        assertTrue("收敛时间 $ms ms 应 ≤180ms", ms <= 180L)
        // 渲染值不得越过目标超过 3% 量程（120 下方最多 14.1）。
        assertTrue("过冲最小值 $minDistance 越过目标超过 3% 量程", minDistance >= 120.0 - OVERSHOOT_DIST)
    }

    @Test
    fun `弹簧收敛后settled为真`() {
        val spring = SandboxCameraSpring()
        spring.aim(yawDeg = 30.0, tiltDeg = 20.0, distance = 120.0, focus = LatLng(30.0, 110.0))

        var settled = false
        repeat(200) {
            spring.advance(16L)
            if (spring.pose.settled) { settled = true; return@repeat }
        }
        assertTrue("推进足够帧后应 settled", settled)
    }

    @Test
    fun `dtMs为0不推进`() {
        val spring = SandboxCameraSpring()
        spring.aim(distance = 120.0)
        val before = spring.pose.distance
        spring.advance(0L)
        assertEquals(before, spring.pose.distance, EPS)
    }

    @Test
    fun `dtMs五千一次巨卡渲染值仍在量程内且有限`() {
        val spring = SandboxCameraSpring()
        spring.advance(5000L)
        val pose = spring.pose
        assertTrue("巨卡后 distance 应在量程内", pose.distance in DIST_MIN..DIST_MAX)
        assertTrue("巨卡后 tilt 应在量程内", pose.tiltDeg in 0.0..TILT_MAX)
        assertTrue("巨卡后 distance 有限", pose.distance.isFinite())
        assertTrue("巨卡后 tilt 有限", pose.tiltDeg.isFinite())
        assertTrue("巨卡后 yaw 有限", pose.yawDeg.isFinite())
    }

    @Test
    fun `tilt负目标夹到0越界高目标夹到55`() {
        val spring = SandboxCameraSpring()
        spring.aim(tiltDeg = -10.0)
        spring.snap()
        assertEquals(0.0, spring.pose.tiltDeg, EPS)

        spring.aim(tiltDeg = 90.0)
        spring.snap()
        assertEquals(TILT_MAX, spring.pose.tiltDeg, EPS)
    }

    @Test
    fun `distance低目标夹到90高目标夹到560`() {
        val spring = SandboxCameraSpring()
        spring.aim(distance = 10.0)
        spring.snap()
        assertEquals(DIST_MIN, spring.pose.distance, EPS)

        spring.aim(distance = 9999.0)
        spring.snap()
        assertEquals(DIST_MAX, spring.pose.distance, EPS)
    }

    @Test
    fun `yaw从350到10走最短路径第一帧增大方向`() {
        val spring = SandboxCameraSpring(startYawDeg = 350.0)
        spring.aim(yawDeg = 10.0)
        spring.advance(16L)
        val yaw = spring.pose.yawDeg
        // 走 350→360→10 的近路，第一帧应朝增大方向（350 以上），而不是往 0 方向绕。
        assertTrue("第一帧 yaw=$yaw 应在 (350, 360) 区间", yaw > 350.0 && yaw < 360.0)
    }

    @Test
    fun `fling总滑行量不超过120度`() {
        val spring = SandboxCameraSpring()
        spring.aim(yawDeg = 0.0)
        spring.fling(800.0, 0.0)

        var peak = 0.0
        repeat(100) {
            spring.advance(16L)
            peak = maxOf(peak, spring.pose.yawDeg)
        }
        // 硬上限：峰值滑行不得越过 120°（惯性位移同步推进目标，到上限即停）。
        assertTrue("yaw 滑行峰值 $peak° 不应超过 120°", peak <= 120.01)
    }

    @Test
    fun `fling速度衰减归零后settled为真`() {
        val spring = SandboxCameraSpring()
        spring.fling(300.0, 20.0)
        repeat(200) { spring.advance(16L) }
        assertTrue("惯性衰减完毕后应 settled", spring.pose.settled)
    }

    @Test
    fun `aim后渲染值未被瞬间改写`() {
        val spring = SandboxCameraSpring()
        assertEquals(300.0, spring.pose.distance, EPS)
        spring.aim(distance = 120.0)
        assertEquals("aim 只改目标，渲染值不应瞬间改写", 300.0, spring.pose.distance, EPS)
    }

    @Test
    fun `snap后立即settled且pose等于目标`() {
        val spring = SandboxCameraSpring()
        spring.aim(yawDeg = 30.0, tiltDeg = 20.0, distance = 120.0, focus = LatLng(30.0, 110.0))
        spring.snap()

        val pose = spring.pose
        assertTrue(pose.settled)
        assertEquals(30.0, pose.yawDeg, EPS)
        assertEquals(20.0, pose.tiltDeg, EPS)
        assertEquals(120.0, pose.distance, EPS)
        assertEquals(30.0, pose.focus.lat, EPS)
        assertEquals(110.0, pose.focus.lng, EPS)
    }

    @Test
    fun `focus弹簧收敛`() {
        val spring = SandboxCameraSpring()
        spring.aim(focus = LatLng(30.0, 110.0))
        repeat(200) { spring.advance(16L) }

        val focus = spring.pose.focus
        assertEquals(30.0, focus.lat, 0.0001)
        assertEquals(110.0, focus.lng, 0.0001)
        assertTrue(spring.pose.settled)
    }

    @Test
    fun `负dtMs不推进`() {
        val spring = SandboxCameraSpring()
        spring.aim(distance = 120.0)
        val before = spring.pose.distance
        spring.advance(-16L)
        assertEquals(before, spring.pose.distance, EPS)
    }

    @Test
    fun `连续1000帧推进后数值有限非NaN`() {
        val spring = SandboxCameraSpring()
        spring.aim(yawDeg = 30.0, tiltDeg = 20.0, distance = 120.0, focus = LatLng(30.0, 110.0))
        repeat(1000) { spring.advance(16L) }

        val pose = spring.pose
        assertFalse("yaw 不得为 NaN", pose.yawDeg.isNaN())
        assertFalse("tilt 不得为 NaN", pose.tiltDeg.isNaN())
        assertFalse("distance 不得为 NaN", pose.distance.isNaN())
        assertTrue("yaw 有限", pose.yawDeg.isFinite())
        assertTrue("tilt 有限", pose.tiltDeg.isFinite())
        assertTrue("distance 有限", pose.distance.isFinite())
        assertTrue("focus.lat 有限", pose.focus.lat.isFinite())
        assertTrue("focus.lng 有限", pose.focus.lng.isFinite())
    }

    @Test
    fun `tilt fling滑行上限20度`() {
        val spring = SandboxCameraSpring()
        spring.aim(tiltDeg = 0.0)
        spring.snap()
        spring.fling(0.0, 300.0)
        var peak = 0.0
        repeat(100) {
            spring.advance(16L)
            peak = maxOf(peak, spring.pose.tiltDeg)
        }
        // 硬上限：峰值滑行不得越过 20°（惯性位移同步推进目标，到倾角边界即停）。
        assertTrue("tilt 滑行峰值 $peak° 不应超过 20°", peak <= 20.01)
    }

    @Test
    fun `初始pose已settled`() {
        val spring = SandboxCameraSpring()
        assertTrue("新建弹簧目标与渲染一致，应 settled", spring.pose.settled)
    }

    @Test
    fun `巨卡dt下tilt与distance不越界`() {
        val spring = SandboxCameraSpring()
        spring.advance(5000L)
        val pose = spring.pose
        assertTrue(pose.tiltDeg in 0.0..TILT_MAX)
        assertTrue(pose.distance in DIST_MIN..DIST_MAX)
    }

    @Test
    fun `dragBy一帧内1比1跟手且目标同步settled`() {
        val spring = SandboxCameraSpring()
        val before = spring.pose
        spring.dragBy(12.5, 3.0)
        val after = spring.pose
        // 1:1 跟手：拖多少立刻转多少，不等弹簧追（否则连续快拖会黏手）。
        assertEquals("yaw 应一帧不差地跟手", before.yawDeg + 12.5, after.yawDeg, EPS)
        assertEquals("tilt 应一帧不差地跟手", before.tiltDeg + 3.0, after.tiltDeg, EPS)
        assertTrue("渲染值与目标同步后应 settled", after.settled)
    }

    @Test
    fun `dragBy打断在飞转场从当前渲染值起算不跳变`() {
        val spring = SandboxCameraSpring()
        spring.aim(yawDeg = 60.0)
        repeat(3) { spring.advance(16L) }
        val mid = spring.pose.yawDeg
        assertTrue("打断前应还在半路", mid > 0.0 && mid < 60.0)
        spring.dragBy(5.0, 0.0)
        assertEquals("打断时从眼前渲染值继续，不跳到旧目标", mid + 5.0, spring.pose.yawDeg, EPS)
        assertTrue("打断后旧的转场目标应被作废", spring.pose.settled)
    }

    @Test
    fun `dragBy打断在飞惯性后不再滑`() {
        val spring = SandboxCameraSpring()
        spring.fling(600.0, 0.0)
        repeat(5) { spring.advance(16L) }
        val mid = spring.pose.yawDeg
        spring.dragBy(0.0, 0.0)
        assertEquals("按住瞬间应停在眼前值", mid, spring.pose.yawDeg, EPS)
        repeat(20) { spring.advance(16L) }
        assertEquals("被打断后惯性应清零，不再滑", mid, spring.pose.yawDeg, EPS)
    }

    @Test
    fun `fling滑行停在落点不回弹`() {
        val spring = SandboxCameraSpring()
        spring.fling(300.0, 0.0)
        repeat(60) { spring.advance(16L) }
        val rest = spring.pose.yawDeg
        // 解析滑行总量 = v0·τ = 300×0.15s = 45°；实现按 4ms 子步「先衰减再位移」前向积分，
        // 离散值约 44.3°（比解析值欠约 1.7%），故按 [44.0, 45.2] 区间断言而不是卡死 45.0。
        assertTrue("滑行落点应贴近 v0·τ=45°，实际 $rest°", rest in 44.0..45.2)
        assertTrue("滑行结束应 settled", spring.pose.settled)
        repeat(20) { spring.advance(16L) }
        assertEquals("停稳后不得被弹簧回拉（回弹＝橡皮筋不是惯性）", rest, spring.pose.yawDeg, EPS)
    }

    @Test
    fun `dragBy拖到倾角边界夹住不回弹`() {
        val spring = SandboxCameraSpring()
        spring.dragBy(0.0, 100.0)
        assertEquals(TILT_MAX, spring.pose.tiltDeg, EPS)
        assertTrue("目标与渲染夹在同一界上，松手不会弹回", spring.pose.settled)
    }

    @Test
    fun `zoomBy一帧内按倍数改距离并夹在量程内`() {
        val spring = SandboxCameraSpring()
        spring.zoomBy(0.5)
        assertEquals("捏合后距离应立刻减半（1:1 跟手）", 150.0, spring.pose.distance, EPS)
        assertTrue("渲染与目标同步后应 settled", spring.pose.settled)
        spring.zoomBy(0.001)
        assertEquals("不得越过最近距离", DIST_MIN, spring.pose.distance, EPS)
        spring.zoomBy(1000.0)
        assertEquals("不得越过最远距离", DIST_MAX, spring.pose.distance, EPS)
        val before = spring.pose.distance
        spring.zoomBy(Double.NaN)
        spring.zoomBy(-1.0)
        spring.zoomBy(0.0)
        assertEquals("非法倍数不改距离", before, spring.pose.distance, EPS)
    }

    @Test
    fun `zoomBy打断在飞缩放转场从当前渲染值起算`() {
        val spring = SandboxCameraSpring()
        spring.aim(distance = 120.0)
        repeat(3) { spring.advance(16L) }
        val mid = spring.pose.distance
        assertTrue("打断前应还在半路", mid < 300.0 && mid > 120.0)
        spring.zoomBy(1.0)
        assertEquals("打断时停在眼前值", mid, spring.pose.distance, EPS)
        assertTrue("旧的缩放目标应被作废", spring.pose.settled)
    }

    @Test
    fun `flyTo飞越1%收敛带落在420到520ms`() {
        val spring = SandboxCameraSpring()
        val start = spring.pose.distance
        val target = DIST_MIN + (DIST_MAX - DIST_MIN) * 0.15
        spring.flyTo(LatLng(34.0, 108.0))
        val band = abs(target - start) * 0.01
        var hitMs: Long? = null
        var frame = 0
        while (frame < 80 && hitMs == null) {
            spring.advance(16L)
            frame++
            if (abs(spring.pose.distance - target) <= band) hitMs = frame * 16L
        }
        assertTrue("飞越 1% 收敛带应在 80 帧内命中", hitMs != null)
        val ms = hitMs!!
        // 慢档 ω=9.8/s：ln(100)/9.8 ≈ 470ms，落规格 §2.1「双击棋子飞越 420~520ms」。
        assertTrue("飞越收敛 $ms ms 应 ≥420ms", ms >= 420L)
        assertTrue("飞越收敛 $ms ms 应 ≤520ms", ms <= 520L)
    }

    @Test
    fun `flyTo收稳后下一次aim回到快档120到180ms`() {
        val spring = SandboxCameraSpring()
        spring.flyTo(LatLng(34.0, 108.0))
        repeat(120) { spring.advance(16L) }
        assertTrue("飞越 1.92s 后应收稳并回快档", spring.pose.settled)
        val from = spring.pose.distance
        spring.aim(distance = 120.0)
        val band = abs(120.0 - from) * 0.01
        var hitMs: Long? = null
        var frame = 0
        while (frame < 40 && hitMs == null) {
            spring.advance(16L)
            frame++
            if (abs(spring.pose.distance - 120.0) <= band) hitMs = frame * 16L
        }
        assertTrue("收稳后 aim 应回快档 120~180ms，实际 $hitMs", hitMs != null && hitMs in 120L..180L)
    }

    @Test
    fun `flyTo在飞时被dragBy打断立刻回快档`() {
        val spring = SandboxCameraSpring()
        spring.flyTo(LatLng(34.0, 108.0))
        repeat(5) { spring.advance(16L) }
        spring.dragBy(1.0, 0.0)
        val from = spring.pose.distance
        spring.aim(distance = 120.0)
        val band = abs(120.0 - from) * 0.01
        var hitMs: Long? = null
        var frame = 0
        while (frame < 40 && hitMs == null) {
            spring.advance(16L)
            frame++
            if (abs(spring.pose.distance - 120.0) <= band) hitMs = frame * 16L
        }
        assertTrue("被打断后 aim 应走快档，实际 $hitMs", hitMs != null && hitMs in 120L..180L)
    }

    @Test
    fun `帧率无关_六十帧与一百四十四帧步进同一时长终值一致`() {
        // 规格：同一段物理时间、不同帧步长（60fps≈16ms 与 144fps≈7ms）推进，终值应一致。
        // 退役的 CameraRigMotionTest「惯性帧率无关 60/144fps 终值一致」整文件删除后，本用例把这条规格守回。
        //
        // 步进口径（读 SandboxCameraSpring.advance 确认）：每帧按 ceil(dt/4ms) 子步，h=dt/1000/子步数。
        //  - 序列 A：dt=16ms × 21 帧 = 336ms；每帧 4 子步，h=4ms。
        //  - 序列 B：dt=7ms × 48 帧 = 336ms；每帧 2 子步，h=3.5ms。
        // 两序列总物理时间同为 336ms，只换帧步长，不换时长。
        //
        // 容差推导：
        //  - 弹簧轴（distance / focus 及 yaw、tilt 的误差分量）：一阶指数松弛，剩余误差 = err·exp(-ωT)，
        //    与子步长 h 无关（实数运算下精确相等），两序列只差浮点舍入，故按 EPS=1e-6 断言。
        //  - fling 惯性轴：前向欧拉位移 D(h)=v0·h·(1-exp(-T/τ))/(1-exp(-h/τ))，离散位移随 h 略变。
        //    τ=150ms，hA=4ms、hB=3.5ms：v0=300°/s 的 yaw 离散差 ≈0.068°，v0=20°/s 的 tilt ≈0.0045°。
        //    故 yaw 容差 0.1°、tilt 容差 0.01°（约 2 倍余量，又远小于数十度滑行量，松不到失去意义）。
        fun drive(dtMs: Long, frames: Int): SandboxCameraSpring {
            val s = SandboxCameraSpring()
            s.aim(yawDeg = 30.0, tiltDeg = 20.0, distance = 120.0, focus = LatLng(30.0, 110.0))
            s.fling(300.0, 20.0)
            repeat(frames) { s.advance(dtMs) }
            return s
        }

        val a = drive(16L, 21)
        val b = drive(7L, 48)
        val pa = a.pose
        val pb = b.pose

        // 防御：两序列都必须真的在运动，否则「相等」可能是两个静止姿态的空过。
        assertTrue("序列 A yaw 应被惯性带离起点", pa.yawDeg > 10.0)
        assertTrue("序列 A distance 应向目标收敛", pa.distance < 300.0)

        assertEquals("yaw 终值不应随帧步长变化", pa.yawDeg, pb.yawDeg, 0.1)
        assertEquals("tilt 终值不应随帧步长变化", pa.tiltDeg, pb.tiltDeg, 0.01)
        assertEquals("distance 终值不应随帧步长变化", pa.distance, pb.distance, EPS)
        assertEquals("focus.lat 终值不应随帧步长变化", pa.focus.lat, pb.focus.lat, EPS)
        assertEquals("focus.lng 终值不应随帧步长变化", pa.focus.lng, pb.focus.lng, EPS)
    }
}
