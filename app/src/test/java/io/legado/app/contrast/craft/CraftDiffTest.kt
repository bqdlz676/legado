package io.legado.app.contrast.craft

import io.legado.app.core.host.inkalizarin.AlizarinEvent
import io.legado.app.core.host.inkalizarin.InkalizarinHost
import io.legado.app.core.host.inkantimony.InkantimonyEvent
import io.legado.app.core.host.inkantimony.InkantimonyHost
import io.legado.app.core.host.inkapricot.InkapricotEvent
import io.legado.app.core.host.inkapricot.InkapricotHost
import io.legado.app.core.host.inkashen.InkashenEvent
import io.legado.app.core.host.inkashen.InkashenHost
import io.legado.app.core.host.inkasphalt.InkasphaltEvent
import io.legado.app.core.host.inkasphalt.InkasphaltHost
import io.legado.app.core.host.inkazurite.InkazuriteEvent
import io.legado.app.core.host.inkazurite.InkazuriteHost
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * 通用 kernel 与旧机状态机的差分测试。
 *
 * 口径：
 * - 每个折叠规格用固定 seed 生成事件序列；逐事件比对
 *   (stage, lastMark, 各计数值, 两侧参数值, 指标值, 阈值标记)；
 * - 任何一处不等即 fail，断言信息带 `${material}#${eventIndex}`；
 * - 覆盖事件类型：NaN / ±Inf、上下越界、同参数重复、Failed 后再来常规事件、Reset 后恢复。
 *
 * 测试框架与仓库既有 core 测试一致：JUnit4（org.junit）。
 */
class CraftDiffTest {

    /** 通用事件：第一参数 / 第二参数 / 复位。 */
    private sealed class Gen {
        data class Primary(val v: Float) : Gen()
        data class Secondary(val v: Float) : Gen()
        data object Reset : Gen()
    }

    /** 旧机只读视图，计数已折算成通用键位。 */
    private class OldView(
        val stage: String,
        val mark: String,
        val counts: Map<String, Long>,
        val a: Float,
        val b: Float,
        val metric: Float,
        val flag: Boolean,
    )

    private companion object {
        const val SEQUENCES = 200
        const val LEN = 50
        const val SEED = 20261216L
        const val FLOAT_DELTA = 1e-6f
        /** 单次运行最多上报多少条差异：够定位，又不把日志刷爆。 */
        const val MAX_REPORT = 6

        val CANON_KEYS = listOf(
            "events", "clamped", "flag", "idempotent", "success", "rejected", "failed",
        )
    }

    @Test
    fun `折叠规格与旧机逐事件等价`() {
        // 为什么不在循环里直接 assert：一处不等就抛会把"还有哪些物料不等"藏起来。
        // 这里改成先收集差异、一次断言，报告带 物料#序号 与 字段/旧值/新值，直接可定位。
        val report = StringBuilder()
        var total = 0
        for (spec in CraftSpecs.all) {
            val rng = Random(SEED + spec.material.hashCode().toLong())
            var diffs = 0
            for (seq in 0 until SEQUENCES) {
                if (total >= MAX_REPORT) break
                val adapter = buildAdapter(spec)
                val kernel = CraftKernel(spec)
                var last: Gen? = null
                for (i in 0 until LEN) {
                    if (total >= MAX_REPORT) break
                    val event = nextEvent(rng, last, spec)
                    val prevEv = last
                    last = event
                    adapter.dispatch(event)
                    when (event) {
                        is Gen.Primary -> kernel.primary(event.v)
                        is Gen.Secondary -> kernel.secondary(event.v)
                        Gen.Reset -> kernel.reset()
                    }
                    val view = adapter.view()
                    val snapshot = kernel.snapshot()
                    val tag = "${spec.material}#${seq * LEN + i}"

                    fun hit(field: String, old: Any?, now: Any?) {
                        diffs++
                        total++
                        if (total <= MAX_REPORT) {
                            report.append(tag).append(' ').append(field)
                                .append(" 旧=").append(old).append(" 新=").append(now)
                                .append(" ev=").append(event).append(" prev=").append(prevEv)
                                .append(" 旧快照(a=").append(view.a).append(",b=").append(view.b)
                                .append(",m=").append(view.metric).append(",f=").append(view.flag).append(')')
                                .append(" 新快照(a=").append(snapshot.a).append(",b=").append(snapshot.b)
                                .append(",m=").append(snapshot.metric).append(",f=").append(snapshot.flagActive).append(')')
                                .append('\n')
                        }
                    }

                    if (view.stage != kernel.stage.name) hit("stage", view.stage, kernel.stage.name)
                    if (view.mark != kernel.lastMark.name) hit("mark", view.mark, kernel.lastMark.name)
                    // 只比对旧机真正汇报的计数键：不同物料旧统计表的键集不同（如茜素红无 success），
                    // 拿不存在的键去比 0 会把"旧机没这个字段"误判成"行为不等"。
                    for (key in view.counts.keys) {
                        val old = view.counts[key] ?: 0L
                        val now = kernel.countValue(key)
                        if (old != now) hit("count.$key", old, now)
                    }
                    if (abs(view.a - snapshot.a) > FLOAT_DELTA) hit("a", view.a, snapshot.a)
                    if (abs(view.b - snapshot.b) > FLOAT_DELTA) hit("b", view.b, snapshot.b)
                    if (abs(view.metric - snapshot.metric) > FLOAT_DELTA) hit("metric", view.metric, snapshot.metric)
                    if (view.flag != snapshot.flagActive) hit("flag", view.flag, snapshot.flagActive)
                }
            }
        }
        assertTrue("折叠后与旧机不等价（前 $MAX_REPORT 条）：\n$report", report.isEmpty())
    }

    /** 旧机适配器：按规格构造旧 Host、投递事件、回读视图。 */
    private fun buildAdapter(spec: CraftSpec): OldAdapter = when (spec.material) {
        "inkalizarin" -> AlizarinAdapter()
        "inkantimony" -> AntimonyAdapter()
        "inkapricot" -> ApricotAdapter()
        "inkashen" -> AshenAdapter()
        "inkasphalt" -> AsphaltAdapter()
        "inkazurite" -> AzuriteAdapter()
        else -> throw IllegalArgumentException("未收录物料：${spec.material}")
    }

    private interface OldAdapter {
        fun dispatch(event: Gen)
        fun view(): OldView
    }

    // ---- 茜素红 ----
    private inner class AlizarinAdapter : OldAdapter {
        private val host = InkalizarinHost()
        private var mark: String = "OK"

        override fun dispatch(event: Gen) {
            val ev: AlizarinEvent = when (event) {
                is Gen.Primary -> AlizarinEvent.SetRoot(event.v)
                is Gen.Secondary -> AlizarinEvent.SetAlum(event.v)
                Gen.Reset -> AlizarinEvent.Reset
            }
            val result = host.accept(ev)
            mark = result.mark.name
        }

        override fun view(): OldView {
            val stats = host.stats().snapshot()
            val state = host.state()
            val counts = mapOf(
                "events" to (stats["events"] ?: 0).toLong(),
                "clamped" to (stats["clamped"] ?: 0).toLong(),
                "flag" to (stats["purpling"] ?: 0).toLong(),
                "idempotent" to (stats["idempotent"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage().name,
                mark = canonMark(mark),
                counts = counts,
                a = state.spec.rootStrength,
                b = state.spec.alumRatio,
                metric = state.fastness,
                flag = state.purpling,
            )
        }
    }

    // ---- 锑黄墨 ----
    private inner class AntimonyAdapter : OldAdapter {
        private val host = InkantimonyHost()

        override fun dispatch(event: Gen) {
            val ev: InkantimonyEvent = when (event) {
                is Gen.Primary -> InkantimonyEvent.SetPowder(event.v)
                is Gen.Secondary -> InkantimonyEvent.SetTemp(event.v.toInt())
                Gen.Reset -> InkantimonyEvent.Reset
            }
            host.dispatch(ev)
        }

        override fun view(): OldView {
            val stats = host.stats.snapshot()
            val state = host.state
            val counts = mapOf(
                "events" to (stats["eventTotal"] ?: 0).toLong(),
                "clamped" to (stats["clampedCount"] ?: 0).toLong(),
                "flag" to (stats["exudedCount"] ?: 0).toLong(),
                "idempotent" to (stats["idempotentCount"] ?: 0).toLong(),
                "success" to (stats["successCount"] ?: 0).toLong(),
                "rejected" to (stats["rejectedCount"] ?: 0).toLong(),
                "failed" to (stats["failedCount"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage.name,
                mark = canonMark(host.lastMark.name),
                counts = counts,
                a = state.spec.powderMicron,
                b = state.spec.fireTempC.toFloat(),
                metric = state.coverage,
                flag = state.exuded,
            )
        }
    }

    // ---- 墨杏 ----
    private inner class ApricotAdapter : OldAdapter {
        private val host = InkapricotHost()

        override fun dispatch(event: Gen) {
            val ev: InkapricotEvent = when (event) {
                is Gen.Primary -> InkapricotEvent.SetFruits(event.v.toInt())
                is Gen.Secondary -> InkapricotEvent.SetDot(event.v)
                Gen.Reset -> InkapricotEvent.Reset
            }
            host.dispatch(ev)
        }

        override fun view(): OldView {
            val stats = host.stats.snapshot()
            val state = host.state
            val counts = mapOf(
                "events" to (stats["eventTotal"] ?: 0).toLong(),
                "clamped" to (stats["clampedCount"] ?: 0).toLong(),
                "flag" to (stats["piledCount"] ?: 0).toLong(),
                "idempotent" to (stats["idempotentCount"] ?: 0).toLong(),
                "success" to (stats["successCount"] ?: 0).toLong(),
                "rejected" to (stats["rejectedCount"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage.name,
                mark = canonMark(host.lastMark.name),
                counts = counts,
                a = state.spec.fruitCount.toFloat(),
                b = state.spec.dotDensity,
                metric = state.balance,
                flag = state.piled,
            )
        }
    }

    // ---- 墨灰 ----
    private inner class AshenAdapter : OldAdapter {
        private val host = InkashenHost()

        override fun dispatch(event: Gen) {
            val ev: InkashenEvent = when (event) {
                is Gen.Primary -> InkashenEvent.SetCover(event.v)
                is Gen.Secondary -> InkashenEvent.SetColdness(event.v)
                Gen.Reset -> InkashenEvent.Reset
            }
            host.dispatch(ev)
        }

        override fun view(): OldView {
            val stats = host.stats.snapshot()
            val state = host.state
            val counts = mapOf(
                "events" to (stats["eventTotal"] ?: 0).toLong(),
                "clamped" to (stats["clampedCount"] ?: 0).toLong(),
                "flag" to (stats["deadGrayCount"] ?: 0).toLong(),
                "idempotent" to (stats["idempotentCount"] ?: 0).toLong(),
                "success" to (stats["successCount"] ?: 0).toLong(),
                "rejected" to (stats["rejectedCount"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage.name,
                mark = canonMark(host.lastMark.name),
                counts = counts,
                a = state.spec.ashCoverRatio,
                b = state.spec.inkColdness,
                metric = state.desolation,
                flag = state.deadGray,
            )
        }
    }

    // ---- 地沥青 ----
    private inner class AsphaltAdapter : OldAdapter {
        private val host = InkasphaltHost()

        override fun dispatch(event: Gen) {
            val ev: InkasphaltEvent = when (event) {
                is Gen.Primary -> InkasphaltEvent.SetPurity(event.v)
                is Gen.Secondary -> InkasphaltEvent.SetMesh(event.v.toInt())
                Gen.Reset -> InkasphaltEvent.Reset
            }
            host.dispatch(ev)
        }

        override fun view(): OldView {
            val stats = host.stats.snapshot()
            val state = host.state
            val counts = mapOf(
                "events" to (stats["eventTotal"] ?: 0).toLong(),
                "clamped" to (stats["clampedCount"] ?: 0).toLong(),
                "flag" to (stats["bloomCount"] ?: 0).toLong(),
                "idempotent" to (stats["idempotentCount"] ?: 0).toLong(),
                "success" to (stats["successCount"] ?: 0).toLong(),
                "rejected" to (stats["rejectedCount"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage.name,
                mark = canonMark(host.lastMark.name),
                counts = counts,
                a = state.spec.purity,
                b = state.spec.grindMesh.toFloat(),
                metric = state.depth,
                flag = state.bloom,
            )
        }
    }

    // ---- 石青墨 v1 ----
    private inner class AzuriteAdapter : OldAdapter {
        private val host = InkazuriteHost()

        override fun dispatch(event: Gen) {
            val ev: InkazuriteEvent = when (event) {
                is Gen.Primary -> InkazuriteEvent.SetPowder(event.v)
                is Gen.Secondary -> InkazuriteEvent.SetWash(event.v.toInt())
                Gen.Reset -> InkazuriteEvent.Reset
            }
            host.dispatch(ev)
        }

        override fun view(): OldView {
            val stats = host.stats.snapshot()
            val state = host.state
            val counts = mapOf(
                "events" to (stats["eventTotal"] ?: 0).toLong(),
                "clamped" to (stats["clampedCount"] ?: 0).toLong(),
                "flag" to (stats["efflorescentCount"] ?: 0).toLong(),
                "idempotent" to (stats["idempotentCount"] ?: 0).toLong(),
                "success" to (stats["successCount"] ?: 0).toLong(),
                "rejected" to (stats["rejectedCount"] ?: 0).toLong(),
            )
            return OldView(
                stage = host.stage.name,
                mark = canonMark(host.lastMark.name),
                counts = counts,
                a = state.spec.azuritePowderG,
                b = state.spec.washTimes.toFloat(),
                metric = state.blueness,
                flag = state.efflorescent,
            )
        }
    }

    /** 旧机标记名折算成通用标记名。 */
    private fun canonMark(name: String): String = when (name) {
        "OK", "PLAIN" -> "Plain"
        "CLAMPED" -> "Clamped"
        "PURPLING", "EXUDED", "PILED", "DEAD_GRAY", "BLOOM", "EFFLORESCENT" -> "Flag"
        "IDEMPOTENT" -> "Idempotent"
        "REJECTED" -> "Rejected"
        "FAILED", "INVALID", "FAILED_INPUT" -> "Invalid"
        else -> name
    }

    /** 事件生成：保证非有限、越界、重复、复位与常规值都被抽到。 */
    private fun nextEvent(rng: Random, last: Gen?, spec: CraftSpec): Gen {
        val roll = rng.nextInt(100)
        val primarySide = rng.nextBoolean()
        val side = if (primarySide) spec.primary else spec.secondary
        return when {
            roll < 10 -> {
                val nonFinite = when (rng.nextInt(3)) {
                    0 -> Float.NaN
                    1 -> Float.POSITIVE_INFINITY
                    else -> Float.NEGATIVE_INFINITY
                }
                if (primarySide) Gen.Primary(nonFinite) else Gen.Secondary(nonFinite)
            }
            roll < 22 -> {
                val v = side.max + rng.nextInt(10) + 1f
                if (primarySide) Gen.Primary(v) else Gen.Secondary(v)
            }
            roll < 34 -> {
                val v = side.min - rng.nextInt(10) - 1f
                if (primarySide) Gen.Primary(v) else Gen.Secondary(v)
            }
            roll < 50 && last != null -> last
            roll < 85 -> {
                val v = side.min + rng.nextFloat() * (side.max - side.min)
                if (primarySide) Gen.Primary(v) else Gen.Secondary(v)
            }
            else -> Gen.Reset
        }
    }
}
