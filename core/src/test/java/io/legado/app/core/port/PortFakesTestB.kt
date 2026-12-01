package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 端口假实现契约单测 · B 组：调度触发 / 剪贴板 / 通知 / 字体解析 / 图像测量（纯 JVM，零 Android）。
 *
 * 本组只钉内存 Fake 的行为口径，不锁生产实现；每条用例对应一个端口契约判据。
 */
class PortFakesTestB {

    // ---- SchedulerPort ----

    @Test
    fun `scheduler posts task and runAll executes pending ones`() {
        // 依据：SchedulerPort.postDelayed；FakeSchedulerPort.runAll 按登记顺序执行未取消任务
        val scheduler = FakeSchedulerPort()
        val executed = mutableListOf<String>()
        scheduler.postDelayed({ executed.add("first") }, 100L)
        scheduler.postDelayed({ executed.add("second") }, 200L)

        assertEquals(2, scheduler.pendingCount())
        assertEquals(2, scheduler.runAll())
        assertEquals(listOf("first", "second"), executed)
        assertEquals(0, scheduler.pendingCount())
    }

    @Test
    fun `scheduler cancel prevents the task from running`() {
        // 依据：SchedulerPort.cancel —— 撤掉尚未执行的任务；已取消不计入待执行
        val scheduler = FakeSchedulerPort()
        val executed = mutableListOf<String>()
        val handle = scheduler.postDelayed({ executed.add("cancelled") }, 50L)
        scheduler.cancel(handle)

        assertEquals(0, scheduler.pendingCount())
        assertEquals(0, scheduler.runAll())
        assertTrue(executed.isEmpty())
    }

    // ---- ClipboardPort ----

    @Test
    fun `clipboard text round trip and blank write clears slot`() {
        // 依据：ClipboardPort.readText/writeText；空串视为清空
        val clipboard = FakeClipboardPort()
        assertNull(clipboard.readText())

        clipboard.writeText("潇湘馆")
        assertEquals("潇湘馆", clipboard.readText())

        clipboard.writeText("")
        assertNull(clipboard.readText())
    }

    // ---- NotificationPort ----

    @Test
    fun `notify records by id and cancel removes it`() {
        // 依据：NotificationPort.notify/cancel；同标识覆盖语义
        val notifications = FakeNotificationPort()
        assertTrue(notifications.notify("plan-1", "夜读提醒", "第三回待续"))
        assertEquals(1, notifications.snapshot().size)

        notifications.notify("plan-1", "夜读提醒", "已读完")
        assertEquals("已读完", notifications.snapshot()["plan-1"]?.body)

        notifications.cancel("plan-1")
        assertTrue(notifications.snapshot().isEmpty())
    }

    @Test
    fun `notification blank id is rejected as false`() {
        // 依据：NotificationPort.notify —— 空标识返回 false，不入表
        val notifications = FakeNotificationPort()
        assertFalse(notifications.notify("", "标题", "正文"))
        assertTrue(notifications.snapshot().isEmpty())
    }

    // ---- FontParsePort ----

    @Test
    fun `font parse returns meta for known bytes and null otherwise`() {
        // 依据：FontParsePort.parse；损坏 / 不支持返回 null
        val known = "font-bytes".toByteArray()
        val meta = FontMeta(family = "宋体", weight = 400, italic = false)
        val parser: FontParsePort = FakeFontParsePort(listOf(known to meta))

        assertEquals(meta, parser.parse(known))
        assertNull(parser.parse("other-bytes".toByteArray()))
    }

    // ---- ImageMeasurePort ----

    @Test
    fun `image measure returns size for known bytes and null otherwise`() {
        // 依据：ImageMeasurePort.measure；损坏 / 不支持返回 null
        val known = "image-bytes".toByteArray()
        val size = ImageSize(width = 120, height = 160)
        val measure: ImageMeasurePort = FakeImageMeasurePort(listOf(known to size))

        assertEquals(size, measure.measure(known))
        assertNull(measure.measure("other-bytes".toByteArray()))
        assertEquals(120, measure.measure(known)?.width)
        assertEquals(160, measure.measure(known)?.height)
    }
}
