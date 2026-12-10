package io.legado.app.lib.permission

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 权限 Activity 驳回链路接线契约静态扫描（纯 JVM，只用 org.junit；只读源码）。
 *
 * 覆盖：理由被抑制（拒绝计数超阈值）时，先回传空权限结果与提示，再 finish；
 * 回调、提示、收尾三者顺序在位。断言以源码包含与下标顺序为准。
 */
class PermissionActivityContractTest {

    @Test
    fun `suppressed rationale completes the denied request before finishing`() {
        val source = projectFile(
            "app/src/main/java/io/legado/app/lib/permission/PermissionActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val marker = "if (getDenyCount(it) > 5) {"
        assertTrue(source.contains(marker))
        val suppressedRequest = source
            .substringAfter(marker)
            .substringBefore("return")

        val callback = "RequestPlugins.sRequestCallback?.onRequestPermissionsResult("
        val notice = "toastOnUi(rationale)"
        assertTrue(suppressedRequest.contains(notice))
        assertTrue(suppressedRequest.contains(callback))
        assertTrue(suppressedRequest.contains("IntArray(0)"))
        assertTrue(suppressedRequest.indexOf(notice) < suppressedRequest.indexOf(callback))
        assertTrue(suppressedRequest.indexOf(callback) < suppressedRequest.indexOf("finish()"))
    }

    private fun projectFile(path: String): File {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        return generateSequence(File(userDir)) { it.parentFile }
            .map { File(it, path) }
            .first { it.exists() }
    }
}
