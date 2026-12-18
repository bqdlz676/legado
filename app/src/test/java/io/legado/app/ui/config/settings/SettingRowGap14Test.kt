package io.legado.app.ui.config.settings

import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * GAP-20261218-14 · 设置行 48dp / Toggle 暖金云灰 / 音效同源接线 单测（纯 JVM，不引 android / Compose 运行时）。
 *
 * 把守口径（docs/落文-规格切片/切片-25-卡片设计规格.md §十二「设置行卡片」与验收判据 #9）：
 *  ① 设置行最小高 48dp，不再留 56dp 旧档；
 *  ② 开关轨道 on=暖金 gold1 / off=云灰 textTertiary（关闭态不压 0.35 淡档）；
 *  ③ 音效反馈行三态只读走 SfxPlaybackEntry → InkSoundPool 同源入口，宿主不另存镜像偏好码。
 *
 * 说明：SettingControls.kt / B3SettingHost.kt 含 Compose 注解，单测不直接拉起组合；
 * 行高 / 配色 / 同源入口按源码条款回证（沿用 B18 卡片态测试的文本锁惯例），
 * 三态读写闭环另用内存桩在 InkSoundPool 同源状态位上做行为断言。
 */
class SettingRowGap14Test {

    /** 内存三态桩：留存最近写入码，供断言同源状态位读写闭环（对齐 InkSoundPoolTest 同族桩）。 */
    private class MemoryModeStore(private var code: Int? = null) : InkSoundPool.SfxModeStore {
        override fun readModeCode(): Int = code ?: SfxMode.DEFAULT.code
        override fun writeModeCode(code: Int) {
            this.code = code
        }
    }

    @After
    fun tearDown() {
        // 清掉桩口与内存态，避免用例间串态。
        InkSoundPool.resetForTest()
    }

    // ─────────────────────────── ① 行高 48dp ───────────────────────────

    @Test
    fun `设置行容器最小高取 48dp 不留 56dp 旧档`() {
        val source = settingControlsSource
        assertTrue("行容器 heightIn 下限必须是 48dp",
            source.contains(".heightIn(min = 48.dp)"))
        assertFalse("行容器不得残留 56dp 旧档",
            source.contains("heightIn(min = 56.dp)"))
    }

    // ─────────────────────────── ② Toggle 暖金 on / 云灰 off ───────────────────────────

    @Test
    fun `开关开启取暖金 gold1 关闭取云灰 textTertiary 不压淡`() {
        val source = settingControlsSource
        assertTrue("开启档轨道色必须取 palette.gold1（暖金）",
            source.contains("checked -> Color(palette.gold1)"))
        assertTrue("关闭档轨道色必须取 palette.textTertiary（云灰）",
            source.contains("else -> Color(palette.textTertiary)"))
        val codeLines = source.lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .map { it.substringBefore("//") }
        // 只查轨道压淡系数：箭头坐标里也有 0.35f 分数，不属于开关配色，不纳入本断言。
        assertFalse("关闭 / 禁用轨道不得再写 copy(alpha = 0.35f) 淡档字面量",
            codeLines.any { it.contains("copy(alpha = 0.35f)") })
    }

    // ─────────────────────────── ③ 音效反馈行同源 InkSoundPool ───────────────────────────

    @Test
    fun `音效三态只读走 SfxPlaybackEntry 同源入口 宿主不另存镜像偏好码`() {
        val source = b3HostSource
        assertTrue("宿主三态码必须经 SfxPlaybackEntry.currentMode() 同源读取",
            source.contains("SfxPlaybackEntry.currentMode().code"))
        assertFalse("宿主不得再直读 SfxModePrefStore 偏好键作镜像副本",
            source.contains("rememberB3Int(SfxModePrefStore.PREF_KEY"))
    }

    @Test
    fun `同源状态位读写闭环 桩口写入三态 currentMode 与文案随之刷新`() {
        val store = MemoryModeStore()
        InkSoundPool.bindModeStore(store)

        InkSoundPool.setMode(SfxMode.MUTED)
        assertEquals(SfxMode.MUTED, InkSoundPool.currentMode)
        assertEquals("已静音", InkSoundPool.currentModeLabel)

        InkSoundPool.setMode(SfxMode.SFX_ONLY)
        assertEquals(SfxMode.SFX_ONLY, InkSoundPool.currentMode)
        assertEquals("仅音效", InkSoundPool.currentModeLabel)
    }

    // ─────────────────────────── 源码定位辅助 ───────────────────────────

    private val settingControlsSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui/config/settings/SettingControls.kt").readText()
    }

    private val b3HostSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui/config/b3/B3SettingHost.kt").readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
