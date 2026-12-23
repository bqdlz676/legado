package io.legado.app.help

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * WebDav 装配时序守卫（纯 JVM，只读源码字面量断言）。
 *
 * 覆盖：首触线程不再被 runBlocking 同步网络阻塞；装配交给 IO 后台作用域一次发起，
 * suspend 入口先等装配收口再读授权态；旧的 init 内 runBlocking 写法不得回流。
 */
class AppWebDavContractTest {

    // 提前声明：Kotlin 属性按声明顺序初始化，晚于使用方会报 must be initialized。
    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private val source = File(repositoryRoot, WEBDAV_PATH).readText()

    @Test
    fun `init does not block first touch thread with runBlocking`() {
        assertFalse(source.contains("runBlocking"))
        assertTrue(source.contains("CoroutineScope(SupervisorJob() + Dispatchers.IO)"))
        assertTrue(source.contains("kickConfig()"))
    }

    @Test
    fun `suspend entries await configured authorization before use`() {
        // 13 个对外 suspend 入口先 awaitConfigured；定义体本身不计入调用。
        assertTrue(source.contains("private suspend fun awaitConfigured()"))
        assertTrue(source.split("awaitConfigured()").size - 1 >= 13)
    }


    private companion object {
        const val WEBDAV_PATH = "app/src/main/java/io/legado/app/help/AppWebDav.kt"
    }
}
