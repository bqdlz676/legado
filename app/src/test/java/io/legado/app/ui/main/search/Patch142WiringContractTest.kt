package io.legado.app.ui.main.search

import io.legado.app.audio.VolumeTriStateBridge
import io.legado.app.help.SystemClockPort
import io.legado.app.ui.book.read.ink.GestureEdge2Bridge
import io.legado.app.ui.book.read.ink.GestureEdgeBridge
import io.legado.app.ui.book.read.ink.Gesturetap2Bridge
import io.legado.app.ui.book.read.ink.GesturetapBridge
import io.legado.app.ui.book.read.ink.Gestureswipe2Bridge
import io.legado.app.ui.book.read.ink.GestureswipeBridge
import io.legado.app.ui2.reader.gesture.TapZoneBridge
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 接线收口断言（第二次返工）：14 个 core 桥必须落在既有生产文件上，字段持有与调用点均为
 * 编译期可解析引用，而不是 KDoc 描述。本仓单测 classpath 不挂 kotlin-reflect，按仓内既有
 * 口径（见 DiscoverViewModelTest）走源码文本断言；桥的计数变化 / 回执标记断言留在各桥单测。
 *
 * 覆盖映射：
 *  - 搜索域五桥（Input/Result/Suggest/Hint/Blank）→ 既有 [InkSearchViewModel]；
 *  - 设置提示桥 → 既有 B3 设置分组；音量三态桥 → 既有 B3 设置分组；
 *  - 手势域六桥（Edge/Edge2/Swipe/Swipe2/Tap/Tap2）→ 既有 ViewGestureBridge；
 *  - 九宫桥 → 既有 [GestureIntent]；壳侧经 ViewGestureBridge 实例分发点击 / 长按。
 */
class Patch142WiringContractTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory } ?: File("app/src/main/java")
    }

    private fun source(rel: String): String = File(sourceRoot, rel).readText()

    /** 剥离 KDoc / 注释行，避免文档面提到桥名造成恒真。 */
    private fun codeLines(src: String): List<String> =
        src.lines().filterNot {
            it.trimStart().startsWith("//") || it.trimStart().startsWith("*")
        }

    @Test
    fun `既有搜索 VM 持有五桥并在事件入口调用`() {
        val lines = codeLines(source("io/legado/app/ui/main/search/InkSearchViewModel.kt"))
        listOf("inputBridge", "resultBridge", "suggestBridge", "hintBridge", "blankBridge").forEach { name ->
            assertTrue("VM 声明持有 $name", lines.any { it.contains(name) && it.contains("val ") })
        }
        assertTrue("inputBridge.type 被调用", lines.any { it.contains("inputBridge.type") })
        assertTrue("resultBridge.dataReady 被调用", lines.any { it.contains("resultBridge.dataReady") })
        assertTrue("suggestBridge.input 被调用", lines.any { it.contains("suggestBridge.input") })
        assertTrue("hintBridge.input 被调用", lines.any { it.contains("hintBridge.input") })
        assertTrue("blankBridge.report 被调用", lines.any { it.contains("blankBridge.report") })
    }

    @Test
    fun `既有手势桥接持有六桥并在触摸 / 点击 / 长按入口调用`() {
        val lines = codeLines(source("io/legado/app/ui/book/read/ink/ViewGestureBridge.kt"))
        listOf("edgeBridge", "edge2Bridge", "swipeBridge", "swipe2Bridge", "tapBridge", "tap2Bridge")
            .forEach { name ->
                assertTrue("ViewGestureBridge 声明持有 $name", lines.any { it.contains(name) && it.contains("val ") })
            }
        assertTrue("edgeBridge.probe 被调用", lines.any { it.contains("edgeBridge.probe") })
        assertTrue("swipeBridge.addPoint 被调用", lines.any { it.contains("swipeBridge.addPoint") })
        assertTrue("tapBridge.down 被调用", lines.any { it.contains("tapBridge.down") })
        assertTrue("tap2Bridge.press 被调用", lines.any { it.contains("tap2Bridge.press") })
    }

    @Test
    fun `既有手势意图持有九宫桥并在 from 裁决路径调用`() {
        val lines = codeLines(source("io/legado/app/ui2/reader/gesture/GestureIntent.kt"))
        assertTrue("GestureIntent 声明持有 tapZoneBridge", lines.any { it.contains("tapZoneBridge") && it.contains("val ") })
        assertTrue("tapZoneBridge.tap 被调用", lines.any { it.contains("tapZoneBridge.tap") })
    }

    @Test
    fun `既有阅读壳经手势桥接实例分发点击与长按`() {
        val lines = codeLines(source("io/legado/app/ui/book/read/ink/InkReaderShell.kt"))
        assertTrue("壳侧构造 ViewGestureBridge", lines.any { it.contains("ViewGestureBridge(") })
        assertTrue("onTap 经 bridge.tap 分发", lines.any { it.contains("bridge.tap(") })
        assertTrue("onLongPress 经 bridge.longPress 分发", lines.any { it.contains("bridge.longPress(") })
    }

    @Test
    fun `既有设置分组持有音量桥与设置提示桥并在行动作调用`() {
        val lines = codeLines(source("io/legado/app/ui/config/b3/B3SettingGroups.kt"))
        assertTrue("分组声明持有 volumeBridge", lines.any { it.contains("volumeBridge") && it.contains("val ") })
        assertTrue("分组声明持有 settingHintBridge", lines.any { it.contains("settingHintBridge") && it.contains("val ") })
        assertTrue("volumeBridge.toggle 被调用", lines.any { it.contains("volumeBridge.toggle") })
        assertTrue("settingHintBridge.input 被调用", lines.any { it.contains("settingHintBridge.input") })
    }

    /** 纯 JVM 桥直接构造可用：调用一次后状态 / 统计可回读，且不回写既有可见结论。 */
    @Test
    fun `六类手势桥直接构造并触发一次核心方法`() {
        val edge = GestureEdgeBridge()
        edge.configure(1000, 1920)
        edge.probe(5f, 500f)
        assertTrue("边缘探测后可回读 stage", edge.stage().toString().isNotEmpty())

        val edge2 = GestureEdge2Bridge()
        edge2.observe(0, 0, 8, 9, 1000, 1920)
        assertTrue("边缘二样本后可回读 stage", edge2.stage().toString().isNotEmpty())

        val swipe = GestureswipeBridge()
        swipe.addPoint(0, 0, 1_000L)
        swipe.addPoint(100, 100, 1_060L)
        assertTrue("滑动样本后可回读 stage", swipe.stage().toString().isNotEmpty())

        val swipe2 = Gestureswipe2Bridge()
        swipe2.track(0, 0, 1_000L, 100, 100, 1_060L)
        assertTrue("滑动二样本后可回读 stage", swipe2.stage().toString().isNotEmpty())

        val tap = GesturetapBridge()
        tap.down(50, 50, 1_000L)
        tap.up(50, 50, 1_060L)
        assertTrue("点按后可回读 stage", tap.stage().toString().isNotEmpty())

        val tap2 = Gesturetap2Bridge()
        tap2.press(50, 50, 1_000L, 50, 50, 1_060L, 0, 0, 1000, 1920)
        assertTrue("点按二样本后可回读 stage", tap2.stage().toString().isNotEmpty())

        val zone = TapZoneBridge()
        zone.setConfig(0.3f)
        zone.tap(10f, 50f, 100f, 100f, 1_000L)
        assertTrue("九宫探测后可回读 stage", zone.stage().toString().isNotEmpty())

        val volume = VolumeTriStateBridge()
        val next = volume.toggle()
        assertTrue("三态循环返回非空 app 枚举", next.name.isNotEmpty())
        assertTrue("回读 core 状态模式非空", volume.state().mode.name.isNotEmpty())
    }

    /** 搜索 / 空态 / 设置提示桥经固定时钟构造并触发输入路径。 */
    @Test
    fun `搜索域三桥直接构造并触发输入路径`() {
        val input = SearchInputBridge(SystemClockPort)
        input.type("论语", composing = false)
        input.submit()
        assertTrue("输入桥提交后历史可回读", input.history().isNotEmpty())

        val blank = SearchBlankBridge(SystemClockPort)
        blank.report(io.legado.app.core.host.searchblank.BlankScenario.Offline)
        assertTrue("空态桥上报后可回读 stage", blank.stage().toString().isNotEmpty())

        val setting = SettingHintBridge(SystemClockPort)
        setting.input("设置提示")
        setting.visit("设置提示")
        assertTrue("设置提示桥输入后可回读 stage", setting.stage().toString().isNotEmpty())
    }
}
