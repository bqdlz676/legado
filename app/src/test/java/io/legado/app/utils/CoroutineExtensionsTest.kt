package io.legado.app.utils

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 可取消版 `runCatching` 的异常分流契约守卫。
 *
 * 守三条：正常块回传结果；普通业务异常包成失败结果；`CancellationException` 必须原样重抛、
 * 不能被收进失败结果——否则协程取消会被吞掉，上级作用域收不到取消信号。
 */
class CoroutineExtensionsTest {

    @Test
    fun `successful block returns its value`() {
        val result = runCatchingCancellable { "success" }

        assertEquals("success", result.getOrThrow())
    }

    @Test
    fun `ordinary exception is captured as failure`() {
        val exception = IllegalStateException("failed")

        val result = runCatchingCancellable<Unit> {
            throw exception
        }

        assertSame(exception, result.exceptionOrNull())
    }

    @Test
    fun `cancellation exception is rethrown`() {
        val exception = CancellationException("cancelled")

        val thrown = assertThrows(CancellationException::class.java) {
            runCatchingCancellable<Unit> {
                throw exception
            }
        }

        assertSame(exception, thrown)
    }
}
