package io.legado.app.ui2.dailyquote

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 每日一句清单缓存守卫（纯 JVM，只读源码字面量断言）。
 *
 * 覆盖：内置静态资产解析结果进程内缓存，版本号变更（升级 / 重装）后作废重读；
 * 旧的「每次取句都重读 assets 再解析」写法不得回流。
 */
class DailyQuoteCacheContractTest {

    // 提前声明：Kotlin 属性按声明顺序初始化，晚于使用方会报 must be initialized。
    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private val source = File(repositoryRoot, REPO_PATH).readText()

    @Test
    fun `quotes list cached in memory with version invalidation`() {
        assertTrue(source.contains("cachedQuotes"))
        assertTrue(source.contains("cachedVersion"))
        assertTrue(source.contains("BuildConfig.VERSION_CODE"))
        assertTrue(source.contains("cachedVersion == version"))
        // 资产打开解析只留在 loadQuotes 一处，取句入口经缓存回读。
        assertTrue(source.contains("appCtx.assets.open(DAILY_QUOTE_ASSET)"))
    }


    private companion object {
        const val REPO_PATH = "app/src/main/java/io/legado/app/ui2/dailyquote/DailyQuoteRepository.kt"
    }
}
