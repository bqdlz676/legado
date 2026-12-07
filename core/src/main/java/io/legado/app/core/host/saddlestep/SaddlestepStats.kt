package io.legado.app.core.host.saddlestep

/**
 * 脚力分阶统计件。
 * 口径：samples 为提交里程总数，validSamples 为成功落阶条数；
 * 五个档位各计命中次数，平均里程只对成功落阶条目取算术平均；
 * fastestBand 为最快落档汉文名，maxMileageKm 为有效条目最大里程，
 * boundaryHitCount 为恰好压线的条目数。统计件沿用 data class 默认实现。
 */
data class StepStats(
    val samples: Int,
    val validSamples: Int,
    val hobbleCount: Int,
    val steadyCount: Int,
    val trotCount: Int,
    val expressCount: Int,
    val flyCount: Int,
    val avgMileageKm: Double,
    val fastestBand: String,
    val maxMileageKm: Double,
    val boundaryHitCount: Int
) {

    /** 快照：留存当前统计副本，避免被后续分阶改动。 */
    fun snapshot(): StepStats = copy()

    companion object {
        /** 空统计：计数与平均里程全零，最快档记空串。 */
        val Empty = StepStats(
            samples = 0,
            validSamples = 0,
            hobbleCount = 0,
            steadyCount = 0,
            trotCount = 0,
            expressCount = 0,
            flyCount = 0,
            avgMileageKm = 0.0,
            fastestBand = "",
            maxMileageKm = 0.0,
            boundaryHitCount = 0
        )

        /**
         * 从一批分阶状态汇总。
         * 为什么聚合放统计件：档位计数口径集中维护，调整分档统计时只改这里；
         * 有效条目为零时平均里程与极值归零，避免除零与空表取极值异常。
         */
        fun fromStates(states: List<StepState>): StepStats {
            val valid = states.filter { it.code == StepCode.OK && it.band != null }
            var hobble = 0
            var steady = 0
            var trot = 0
            var express = 0
            var fly = 0
            for (state in valid) {
                when (state.band) {
                    StepBand.HOBBLE -> hobble += 1
                    StepBand.STEADY -> steady += 1
                    StepBand.TROT -> trot += 1
                    StepBand.EXPRESS -> express += 1
                    StepBand.FLY -> fly += 1
                    null -> Unit
                }
            }
            val avg = if (valid.isEmpty()) 0.0 else valid.sumOf { it.mileageKm } / valid.size
            val maxMileage = if (valid.isEmpty()) 0.0 else valid.maxOf { it.mileageKm }
            val fastest = valid.maxByOrNull { it.band?.ordinal ?: 0 }?.band?.label ?: ""
            // 压线条目：里程等于四个边界之一，归属按下界归本档，这里单独计数便于复核。
            val boundaryHits = valid.count { state ->
                StepTable.boundaryValues().any { it == state.mileageKm }
            }
            return StepStats(
                samples = states.size,
                validSamples = valid.size,
                hobbleCount = hobble,
                steadyCount = steady,
                trotCount = trot,
                expressCount = express,
                flyCount = fly,
                avgMileageKm = avg,
                fastestBand = fastest,
                maxMileageKm = maxMileage,
                boundaryHitCount = boundaryHits
            )
        }
    }
}
