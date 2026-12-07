package io.legado.app.core.typescale.step

/**
 * 档位跃迁留痕（不可变）。
 *
 * 〔口径〕时间戳一律由调用方以 [nowMs] 入参注入，本层不读系统钟，保证纯 JVM 可测。
 *  - [Stay]：下标未变，档位保持。
 *  - [MoveUp]：向大字号档跃迁，[steps] 为跨过的档数。
 *  - [MoveDown]：向小字号档跃迁，[steps] 为跨过的档数。
 *  - [Invalid]：下标越界或序列非法，不产生有效跃迁。
 */
sealed class StepTrail {

    abstract val nowMs: Long

    data class Stay(override val nowMs: Long, val index: Int, val rung: Float) : StepTrail()

    data class MoveUp(
        override val nowMs: Long,
        val fromIndex: Int,
        val toIndex: Int,
        val rung: Float,
        val steps: Int,
    ) : StepTrail()

    data class MoveDown(
        override val nowMs: Long,
        val fromIndex: Int,
        val toIndex: Int,
        val rung: Float,
        val steps: Int,
    ) : StepTrail()

    data class Invalid(override val nowMs: Long, val reason: String) : StepTrail()
}

/**
 * 档位轨迹判定：对比前后两个档位下标，产出跃迁留痕。
 *
 * 〔规则〕
 *  - 任一下标越界、序列非法 → [StepTrail.Invalid]；不在层内修补越界下标。
 *  - 同下标 → [StepTrail.Stay]；跨档数 = 下标差绝对值，方向按下标增减。
 */
object StepTrailRecorder {

    fun trace(scale: StepScale, fromIndex: Int, toIndex: Int, nowMs: Long): StepTrail {
        if (!scale.isValid) return StepTrail.Invalid(nowMs, "scale-invalid")
        if (fromIndex < 0 || fromIndex >= scale.size || toIndex < 0 || toIndex >= scale.size) {
            return StepTrail.Invalid(nowMs, "index-out-of-range")
        }
        val rung = scale.at(toIndex)
        return when {
            fromIndex == toIndex -> StepTrail.Stay(nowMs, toIndex, rung)
            toIndex > fromIndex -> StepTrail.MoveUp(nowMs, fromIndex, toIndex, rung, toIndex - fromIndex)
            else -> StepTrail.MoveDown(nowMs, fromIndex, toIndex, rung, fromIndex - toIndex)
        }
    }
}
