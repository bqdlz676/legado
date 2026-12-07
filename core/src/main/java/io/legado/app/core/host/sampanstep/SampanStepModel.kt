package io.legado.app.core.host.sampanstep

// 航速五阶：泊（停泊）/摇（摇橹）/行（行舟）/驰（疾驰）/奔（奔浪）。
// 阶边界写死在枚举下界上，单位为节（海里/小时），供漕运注记给航速上色与排序。
// 为什么按节不按千米每小时：漕运史料与舟楫注记惯用航速节，口径统一后不做二次换算。
enum class SampanStepBand(val lower: Double, val label: String, val motion: String) {
    BERTH(0.0, "泊", "泊舟"),
    ROCK(1.0, "摇", "摇橹"),
    ROW(3.0, "行", "行舟"),
    FLY(6.0, "驰", "疾驰"),
    RUN(10.0, "奔", "奔浪");

    companion object {
        // 等值归属写死：恰好落在下界上归入本档（下界含、上界不含）。
        // 为什么下界含：靠岸加速先进入摇橹档，边界样本归入更高一阶，避免在两档间摇摆。
        fun of(speed: Double): SampanStepBand {
            val v = if (speed.isNaN()) 0.0 else speed
            return when {
                v >= RUN.lower -> RUN
                v >= FLY.lower -> FLY
                v >= ROW.lower -> ROW
                v >= ROCK.lower -> ROCK
                else -> BERTH
            }
        }
    }
}

// 一条航速采样：speed 为瞬时航速（节）。
data class SampanStepSample(
    val speed: Double
)

// 失败码枚举写死：注记层按码分流，脏值不参与分档。
// 为什么不用异常：翻页链路要求解析失败可恢复，越界与脏值都走返回对象，不向上抛。
enum class SampanStepError {
    E_NAN,          // 航速为 NaN，无法比较落档
    E_INF,          // 航速为无穷大，属上游数据错误
    E_NEGATIVE      // 航速为负，航速没有物理意义
}

// 成功结果容器：band 为落档，lower/upper 为该档速度闭开区间下界与上界。
data class SampanStepSuccess(
    val band: SampanStepBand,
    val speed: Double,
    val lower: Double,
    val upper: Double
)

// 结果密封类：成功与失败穷尽分支，调用方用 when 匹配，杜绝 null 逃逸。
sealed class SampanStepResult {
    data class Success(val value: SampanStepSuccess) : SampanStepResult()
    data class Failure(val code: SampanStepError, val reason: String) : SampanStepResult()
}
