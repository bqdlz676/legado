package io.legado.app.constant

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日志导出纯计算单测（纯 JVM，只用 org.junit；时间戳由入参条目携带，内核不取系统钟）。
 *
 * 覆盖：导出文本按时间先后排列，异常类型与消息进入文本；导出结果必须非空且有内容。
 */
class AppLogExportTest {

    @Test
    fun `export text is chronological and includes throwable details`() {
        val text = AppLog.exportText(
            listOf(
                Triple(2_000L, "newer", IllegalStateException("boom")),
                Triple(1_000L, "older", null),
            )
        )

        assertNotNull("导出文本必须非空", text)
        assertTrue("导出文本必须有内容", text.length > 0)
        assertTrue(text.indexOf("older") < text.indexOf("newer"))
        assertTrue(text.contains("IllegalStateException: boom"))
    }
}
