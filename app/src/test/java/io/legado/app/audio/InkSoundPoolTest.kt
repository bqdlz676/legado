package io.legado.app.audio

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D27 全 App 响应音效 · InkSoundPool 单测（纯 JVM，不依赖音频硬件 / Android Context）。
 *
 * 把守口径（docs/路线-D27-全App音效.md:144 至 :159 批 0/1 判据）：
 * ① 注册表十四项在位：12 个可播键 + 2 项明确静音（气泡消失 / 放大镜消失）；
 * ② 两项静音键经 `play` 为安全 no-op，底层池零调用；
 * ③ 未知键 / 缺资产路径静默 no-op，不抛异常，告警链路逐条记录；
 * ④ 假工厂捕获 maxStreams 实参，断言并发上限 4 被真实设置；
 * ⑤ 占位期预加载不触达底层池解码，逐条记占位告警。
 */
class InkSoundPoolTest {

    /** 告警记录桩：逐条留存消息与异常，供断言降级链路被触发（不触达 Android 日志）。 */
    private class RecordingSink : InkSoundPool.SfxWarningSink {
        val messages = mutableListOf<String>()
        val throwables = mutableListOf<Throwable?>()

        override fun onSfxWarning(message: String, throwable: Throwable?) {
            messages += message
            throwables += throwable
        }
    }

    /** 假池 spy：只记调用次数与命中键 / soundId，不发声。 */
    private class FakePool : InkSoundPool.SfxSoundPool {
        var loadCount = 0
        var playCount = 0
        val loadedKeys = mutableListOf<String>()
        val playedIds = mutableListOf<Int>()

        override fun load(assetKey: String): Int {
            loadCount++
            loadedKeys += assetKey
            return 100 + loadCount
        }

        override fun playSound(soundId: Int, volume: Float, priority: Int) {
            playCount++
            playedIds += soundId
        }
    }

    /** 假工厂：捕获创建池时的 maxStreams 实参，并留存创建出的假池供断言。 */
    private class FakeFactory : InkSoundPool.SfxPoolFactory {
        var capturedMaxStreams: Int? = null
        val pools = mutableListOf<FakePool>()

        override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool {
            capturedMaxStreams = maxStreams
            val pool = FakePool()
            pools += pool
            return pool
        }
    }

    /** 内存三态桩：留存最近写入码，供断言同源状态位读写闭环（对齐 D26 MemoryStore）。 */
    private class MemoryModeStore(private var code: Int? = null) : InkSoundPool.SfxModeStore {
        override fun readModeCode(): Int = code ?: -1
        override fun writeModeCode(code: Int) {
            this.code = code
        }
    }

    @After
    fun tearDown() {
        InkSoundPool.resetForTest()
    }

    @Test
    fun `注册表十六项齐全，十四可播键与两项静音标记在位`() {
        assertEquals(16, SfxAssetRegistry.ALL.size)
        assertEquals(
            SfxAssetKeys.ALL.toSet(),
            SfxAssetRegistry.ALL.map { it.assetKey }.toSet(),
        )
        assertEquals(14, SfxAssetKeys.PLAYABLE.size)
        assertEquals(2, SfxAssetKeys.SILENT.size)

        val silentEntries = SfxAssetRegistry.ALL.filter { it.silent }
        assertEquals(2, silentEntries.size)
        assertEquals(SfxAssetKeys.SILENT, silentEntries.map { it.assetKey })

        assertTrue(
            SfxAssetRegistry.entryFor(SfxAssetKeys.SFX_BUBBLE_DISMISS)!!.silent,
        )
        assertTrue(
            SfxAssetRegistry.entryFor(SfxAssetKeys.SFX_MAGNIFIER_DISMISS)!!.silent,
        )
        // 可播键逐条与切片-23:52 至 :63 preload 骨架映射对齐。
        assertEquals(
            SfxAssetKeys.PLAYABLE,
            SfxAssetRegistry.ALL.filterNot { it.silent }.map { it.assetKey },
        )
    }

    @Test
    fun `两项静音键经 play 调用为安全 no-op，底层池零调用`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)

        InkSoundPool.play(SfxAssetKeys.SFX_BUBBLE_DISMISS)
        InkSoundPool.play(SfxAssetKeys.SFX_MAGNIFIER_DISMISS)

        assertEquals("静音项不触达底层池播放", 0, factory.pools.first().playCount)
        assertEquals("静音项不产生降级告警", 0, sink.messages.size)
    }

    @Test
    fun `未知键 play 不抛异常并走静默降级`() {
        val sink = RecordingSink()
        InkSoundPool.bindWarningSink(sink)

        InkSoundPool.play("sfx.not_a_real_key")

        assertEquals(1, sink.messages.size)
        assertTrue(sink.messages[0].contains("未知资产键"))
        assertTrue(sink.throwables.all { it == null })
    }

    @Test
    fun `未预加载时缺 soundId，play 不抛异常且底层池零发声`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)

        for (key in SfxAssetKeys.PLAYABLE) {
            InkSoundPool.play(key)
        }

        assertEquals("未预加载时 soundIds 为空，可播键不应发声", 0, factory.pools.first().playCount)
        assertTrue(sink.messages.any { it.contains("资产缺失") })
        assertTrue(sink.throwables.all { it == null })
    }

    @Test
    fun `假工厂以 maxStreams 四创建池，并发上限真实设置`() {
        val factory = FakeFactory()
        InkSoundPool.bindFactory(factory)

        assertEquals(InkSoundPool.MAX_STREAMS, factory.capturedMaxStreams)
        assertEquals(4, factory.capturedMaxStreams)
        assertEquals(1, factory.pools.size)
    }

    @Test
    fun `预加载十四条落档资产逐条真 load，回填 soundId 后可发声`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)
        InkSoundPool.bindModeStore(MemoryModeStore(SfxMode.ALL.code))

        InkSoundPool.preload()

        // 12 段随包资产（assets/sfx/{suffix}.wav）已落档：占位期"跳过解码"的口径到此结束。
        assertEquals("十四条可播资产逐条 load", 14, factory.pools.first().loadCount)
        assertEquals(SfxAssetKeys.PLAYABLE, factory.pools.first().loadedKeys)
        assertTrue("落档资产不产生降级告警", sink.messages.isEmpty())
        assertTrue(sink.throwables.all { it == null })

        // 回填后统一入口真能走到 playSound（发声与否由三态 / 铃声 / 音量闸门决定）。
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        assertEquals(1, factory.pools.first().playCount)
    }

    @Test
    fun `音量增益口控制 playSound 实参，未绑定时满档`() {
        val volumes = mutableListOf<Float>()
        val recording = object : InkSoundPool.SfxSoundPool {
            override fun load(assetKey: String): Int = 1
            override fun playSound(soundId: Int, volume: Float, priority: Int) {
                volumes += volume
            }
        }
        InkSoundPool.bindFactory(object : InkSoundPool.SfxPoolFactory {
            override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool = recording
        })
        InkSoundPool.bindModeStore(MemoryModeStore(SfxMode.ALL.code))
        InkSoundPool.preload()

        // 未绑增益口：满档 1f，与占位期 `playSound(id, 1f, 1)` 逐字等价。
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        assertEquals(listOf(1f), volumes)

        // 绑 40% 增益：实参必须跟着走，不是继续写死 1f。
        InkSoundPool.bindGainProvider { 0.4f }
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        assertEquals(listOf(1f, 0.4f), volumes)

        // 越界增益钳制到 0–1，不把非法值透给 SoundPool。
        InkSoundPool.bindGainProvider { 3.5f }
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        assertEquals(listOf(1f, 0.4f, 1f), volumes)
    }

    @Test
    fun `铃声态闸门关闭时 play 不发声且记降级告警`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)
        InkSoundPool.bindModeStore(MemoryModeStore(SfxMode.ALL.code))
        InkSoundPool.preload()

        InkSoundPool.bindRingerGate { false }
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)

        assertEquals("铃声态降级不触达播放", 0, factory.pools.first().playCount)
        assertTrue(sink.messages.any { it.contains("铃声态降级") })

        InkSoundPool.bindRingerGate { true }
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        assertEquals(1, factory.pools.first().playCount)
    }

    @Test
    fun `全静态 play 零触达底层池且不记降级告警`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        val store = MemoryModeStore(SfxMode.MUTED.code)
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)
        InkSoundPool.bindModeStore(store)

        for (key in SfxAssetKeys.PLAYABLE) {
            InkSoundPool.play(key)
        }

        assertEquals("MUTED 闸门提前返回，底层池零发声", 0, factory.pools.first().playCount)
        assertEquals("MUTED 不产生降级告警", 0, sink.messages.size)
    }

    @Test
    fun `非静音态越过静音闸门，走到缺资产降级路径`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)
        InkSoundPool.bindModeStore(MemoryModeStore(SfxMode.ALL.code))

        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)

        // 闸门放行后，占位期 soundIds 为空 → 走缺资产 no-op 告警；不得被静音闸门拦下。
        assertTrue(sink.messages.any { it.contains("资产缺失") })
        assertEquals(0, factory.pools.first().playCount)
    }

    @Test
    fun `白名单只放行注册表内登记键`() {
        assertTrue(InkSoundPool.isAllowedAssetKey(SfxAssetKeys.SFX_TAP_BUTTON))
        assertTrue(InkSoundPool.isAllowedAssetKey(SfxAssetKeys.SFX_BUBBLE_DISMISS))
        assertTrue(InkSoundPool.isAllowedAssetKey(SfxAssetKeys.SFX_RIVER_CROSS))
        assertFalse(InkSoundPool.isAllowedAssetKey("sfx.not_a_real_key"))
        assertFalse(InkSoundPool.isAllowedAssetKey(""))
    }

    @Test
    fun `三态经同一桩口读写落盘，循环序与枚举一致`() {
        val store = MemoryModeStore()
        InkSoundPool.bindModeStore(store)

        assertEquals(SfxMode.ALL, InkSoundPool.currentMode)

        InkSoundPool.setMode(SfxMode.SFX_ONLY)
        assertEquals(SfxMode.SFX_ONLY.code, store.readModeCode())
        assertEquals(SfxMode.SFX_ONLY, InkSoundPool.currentMode)

        val next = InkSoundPool.cycleMode()
        assertEquals(SfxMode.MUTED, next)
        assertEquals(SfxMode.MUTED.code, store.readModeCode())
        assertEquals(SfxMode.MUTED, InkSoundPool.currentMode)
    }

    @Test
    fun `无桩时当前态回落默认全响`() {
        assertSame(SfxMode.ALL, InkSoundPool.currentMode)
        assertEquals(SfxMode.ALL.toastLabel, InkSoundPool.currentModeLabel)
    }

    @Test
    fun `注册表时长预算与切片表序对齐，两项静音为零`() {
        // 切片-23:15 至 :28 逐行目标时长（复合层求和）：20 / 80+40 / 60+30 / 0 / 100 / 80 /
        // 50 / 0 / 15 / 80 / 30 / 40 / 120 / 50 ms；±20% 实测归批 1 资产入库后度量。
        val expectedBudgets = listOf(
            20, 120, 90, 0, 100, 80, 50, 0, 15, 80, 30, 40, 120, 50, 80, 50,
        )
        assertEquals(expectedBudgets.size, SfxAssetRegistry.ALL.size)
        SfxAssetRegistry.ALL.forEachIndexed { index, entry ->
            // 断言对象是**注册表里的 durationLabel 生产字段**（逐字取自切片-23 时长列），
            // 不是本地字面量自证：改错注册表里的时长标签，这里必然红。
            val budget = durationBudgetOf(entry.durationLabel)
            assertEquals("${entry.assetKey} 时长预算与切片表序不符", expectedBudgets[index], budget)
            if (entry.silent) {
                assertEquals("静音项时长预算必须为 0", 0, budget)
            } else {
                assertTrue("可播键时长预算必须为正: ${entry.assetKey}", budget > 0)
            }
        }
        // 两项静音项固定在表序第 4 / 第 8 行（切片-23:18/:22）。
        assertEquals(SfxAssetKeys.SFX_BUBBLE_DISMISS, SfxAssetRegistry.ALL[3].assetKey)
        assertEquals(SfxAssetKeys.SFX_MAGNIFIER_DISMISS, SfxAssetRegistry.ALL[7].assetKey)
    }

    /** 把 `durationLabel`（如 `"80ms + 40ms"`）里的毫秒数全部取出求和；无数字则为 0。 */
    private fun durationBudgetOf(label: String): Int =
        Regex("""(\d+)\s*ms""").findAll(label).sumOf { it.groupValues[1].toInt() }
}
