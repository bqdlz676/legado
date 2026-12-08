package io.legado.app.ui.book.read.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 落文 · 阅读位置版本令牌单测（纯 JVM）。
 *
 * 快照签发后版本未变则仍属当前；任一改动 markChanged 后旧快照失效，
 * 迟到的自动重载不再享有复位权限。
 */
class ReadPositionVersionTest {

    @Test
    fun `a late automatic reload loses reset permission after user movement`() {
        val version = ReadPositionVersion()
        val requestVersion = version.snapshot()

        assertEquals(true, version.isCurrent(requestVersion))
        version.markChanged()
        assertFalse(version.isCurrent(requestVersion))
    }
}
