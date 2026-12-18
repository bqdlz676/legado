package io.legado.app.help.webView

import io.legado.app.core.port.FakeSchedulerPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [WebViewPrewarmPlanner] 纯 JVM 契约测试（GAP-20261218-07：冷启 2s 后台预热 3 个 WebView 入池）。
 *
 * 行为口径（真跑编排器 + 假调度器，不 sleep 真实时间、不依赖 Android）：
 *  1. 排轮只登记延时任务，任务体不同步跑（首帧不阻塞），登记后闲置数仍为 0；
 *  2. 到点后闲置池预填至目标 3；
 *  3. 目标超上限截断到上限，重复排轮 / 重复到点不把闲置数推过上限；
 *  4. 重复 schedule 幂等：只挂第一轮，不叠加第二个延时任务；
 *  5. 复位后撤未到点任务并允许重新排轮。
 *
 * 接线口径（源文核对）：池内预热延时固定 2s、目标对齐池上限；App.kt 冷启后台段调用 prewarm。
 */
class WebViewPrewarmPlannerTest {

    private companion object {
        const val CAP = 3
        const val DELAY = 2_000L
    }

    /** 假闲置池：元素即预热实例，size 供编排器回读；不碰真实 WebView。 */
    private class FakePool {
        val idle = mutableListOf<String>()
        fun createOne() { idle.add("web-${idle.size}") }
    }

    private fun planner(pool: FakePool, scheduler: FakeSchedulerPort, cap: Int = CAP) =
        WebViewPrewarmPlanner(
            cap = cap,
            scheduler = scheduler,
            idleCount = { pool.idle.size },
            createOne = { pool.createOne() },
        )

    @Test
    fun `排轮只登记延时任务，不阻塞首帧`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        planner(pool, scheduler).schedule(CAP, DELAY)

        assertEquals("登记后不跑任务体，闲置数仍为 0", 0, pool.idle.size)
        assertEquals("只挂一个 2s 延时任务", 1, scheduler.pendingCount())
    }

    @Test
    fun `到点后闲置池预填至三个`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        planner(pool, scheduler).schedule(CAP, DELAY)

        scheduler.runAll()

        assertEquals("到点预填至 3", 3, pool.idle.size)
    }

    @Test
    fun `目标超上限截断到上限，不超池`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        planner(pool, scheduler, cap = CAP).schedule(9, DELAY)

        scheduler.runAll()

        assertEquals("目标 9 截断到上限 3", CAP, pool.idle.size)
    }

    @Test
    fun `重复排轮幂等不叠加任务`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        val planner = planner(pool, scheduler)

        planner.schedule(CAP, DELAY)
        planner.schedule(CAP, DELAY)
        planner.schedule(CAP, DELAY)

        assertEquals("重复 schedule 只保留第一轮", 1, scheduler.pendingCount())
    }

    @Test
    fun `到点后再排轮不补建超上限实例`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        val planner = planner(pool, scheduler)

        planner.schedule(CAP, DELAY)
        scheduler.runAll()
        planner.schedule(CAP, DELAY) // 冷启轮次已排过，幂等不再登记

        assertEquals("无第二个待执行任务", 0, scheduler.pendingCount())
        assertEquals("闲置数停在上限 3", CAP, pool.idle.size)
    }

    @Test
    fun `复位后撤销未到点任务并允许重新排轮`() {
        val scheduler = FakeSchedulerPort()
        val pool = FakePool()
        val planner = planner(pool, scheduler)

        planner.schedule(CAP, DELAY)
        planner.reset()
        assertEquals("复位后任务已撤销", 0, scheduler.pendingCount())

        planner.schedule(CAP, DELAY)
        scheduler.runAll()
        assertEquals("复位后可重新排轮并预填至 3", CAP, pool.idle.size)
    }

    @Test
    fun `池内预热延时固定两秒且目标对齐池上限`() {
        val poolSource = poolSource()

        assertTrue(
            "预热延时常量为 2_000ms",
            poolSource.contains("PREWARM_DELAY_MILLIS = 2_000L")
        )
        assertTrue(
            "预热目标对齐池上限 CACHED_WEB_VIEW_MAX_NUM",
            poolSource.contains("PREWARM_TARGET = CACHED_WEB_VIEW_MAX_NUM")
        )
        assertTrue(
            "prewarm 入口委托编排器排轮",
            poolSource.contains("fun prewarm(count: Int = PREWARM_TARGET)")
                    && poolSource.contains("prewarmPlanner.schedule(count, PREWARM_DELAY_MILLIS)")
        )
    }

    @Test
    fun `App 冷启后台段接线 WebView 预热`() {
        val appSource = appSource()
        val asyncSegment = appSource.substringAfter("Coroutine.async {")
            .substringBefore("override fun attachBaseContext")

        assertTrue(
            "后台段调用 WebViewPool.prewarm()",
            asyncSegment.contains("WebViewPool.prewarm()")
        )
        assertTrue(
            "预热调用包在 launch 后台协程内，不进 onCreate 主体",
            asyncSegment.indexOf("launch { runCatching { WebViewPool.prewarm() }") > 0
        )
    }

    private fun poolSource(): String =
        projectFile("src/main/java/io/legado/app/help/webView/WebViewPool.kt").readText()
            .replace("\r\n", "\n")

    private fun appSource(): String =
        projectFile("src/main/java/io/legado/app/App.kt").readText()
            .replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
