package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住触发面的枚举钉死口径、顺序与参数契约；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class SfxPortTest {

    /** 内存桩：登记触发序列，不接触底层音效池。 */
    private class FakeSfx : SfxPort {
        val triggers = mutableListOf<SfxId>()

        override fun trigger(id: SfxId) {
            triggers += id
        }
    }

    // ---- 正常口径 ----

    @Test
    fun `trigger records the given id`() {
        val port = FakeSfx()
        port.trigger(SfxId.TAP_BUTTON)
        assertEquals(SfxId.TAP_BUTTON, port.triggers.last())
    }

    @Test
    fun `two triggers append in call order`() {
        val port = FakeSfx()
        port.trigger(SfxId.PAGE_TURN)
        port.trigger(SfxId.SHEET_OPEN)
        assertEquals(listOf(SfxId.PAGE_TURN, SfxId.SHEET_OPEN), port.triggers)
    }

    @Test
    fun `known id resolves to aligned asset key`() {
        // 契约：枚举 assetKey 与既有 SfxAssetKeys 键值逐字对齐。
        assertEquals("sfx.tap_button", SfxId.TAP_BUTTON.assetKey)
        assertEquals("sfx.battle_clash", SfxId.BATTLE_CLASH.assetKey)
    }

    @Test
    fun `repeated trigger same id counts twice`() {
        val port = FakeSfx()
        port.trigger(SfxId.ERROR)
        port.trigger(SfxId.ERROR)
        assertEquals(2, port.triggers.size)
    }

    @Test
    fun `fake size matches recorded triggers`() {
        val port = FakeSfx()
        port.trigger(SfxId.SUCCESS)
        port.trigger(SfxId.DELETE)
        val fake = FakeSfxPort()
        fake.trigger(SfxId.SUCCESS)
        fake.trigger(SfxId.DELETE)
        assertEquals(port.triggers.size, fake.size())
    }

    // ---- 边界口径 ----

    @Test
    fun `silent marker id is still recorded at port level`() {
        val port = FakeSfx()
        // 静音键在生产池内命中即 no-op；端口面仍登记触发，便于观测顺序。
        port.trigger(SfxId.BUBBLE_DISMISS)
        assertEquals(SfxId.BUBBLE_DISMISS, port.triggers.last())
    }

    @Test
    fun `every entry carries a non empty asset key`() {
        SfxId.entries.forEach { id ->
            assertTrue(id.assetKey.isNotEmpty())
        }
    }

    @Test
    fun `trigger sequence order is preserved after mixed ids`() {
        val port = FakeSfx()
        val order = listOf(SfxId.TAB_SWITCH, SfxId.MAGNIFIER, SfxId.SHEET_CLOSE)
        order.forEach { port.trigger(it) }
        assertEquals(order, port.triggers)
    }

    @Test
    fun `querying empty port does not throw`() {
        val port = FakeSfx()
        var threw = false
        try {
            port.triggers.size
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `all asset keys are unique`() {
        val keys = SfxId.entries.map { it.assetKey }
        assertEquals(keys.size, keys.distinct().size)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `trigger takes the id only`() {
        val port = FakeSfx()
        port.trigger(SfxId.MAGNIFIER_DISMISS)
        // 契约：触发入参只有枚举标识，不带音量 / 倍率 / 句柄。
        assertEquals(SfxId.MAGNIFIER_DISMISS, port.triggers.last())
    }

    @Test
    fun `enum pins exactly thirteen ids`() {
        // 钉死口径：缺一个判红。
        assertEquals(13, SfxId.entries.size)
    }

    @Test
    fun `asset key uses sfx dot prefix`() {
        SfxId.entries.forEach { id ->
            assertTrue(id.assetKey.startsWith("sfx."))
        }
    }

    @Test
    fun `trigger argument slot holds the enum id`() {
        val port = FakeSfx()
        port.trigger(SfxId.SHEET_OPEN)
        val recorded = port.triggers.last()
        assertTrue(recorded is SfxId)
        assertEquals(SfxId.SHEET_OPEN, recorded)
    }

    @Test
    fun `trigger dto holds id and timestamp`() {
        val dto = SfxTrigger(SfxId.BUBBLE_INK, atMs = 1_250L)
        assertEquals(SfxId.BUBBLE_INK, dto.id)
        assertEquals(1_250L, dto.atMs)
    }
}
