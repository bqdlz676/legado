package io.legado.app.help

import io.legado.app.core.port.ClockPort
import io.legado.app.data.entities.BaseSource
import io.legado.app.exception.ConcurrentException
import io.legado.app.exception.NoStackTraceException
import io.legado.app.model.analyzeRule.AnalyzeUrl.ConcurrentRecord
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

class ConcurrentRateLimiter(
    source: BaseSource?,
    // 时间敏感点：限流窗口的起点与窗口内外判定都从本端口取时；排班引擎接管时注入可固定时钟。
    private val clock: ClockPort = SystemClockPort,
) {

    companion object {
        val concurrentRecordMap = ConcurrentHashMap<String, ConcurrentRecord>()

        // 排队等待总预算：超过即放弃排队交上层按失败兜底，避免争用下无限 delay/ sleep 直到协程或线程被取消。
        private const val MAX_WAIT_MILLIS = 30_000L

        // 时间敏感点：静态配置刷新时新记录的窗口起点；companion 无实例入口，持一份默认时钟。
        private val clock: ClockPort = SystemClockPort

        /**
         * 更新并发率
         */
        fun updateConcurrentRate(key: String, concurrentRate: String) {
            concurrentRecordMap.compute(key) { _, record ->
                try {
                    val rateIndex = concurrentRate.indexOf("/")
                    when {
                        rateIndex > 0 -> {
                            val accessLimit = concurrentRate.take(rateIndex).toInt()
                            val interval = concurrentRate.substring(rateIndex + 1).toInt()
                            if (accessLimit <= 0 || interval <= 0) throw NumberFormatException()
                            ConcurrentRecord(
                                record?.time ?: clock.nowMillis(),
                                accessLimit,
                                interval,
                                record?.frequency ?: 0
                            )
                        }
                        concurrentRate.toInt() > 0 -> {
                            ConcurrentRecord(
                                record?.time ?: clock.nowMillis(),
                                1,
                                concurrentRate.toInt(),
                                record?.frequency ?: 0
                            )
                        }
                        else -> record
                    }
                } catch (_: NumberFormatException) {
                    record
                }
            }
        }
    }

    private val concurrentRate = source?.concurrentRate
    private val key = source?.getKey()
    /**
     * 开始访问,并发判断
     *
     * 可见性为 internal（非 private）：纯 JVM 单测需直达单次判定，避开外层
     * `getConcurrentRecordBlocking`/`getConcurrentRecord` 的 sleep 重试环——
     * 固定时钟下重试不会推进，直达单次判定才能断言「窗口内拒绝」。生产调用方零改动。
     */
    @Throws(ConcurrentException::class)
    internal fun fetchStart(): ConcurrentRecord? {
        if (concurrentRate.isNullOrEmpty() || concurrentRate == "0") {
            return null
        }
        val key = key ?: return null
        var isNewRecord = false
        val fetchRecord = concurrentRecordMap.computeIfAbsent(key) {
            isNewRecord = true
            val rateIndex = concurrentRate.indexOf("/")
            if (rateIndex > 0) {
                val accessLimit = concurrentRate.take(rateIndex).toIntOrNull() ?: 1
                val interval = concurrentRate.substring(rateIndex + 1).toIntOrNull() ?: 0
                // 时间敏感点：新限流记录的窗口起点，决定后续 interval 内是否放行。
                ConcurrentRecord(clock.nowMillis(), accessLimit, interval, 1)
            }
            else {
                // 时间敏感点：单次数限流记录的窗口起点（interval 取并发率数值）。
                ConcurrentRecord(clock.nowMillis(),1,concurrentRate.toIntOrNull() ?: 0, 1)
            }
        }
        if (isNewRecord) return fetchRecord
        val waitTime: Long = synchronized(fetchRecord) {
            //并发控制为 次数/毫秒 , 非并发实际为1/毫秒
            val nextTime = fetchRecord.time + fetchRecord.interval.toLong()
            // 时间敏感点：窗口内外判定基准时刻；越过 nextTime 即重置窗口，未越过按剩余间隔排队。
            val nowTime = clock.nowMillis()
            if (nowTime >= nextTime) {
                //已经过了限制时间,重置开始时间
                fetchRecord.time = nowTime
                fetchRecord.frequency = 1
                return@synchronized 0
            }
            if (fetchRecord.frequency < fetchRecord.accessLimit) {
                fetchRecord.frequency ++
                return@synchronized 0
            } else {
                return@synchronized nextTime - nowTime
            }
        }
        if (waitTime > 0) {
            throw ConcurrentException(
                "根据并发率还需等待${waitTime}毫秒才可以访问",
                waitTime = waitTime
            )
        }
        return fetchRecord
    }

    /**
     * 获取并发记录，若处于并发限制状态下则会等待
     */
    suspend fun getConcurrentRecord(): ConcurrentRecord? {
        val deadline = clock.nowMillis() + MAX_WAIT_MILLIS
        while (true) {
            // 取消立即退出，而不是等下一次 delay 唤醒才响应。
            currentCoroutineContext().ensureActive()
            try {
                return fetchStart()
            } catch (e: ConcurrentException) {
                if (clock.nowMillis() >= deadline) {
                    throw NoStackTraceException("并发限流等待超时")
                }
                delay(e.waitTime)
            }
        }
    }

    fun getConcurrentRecordBlocking(): ConcurrentRecord? {
        val deadline = clock.nowMillis() + MAX_WAIT_MILLIS
        while (true) {
            try {
                return fetchStart()
            } catch (e: ConcurrentException) {
                if (clock.nowMillis() >= deadline) {
                    throw NoStackTraceException("并发限流等待超时")
                }
                Thread.sleep(e.waitTime)
            }
        }
    }

    suspend inline fun <T> withLimit(block: () -> T): T {
        getConcurrentRecord()
        return block()
    }

    inline fun <T> withLimitBlocking(block: () -> T): T {
        getConcurrentRecordBlocking()
        return block()
    }

}
