package io.legado.app.base.adapter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 列表 Diff 生命周期接线契约静态扫描（纯 JVM，只用 org.junit；只读源码）。
 *
 * 覆盖：Diff 结果只在主线程、且页面处于 resumed 时应用；不挂 handler.post / @post，
 * 生命周期退出不残留消息回调。断言以源码包含为准。
 */
class RecyclerAdapterDiffLifecycleTest {

    @Test
    fun `diff result is applied on main only while resumed`() {
        val source = projectFile(
            "src/main/java/io/legado/app/base/adapter/RecyclerAdapter.kt"
        ).readText().replace("\r\n", "\n")
        val diffBlock = source.substringAfter("diffJob = Coroutine.async")
            .substringBefore("fun setItem(")
        val lifecycleBlock = source.substringAfter("fun upResumed(")
            .substringBefore("private fun isHeader")

        assertTrue(diffBlock.contains("withContext(Main)"))
        assertTrue(diffBlock.contains("if (!isResumed || diffResult == null)"))
        assertFalse(diffBlock.contains("handler.post"))
        assertFalse(diffBlock.contains("@post"))
        assertFalse(lifecycleBlock.contains("removeCallbacksAndMessages"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
