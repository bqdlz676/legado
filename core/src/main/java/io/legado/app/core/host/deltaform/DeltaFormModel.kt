package io.legado.app.core.host.deltaform

// 轮廓采样点：纬度、经度均用十进制度。
// 为什么不接投影库：本阶段只服务地形注记的相对轮廓判断，平面近似已足够，
// 引入外部投影依赖会把 core 层绑死到平台实现，违反 core 纯净约束。
data class DeltaGeoPoint(
    val lat: Double,
    val lon: Double
)

// 一条轮廓的采样序列。closed 表示首尾是否已经手工闭合；
// Host 内部会按需补回首点，调用方不必把起点再抄一遍到末尾。
data class DeltaFormSample(
    val points: List<DeltaGeoPoint>,
    val closed: Boolean = false
)

// 失败码枚举写死：注记层按码分流（越界标灰、退化不绘面），
// 为什么不用异常：翻页与排版链路要求解析失败可恢复，抛异常会中断整页渲染，
// 因此所有越界、脏值都走返回对象，不向上抛。
enum class DeltaFormError {
    E_EMPTY,        // 序列为空，没有任何采样点
    E_TOO_FEW,      // 点不足三个，数学上构不成面
    E_COORD_NAN,    // 坐标含 NaN，无法参与几何运算
    E_COORD_INF,    // 坐标含无穷大，属于上游数据错误
    E_RANGE,        // 经纬度越出合法球面范围
    E_DEGENERATE    // 点共线或重合，面积退化到零
}

// 成功结果容器。面积单位是“平方度”，周长单位是“度”，
// 紧凑度无量纲；字段名带单位后缀，防止下游把平方度误当成平方千米。
data class DeltaFormSuccess(
    val pointCount: Int,
    val areaDeg2: Double,
    val perimeterDeg: Double,
    val compactness: Double
)

// 结果密封类：成功与失败穷尽分支，调用方用 when 匹配，杜绝 null 逃逸。
sealed class DeltaFormResult {
    data class Success(val value: DeltaFormSuccess) : DeltaFormResult()
    data class Failure(val code: DeltaFormError, val reason: String) : DeltaFormResult()
}

// 紧凑度分级：供注记把轮廓按圆整程度分档上色。
// 分档阈值是经验值：接近圆形给高整齐度，狭长带形给低整齐度。
enum class DeltaCompactBand(val lower: Double, val label: String) {
    ROUND(0.75, "圆整"),
    MILD(0.50, "中等"),
    FLAT(0.25, "狭长"),
    THIN(0.00, "纤细");

    companion object {
        // 等值归属：恰好落在阈值上归入更高一档，避免边界样本在两档间摇摆。
        fun of(compactness: Double): DeltaCompactBand {
            val v = if (compactness.isNaN()) 0.0 else compactness
            return when {
                v >= ROUND.lower -> ROUND
                v >= MILD.lower -> MILD
                v >= FLAT.lower -> FLAT
                else -> THIN
            }
        }
    }
}
