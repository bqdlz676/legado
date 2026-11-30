package io.legado.app.help.audio.bgm

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D26 推演 BGM · 批 0 骨架单测（纯 JVM，不依赖真实音频硬件 / Android Context）。
 *
 * 把守口径（docs/路线-D26-推演BGM.md:198 至 docs/路线-D26-推演BGM.md:201）：
 * ① OFF 态 checkPhase 不触达底层池（spy 计数 0）；
 * ② 无偏好读回默认 ON（docs/落文-规格切片/切片-22-推演BGM.md:70）；
 * ③ 三态循环切换经偏好桩读写持久化；
 * ④ BgmPhase 六值、BgmAssetKeys 五键齐全（计数断言 + 名字断言双写，不恒真）。
 */
class BgmControllerTest {

    /** 内存偏好桩：null 表示无偏好写入过，read 返回 -1 供默认值回退判定。 */
    private class MemoryStore(private var code: Int? = null) : BgmController.BgmSwitchStore {
        override fun readSwitchCode(): Int = code ?: -1
        override fun writeSwitchCode(code: Int) {
            this.code = code
        }
    }

    /** 假池 spy：只记调用次数与命中阶段，不发声。 */
    private class SpyPool : BgmController.BgmPool {
        var playCount = 0
        val phases = mutableListOf<BgmPhase>()

        override fun play(assetKey: String, phase: BgmPhase) {
            playCount++
            phases += phase
        }
    }

    @After
    fun tearDown() {
        BgmController.resetForTest()
    }

    @Test
    fun `OFF 态 checkPhase 不触达底层池`() {
        val pool = SpyPool()
        BgmController.bindPool(pool)
        BgmController.bindStore(MemoryStore(BgmSwitch.OFF.code))

        BgmController.checkPhase(null)

        assertEquals("OFF 闸门应提前返回，底层池零调用", 0, pool.playCount)
    }

    @Test
    fun `无偏好读回默认 ON，未知码同样回退 ON`() {
        BgmController.bindStore(MemoryStore(null))
        assertEquals("无偏好应回退默认 ON", BgmSwitch.ON, BgmController.currentSwitch)
        assertEquals("缺失码 -1 回退 ON", BgmSwitch.ON, BgmSwitch.fromCode(-1))
        assertEquals("未知码 99 回退 ON", BgmSwitch.ON, BgmSwitch.fromCode(99))
    }

    @Test
    fun `三态循环 ON→LOW→OFF→ON 并经偏好桩持久化读写`() {
        val store = MemoryStore(null)
        BgmController.bindStore(store)

        assertEquals(BgmSwitch.LOW, BgmController.cycleSwitch())
        assertEquals("LOW 码应写回偏好桩", BgmSwitch.LOW.code, store.readSwitchCode())

        assertEquals(BgmSwitch.OFF, BgmController.cycleSwitch())
        assertEquals("OFF 码应写回偏好桩", BgmSwitch.OFF.code, store.readSwitchCode())

        assertEquals(BgmSwitch.ON, BgmController.cycleSwitch())
        assertEquals("ON 码应写回偏好桩", BgmSwitch.ON.code, store.readSwitchCode())
    }

    @Test
    fun `BgmPhase 六值齐全且名字逐一对应`() {
        assertEquals(6, BgmPhase.entries.size)
        assertEquals(
            setOf("DEPLOY", "MARCH", "CLASH", "POST_WIN", "POST_LOSE", "FINALE"),
            BgmPhase.entries.map { it.name }.toSet(),
        )
    }

    @Test
    fun `BgmAssetKeys 五键齐全、无重复且键名逐一对应`() {
        assertEquals(5, BgmAssetKeys.ALL.size)
        assertEquals(
            setOf(
                "bgm.drum_bass",
                "bgm.pipa_scratch",
                "bgm.xiao_echo",
                "bgm.erhu_short_bow",
                "bgm.cello_pizzicato",
            ),
            BgmAssetKeys.ALL.toSet(),
        )
        assertEquals("五键不得重复", 5, BgmAssetKeys.ALL.distinct().size)
    }

    @Test
    fun `ALL 表元素与具名常量逐一相等`() {
        assertEquals(
            listOf(
                BgmAssetKeys.DRUM_BASS,
                BgmAssetKeys.PIPA_SCRATCH,
                BgmAssetKeys.XIAO_ECHO,
                BgmAssetKeys.ERHU_SHORT_BOW,
                BgmAssetKeys.CELLO_PIZZICATO,
            ),
            BgmAssetKeys.ALL,
        )
    }
}
