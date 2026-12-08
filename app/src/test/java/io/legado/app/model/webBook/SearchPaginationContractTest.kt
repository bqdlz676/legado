package io.legado.app.model.webBook

import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * 翻页命令归属权契约单测（纯 JVM，并发段走注入执行器）：旧命令 / 迟到完成作废、
 * 收尾回调先于下一页注册、源码回证派发不推高页码、游标只在成功分支前进。
 */
class SearchPaginationContractTest {

    @Test
    fun ownerRejectsDuplicatesAndLateCompletion() {
        val owner = SearchPageOwner()
        val first = Job()
        val second = Job()
        val third = Job()

        assertFalse(owner.complete(null) {})
        assertEquals(true, owner.register(first))
        assertFalse(owner.register(second))
        assertEquals(true, owner.complete(first) {})
        assertEquals(true, owner.register(second))
        assertFalse(owner.complete(first) {})
        assertFalse(owner.register(third))
        assertSame(second, owner.cancel())
    }

    @Test
    fun terminalCallbackFinishesBeforeNextPageCanStart() {
        val owner = SearchPageOwner()
        val first = Job()
        val second = Job()
        val callbackStarted = CountDownLatch(1)
        val releaseCallback = CountDownLatch(1)
        val replacementStarted = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        assertTrue(owner.register(first))
        try {
            val completion = executor.submit<Boolean> {
                owner.complete(first) {
                    callbackStarted.countDown()
                    releaseCallback.await(5, TimeUnit.SECONDS)
                }
            }
            assertTrue(callbackStarted.await(5, TimeUnit.SECONDS))
            val replacement = executor.submit<Boolean> {
                replacementStarted.countDown()
                owner.register(second)
            }

            assertTrue(replacementStarted.await(5, TimeUnit.SECONDS))
            assertThrows(TimeoutException::class.java) {
                replacement.get(100, TimeUnit.MILLISECONDS)
            }
            releaseCallback.countDown()
            assertTrue(completion.get(5, TimeUnit.SECONDS))
            assertTrue(replacement.get(5, TimeUnit.SECONDS))
            assertSame(second, owner.cancel())
        } finally {
            releaseCallback.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun searchModelUsesOwnerBeforeJobStartAndAdvancesCursorOnlyOnSuccess() {
        val source = projectFile(
            "src/main/java/io/legado/app/model/webBook/SearchModel.kt"
        ).readText()
        val search = source.section(
            "fun search(searchId: Long, key: String)",
            "private fun startSearch()"
        )
        val launch = source.section("private fun startSearch()", "private suspend fun mergeItems")

        assertTrue(search.contains("synchronized(pageOwner)"))
        assertTrue(
            search.indexOf("pageOwner.isRunning()") in 0..<search.indexOf("startSearch()")
        )
        // Q-179 N1：派发路径不再自增页码；同 id 重试不推高页号。
        assertFalse("search() 派发时不得再自增页码", search.contains("searchPage++"))
        assertFalse("派发路径不得直接推进游标", search.contains("markSuccess()"))
        assertTrue(
            launch.indexOf("CoroutineStart.LAZY") in 0..<launch.indexOf("pageOwner.register(job)")
        )
        assertTrue(launch.indexOf("pageOwner.register(job)") < launch.indexOf("job.start()"))
        assertTrue(launch.contains("pageOwner.complete(context[Job])"))
        // 页码前进只允许出现在成功收口分支（onCompletion error == null）。
        assertTrue(launch.contains("pageCursor.markSuccess()"))
        // 新检索分支必须把游标复位到第 1 页（换词不从上一轮页号续起）。
        assertTrue(search.contains("pageCursor.reset()"))
        assertTrue(
            source.section("fun close()", "interface CallBack")
                .contains("pageOwner.cancel()?.cancel()")
        )
        assertTrue(
            source.section("fun close()", "interface CallBack")
                .contains("pageCursor.reset()")
        )
    }

    private fun String.section(startMarker: String, endMarker: String): String {
        val start = indexOf(startMarker)
        val end = indexOf(endMarker, start + startMarker.length)
        assertTrue("Missing section start: $startMarker", start >= 0)
        assertTrue("Missing section end: $endMarker", end > start)
        return substring(start, end)
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")
}
