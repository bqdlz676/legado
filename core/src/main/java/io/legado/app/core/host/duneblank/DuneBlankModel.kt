package io.legado.app.core.host.duneblank

// 退化输入的六种典型情形。每一种都要求宿主返回确定对象：
// 不返回 null、不抛异常、不留下未初始化字段，注记层拿结果即可画兜底标记。
enum class DuneBlankCase(val code: String, val label: String) {
    EMPTY("empty", "空序列"),
    SINGLE_POINT("single", "单点"),
    DEGENERATE_LINE("line", "退化线"),
    ALL_NAN("nan", "坐标全 NaN"),
    HUGE("huge", "数值极大"),
    TINY("tiny", "数值极小"),
    NORMAL("normal", "有效轮廓")
}

// 原始采样点；允许上游传入脏值，清洗责任在宿主。
data class DuneBlankPoint(
    val lat: Double,
    val lon: Double
)

// 归一化后的确定结果：fallback 中心在无有效点时退化为 0.0，
// note 用中文说明判定理由，便于排查数据来源。
data class DuneBlankOutcome(
    val case: DuneBlankCase,
    val pointCount: Int,
    val hasValidPoint: Boolean,
    val fallbackLat: Double,
    val fallbackLon: Double,
    val note: String
)

// 批次退化统计：各情形计数与有效率，供数据质量面板使用。
data class DuneBlankBatch(
    val total: Int,
    val counts: Map<DuneBlankCase, Int>,
    val validRatio: Double
)

// 情形计数行：退化类型与数量成对，供质量面板逐类渲染。
data class DuneCaseRow(
    val case: DuneBlankCase,
    val count: Int
)
