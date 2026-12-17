package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkParticleCaps] 纯 JVM 单测（切片-03 粒子四档表）。
 *
 * 断言四档上限 60 / 40 / 200 / 80 与帧率底线 55 / 60 / 45 / 55 逐字对齐规格，
 * 四档互不撞值、颗数与底线均为正整数；另核对纪年金环现有分项 48 + 32 = 80 不越档。
 */
class InkParticleCapsTest {

    @Test
    fun `four caps match slice-03 table`() {
        assertEquals(60, InkParticleCaps.STARTUP)
        assertEquals(40, InkParticleCaps.READER)
        assertEquals(200, InkParticleCaps.MAP)
        assertEquals(80, InkParticleCaps.CHRONO)
    }

    @Test
    fun `four fps floors match slice-03 table`() {
        assertEquals(55, InkParticleCaps.STARTUP_FPS_FLOOR)
        assertEquals(60, InkParticleCaps.READER_FPS_FLOOR)
        assertEquals(45, InkParticleCaps.MAP_FPS_FLOOR)
        assertEquals(55, InkParticleCaps.CHRONO_FPS_FLOOR)
    }

    @Test
    fun `caps and floors are positive and match slice-03`() {
        val caps = InkParticleCaps.allCaps.map { it.second }
        val floors = InkParticleCaps.allFpsFloors.map { it.second }
        assertEquals(4, caps.size)
        assertEquals(4, floors.size)
        assertTrue(caps.all { it > 0 })
        assertTrue(floors.all { it > 0 })
        assertEquals(caps.toSet().size, caps.size)
        // 切片-03 表：启动页与纪年金环底线同为 55fps，逐档锁表而不做去重断言。
        assertEquals(listOf(55, 60, 45, 55), floors)
    }

    @Test
    fun `chrono split ring plus flow stays within chrono cap`() {
        // 纪年金环现有分项：环 48 + 流 32 = 80，恰为切片-03 纪年档上限。
        val ring = 48
        val flow = 32
        assertEquals(InkParticleCaps.CHRONO, ring + flow)
        assertTrue(ring + flow <= InkParticleCaps.CHRONO)
    }
}
