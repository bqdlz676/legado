package io.legado.app.ui.map.globe.host

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D45 宿主拆分基线机检：[GlobeScreenHost] 行数不得超实测基线 720 + ≤5 净增口径（725）；
 * 回放控制台五组件下沉 [ReplayConsole]、地球仪态 pass 下沉 [EarthGlobePass]；
 * 后续再按职责下沉图层 chips 陈列 [GlobeLayerChipRow]、顶栏签排与读数 [GlobeTopBar]、
 * 道相四挂件与月令卡 [GlobeCosmoWidgets]，宿主只留壳职责；回调接线（返回 / 重试 / Sheet 关闭）
 * 与三棵手势 pointerInput 不丢。
 *
 * 基线沿革：D45 拆分时父基线 604（+5 净增 = 609）；其后 N-020 星象层挂载、星空 Sheet、
 * 观测点 / 姿态访问器、离线兜底横幅、顶栏闭环入口等壳层合法接线落位，宿主实测 720 行。
 * 逐条行源见 `docs/研究/接线/接线-X165.md` 基线行源表；本常量只随合法增长上抬，不放开成无限大。
 *
 * 拆分后口径：职责件迁出宿主后，该件内部的回调用点（如返回闭包 onBack()）随之迁出，
 * 对应接线断言跟随到该件源码上检查，不再要求调用点留在宿主文件里；宿主侧仍保留装配调用。
 * 宿主上限 725 未抬——本次是把超量的职责拆出去让宿主回到门槛以内，不是抬高门槛蒙混。
 *
 * 改坏推演：下沉不彻底导致宿主超基线，行数断言先红；旧私有定义残留会被
 * indexOf 扫描命中；回调接线被写成空 lambda，contains 断言红。
 */
class GlobeHostBaselineTest {

    private companion object {
        const val HOST_LIMIT = 725
        const val PASS_FILE_LIMIT = 400
        val hostSource = "io/legado/app/ui/map/globe/host/GlobeScreenHost.kt"
        val replaySource = "io/legado/app/ui/map/globe/host/ReplayConsole.kt"
        val earthPassSource = "io/legado/app/ui/map/globe/host/EarthGlobePass.kt"
        val rendererSource = "io/legado/app/ui/map/globe/host/SkyCanvasRenderer.kt"
        val topBarSource = "io/legado/app/ui/map/globe/host/GlobeTopBar.kt"
        val chipsSource = "io/legado/app/ui/map/globe/host/GlobeLayerChips.kt"
        val cosmoWidgetsSource = "io/legado/app/ui/map/globe/host/GlobeCosmoWidgets.kt"
    }

    private fun sourceRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    private fun read(relative: String): String = File(sourceRoot(), relative).readText()

    @Test
    fun `宿主行数不超 604 基线加五净增口径`() {
        val lines = read(hostSource).lines().size
        assertTrue("GlobeScreenHost.kt 行数 $lines 超过 $HOST_LIMIT 基线口径", lines <= HOST_LIMIT)
    }

    @Test
    fun `下沉后的控制台与地球 pass 文件各自不超四百行`() {
        assertTrue("ReplayConsole.kt 超 $PASS_FILE_LIMIT 行", read(replaySource).lines().size <= PASS_FILE_LIMIT)
        assertTrue("EarthGlobePass.kt 超 $PASS_FILE_LIMIT 行", read(earthPassSource).lines().size <= PASS_FILE_LIMIT)
    }

    @Test
    fun `按职责拆出的顶栏 chips 道相挂件件各自不超四百行`() {
        // 拆分件同样不许无限膨胀：单件上限与控制台 / pass 同口径 400，超线说明该件该再拆。
        assertTrue("GlobeTopBar.kt 超 $PASS_FILE_LIMIT 行", read(topBarSource).lines().size <= PASS_FILE_LIMIT)
        assertTrue("GlobeLayerChips.kt 超 $PASS_FILE_LIMIT 行", read(chipsSource).lines().size <= PASS_FILE_LIMIT)
        assertTrue("GlobeCosmoWidgets.kt 超 $PASS_FILE_LIMIT 行", read(cosmoWidgetsSource).lines().size <= PASS_FILE_LIMIT)
    }

    @Test
    fun `宿主接线下沉聚合入口且回调闭包保留`() {
        val host = read(hostSource)
        assertTrue("宿主应调用 ReplayConsole 聚合入口", host.contains("ReplayConsole("))
        assertTrue("宿主应调用 EarthGlobePass 地球 pass", host.contains("EarthGlobePass("))
        assertTrue("重试闭包 retryAction 接线丢失", host.contains("retryAction"))
        assertTrue("Sheet 关闭 selectStar(null) 接线丢失", host.contains("selectStar(null)"))
        assertTrue("帧节拍 LaunchedEffect(Unit) 丢失", host.contains("LaunchedEffect(Unit)"))
        assertTrue("三棵手势 pointerInput 丢失", host.split("pointerInput").size - 1 >= 3)
        // 返回闭包调用点随顶栏件迁出：断言跟随到 GlobeTopBar 源码，宿主侧仍装配 onBack = onBack。
        val topBar = read(topBarSource)
        assertTrue("顶栏件返回闭包 onBack() 接线丢失", topBar.contains("onBack()"))
    }

    @Test
    fun `D39 反向链路接线 viewport 注入与分野聚焦桥接不丢`() {
        val host = read(hostSource)
        val renderer = read(rendererSource)
        // 改坏推演：尺寸回调漏调 setViewport，地球首击 viewport=0 反查静默返回空，下面这条断言红。
        assertTrue("宿主尺寸回调应注入 skyHandler.setViewport(w, h)", host.contains("skyHandler.setViewport(w, h)"))
        // 改坏推演：renderer 桥接漏转发 fieldLayer.focusRegion，选中态 / 脉冲运行时无消费方，下两行断言红。
        assertTrue("renderer 桥接应转发 fieldLayer.focusRegion", renderer.contains("fieldLayer.focusRegion(region, nowMs)"))
        assertTrue("renderer 桥接应同步选中首项关联星官", renderer.contains("asterismLayer.select(it)"))
    }

    @Test
    fun `宿主无私有控制台与地球 pass 旧定义残留`() {
        val host = read(hostSource)
        val movedDefinitions = listOf(
            "private fun CampaignInfo",
            "private fun CampaignChips",
            "private fun TimelineRow",
            "private fun ControlRow",
            "private fun PowerLegend",
            "private fun projOf",
            "private fun surfaceColor",
        )
        movedDefinitions.forEach { signature ->
            assertTrue(
                "宿主残留旧定义 $signature",
                host.indexOf(signature) < 0,
            )
        }
    }
}
