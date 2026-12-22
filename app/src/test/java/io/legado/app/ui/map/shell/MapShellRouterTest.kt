package io.legado.app.ui.map.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-EXIST-01 路由单测：四槽同壳、平级切换不压栈、逐级返回、栈空回阅读宿主。纯 JVM。
 */
class MapShellRouterTest {

    @Test
    fun `四槽齐备`() {
        assertEquals(4, MapShellSlot.entries.size)
    }

    @Test
    fun `进入下级压栈逐级返回`() {
        val r = MapShellRouter()
        r.enter(MapShellSlot.GLOBE)
        r.enter(MapShellSlot.SKY)
        assertEquals(MapShellSlot.SKY, r.current)
        assertEquals(MapShellSlot.GLOBE, r.back())
        assertEquals(MapShellSlot.PLANAR, r.back())
        assertNull(r.back())
    }

    @Test
    fun `平级切换不压栈`() {
        val r = MapShellRouter()
        r.switch(MapShellSlot.GLOBE)
        r.switch(MapShellSlot.REPLAY)
        assertTrue(r.atRoot())
        assertNull(r.back())
    }
}
