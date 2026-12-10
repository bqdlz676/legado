package io.legado.app.config

import cn.hutool.crypto.SmUtil
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 国密依赖与混淆保留契约单测（纯 JVM，只用 org.junit；只读源码与依赖类，不引平台时钟）。
 *
 * 覆盖：Hutool SM 工具类反射出方法且 SM3 摘要向量可复现；BouncyCastle 各提供方在混淆规则中
 * 单独保留，不允许用通配整包保留。
 */
class HutoolCryptoDependencyTest {

    @Test
    fun `hutool sm algorithms include their provider`() {
        val methods = SmUtil::class.java.methods
        assertTrue("Hutool SM 工具类必须反射出方法", methods.size >= 1)
        assertEquals(
            "66c7f0f462eeedd9d1f2d46bdc10e4e2" +
                "4167c4875cf2f7a2297da02b8f4ba8e0",
            SmUtil.sm3("abc"),
        )
    }

    @Test
    fun `bouncy castle provider survives release shrinking`() {
        val rules = projectFile("app/proguard-rules.pro").readText()

        assertTrue(rules.contains("-keep class org.bouncycastle.jce.provider.** { *; }"))
        assertTrue(rules.contains("-keep class org.bouncycastle.jcajce.provider.** { *; }"))
        assertTrue(rules.contains("-keep class org.bouncycastle.pqc.jcajce.provider.** { *; }"))
        assertFalse(rules.contains("-keep class org.bouncycastle.** { *; }"))
    }

    private fun projectFile(path: String): File {
        var root = File(requireNotNull(System.getProperty("user.dir")))
        repeat(6) {
            val candidate = File(root, path)
            if (candidate.exists()) return candidate
            root = root.parentFile ?: error("Project root not found for: $path")
        }
        error("Project path not found: $path")
    }
}
