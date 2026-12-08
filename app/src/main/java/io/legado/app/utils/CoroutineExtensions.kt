package io.legado.app.utils

import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TimeoutCancellationException(msg: String) : CancellationException(msg)

/**
 * 带取消语义的兜底执行：普通异常收进 Result，取消异常原样抛出。
 * 为什么取消必须重抛：CancellationException 是协程取消链信号，收进 Result 会中断上层取消传播。
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

/**
 * 超时抛 [TimeoutCancellationException] 的挂起包装；超时与完成都只续接一次。
 * 为什么用 suspendCancellableCoroutine：让外部取消能沿挂起点传播，而不是把异常闷在内部协程里。
 */
suspend fun <T> withTimeoutAsync(delayMillis: Long, block: suspend CoroutineScope.() -> T): T {
    return suspendCancellableCoroutine { cout ->
        Coroutine.async(context = cout.context) {
            launch {
                delay(delayMillis)
                if (!cout.isCompleted) {
                    cout.resumeWithException(TimeoutCancellationException("Timed out waiting for $delayMillis ms"))
                }
            }
            val result = block()
            if (!cout.isCompleted) {
                cout.resume(result)
            }
        }
    }
}

/**
 * 超时回 null 的挂起包装；其余异常照常向上抛，不被吞成 null。
 * 为什么单独留可空兜底：调用方允许超时降级为缺省值时，不必再包一层 try/catch。
 */
suspend fun <T> withTimeoutOrNullAsync(delayMillis: Long, block: suspend CoroutineScope.() -> T): T? {
    return try {
        withTimeoutAsync(delayMillis, block)
    } catch (e: TimeoutCancellationException) {
        null
    }
}
