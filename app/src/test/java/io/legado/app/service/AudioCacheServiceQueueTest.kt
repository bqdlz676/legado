package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 音频缓存服务空闲停机的队列判据契约守卫。
 *
 * 守的边界：旧 worker 只在服务真正空闲——既无在跑 worker 也无排队任务——才停止；
 * 任一在跑或排队都继续挂着，避免把还没做完的缓存任务掐掉。
 */
class AudioCacheServiceQueueTest {

    @Test
    fun `old worker stops only after the service is truly idle`() {
        assertNull(audioCacheIdleStopId(7, hasWorker = true, hasQueuedTask = false))
        assertNull(audioCacheIdleStopId(7, hasWorker = false, hasQueuedTask = true))
        assertEquals(7, audioCacheIdleStopId(7, hasWorker = false, hasQueuedTask = false))
    }
}
