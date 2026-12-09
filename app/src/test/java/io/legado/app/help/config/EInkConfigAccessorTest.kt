package io.legado.app.help.config

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 墨水屏静态开关 · AppConfig 访问器接线契约（纯 JVM 源码文本断言，不依赖 SP / Android 运行时）。
 *
 * 覆盖：`noParticle` / `no3D` 两个只读访问器存在、缺省 false、分别绑定
 * [io.legado.app.constant.PreferKey.noParticle] / [io.legado.app.constant.PreferKey.no3D]。
 * 访问器求值本身走 `appCtx.getPrefBoolean`，属 Android 上下文，不在本件内实例化。
 */
class EInkConfigAccessorTest {

    @Test
    fun `noParticle accessor defaults off and binds its prefer key`() {
        val config = source("help/config/AppConfig.kt")
        assertTrue(config.contains("val noParticle: Boolean"))
        assertTrue(
            config.contains("get() = appCtx.getPrefBoolean(PreferKey.noParticle, false)"),
        )
    }

    @Test
    fun `no3D accessor defaults off and binds its prefer key`() {
        val config = source("help/config/AppConfig.kt")
        assertTrue(config.contains("val no3D: Boolean"))
        assertTrue(
            config.contains("get() = appCtx.getPrefBoolean(PreferKey.no3D, false)"),
        )
    }

    @Test
    fun `both accessors sit beside the existing noAnimScrollPage pattern`() {
        val config = source("help/config/AppConfig.kt")
        val anchor = config.indexOf("val noAnimScrollPage: Boolean")
        assertTrue(anchor >= 0)
        val tail = config.substring(anchor)
        assertTrue(tail.indexOf("val noParticle: Boolean") in 1..tail.indexOf("val no3D: Boolean"))
        assertTrue(tail.contains("val no3D: Boolean"))
    }

    private fun source(path: String): String = sequenceOf(
        File("src/main/java/io/legado/app/$path"),
        File("app/src/main/java/io/legado/app/$path"),
    ).first { it.isFile }.readText().replace("\r\n", "\n")
}
