package io.legado.app.core.host.exlibsign

import io.legado.app.core.host.exlibsign.ExlibsignEvent
import io.legado.app.core.host.exlibsign.ExlibsignMark
import io.legado.app.core.host.exlibsign.ExlibsignStage
import io.legado.app.core.host.exlibsign.ExlibsignState
import io.legado.app.core.host.exlibsign.ExlibsignStats
import io.legado.app.core.host.exlibsign.StrokePoint

/**
 * 签名笔迹状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 采样点少于 2 判 Empty，构不成笔迹，计 short。
 * - ② 笔迹长度按曼哈顿折线逐段累加：|dx| + |dy|，全整数。
 * - ③ 封笔时刻晚于当前时刻判 Failed（时钟倒挂），计 future。
 * - ④ 龄期 = nowMs - sealMs，超过 60000 ms 判过期；恰好 60000 ms 仍在效期内。
 * - ⑤ 四态 Ready / Degraded(已过期) / Empty(笔迹过短) / Failed(时间倒挂或负戳)。
 *
 * Host 不取系统时钟：nowMs 一律由事件入参带入。
 */
class ExlibsignHost {

    private companion object {
        /** 过期阈：60000 ms，恰好等于该值仍算在效期内（判据④）。 */
        const val EXPIRY_THRESHOLD_MS = 60_000L
    }

    /** 当前笔迹度量快照（不可变，外部只读）。 */
    var state: ExlibsignState = ExlibsignState(
        points = emptyList(),
        strokeLength = 0,
        sealMs = 0L,
        ageMs = 0L,
        expired = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ExlibsignStage = ExlibsignStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ExlibsignMark = ExlibsignMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExlibsignStats = ExlibsignStats.Empty
        private set

    private var points: List<StrokePoint> = emptyList()
    private var strokeLength = 0
    private var sealMs = 0L
    private var ageMs = 0L
    private var expired = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ExlibsignEvent): ExlibsignState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ExlibsignEvent.Sign -> onSign(event.points, event.sealMs)
            is ExlibsignEvent.Tick -> onTick(event.nowMs)
            is ExlibsignEvent.Reset -> onReset()
        }
    }

    private fun onSign(raw: List<StrokePoint>, seal: Long): ExlibsignState {
        if (stage == ExlibsignStage.Failed) {
            return reject()
        }
        if (seal < 0L) {
            stage = ExlibsignStage.Failed
            sealMs = seal
            expired = false
            ageMs = 0L
            lastMark = ExlibsignMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (raw.size < 2) {
            points = raw
            strokeLength = 0
            sealMs = seal
            ageMs = 0L
            expired = false
            lastMark = ExlibsignMark.SHORT
            stats = stats.copy(shortCount = stats.shortCount + 1)
            refreshStage()
            return publish()
        }
        var length = 0
        for (i in 1 until raw.size) {
            val dx = raw[i].x - raw[i - 1].x
            val dy = raw[i].y - raw[i - 1].y
            length += abs(dx) + abs(dy)
        }
        points = raw
        strokeLength = length
        sealMs = seal
        ageMs = 0L
        expired = false
        lastMark = ExlibsignMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onTick(nowMs: Long): ExlibsignState {
        if (stage == ExlibsignStage.Failed) {
            return reject()
        }
        if (nowMs < 0L || points.size < 2) {
            return reject()
        }
        val age = nowMs - sealMs
        if (age < 0L) {
            stage = ExlibsignStage.Failed
            expired = false
            ageMs = age
            lastMark = ExlibsignMark.FUTURE
            stats = stats.copy(futureCount = stats.futureCount + 1)
            return publish()
        }
        ageMs = age
        expired = age > EXPIRY_THRESHOLD_MS
        lastMark = if (expired) ExlibsignMark.EXPIRED else ExlibsignMark.PLAIN
        if (expired) {
            stats = stats.copy(expiredCount = stats.expiredCount + 1)
        } else {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): ExlibsignState {
        points = emptyList()
        strokeLength = 0
        sealMs = 0L
        ageMs = 0L
        expired = false
        stage = ExlibsignStage.Empty
        lastMark = ExlibsignMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ExlibsignStage.Failed) {
            return
        }
        stage = when {
            points.size < 2 -> ExlibsignStage.Empty
            expired -> ExlibsignStage.Degraded
            else -> ExlibsignStage.Ready
        }
    }

    private fun reject(): ExlibsignState {
        lastMark = ExlibsignMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun abs(v: Int): Int = if (v < 0) -v else v

    private fun publish(): ExlibsignState {
        state = ExlibsignState(
            points = points,
            strokeLength = strokeLength,
            sealMs = sealMs,
            ageMs = ageMs,
            expired = expired,
        )
        return state
    }
}
