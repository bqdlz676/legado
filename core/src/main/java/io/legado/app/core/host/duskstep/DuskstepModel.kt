package io.legado.app.core.host.duskstep

/**
 * 一日五段切分模型（纯数学，不取系统钟、不做 IO）。
 *
 * 五段依次为：前夜 → 晨昏 → 昼 → 暮 → 夜后。边界全部用分钟数表示，左闭右开：
 * 边界分钟归入以该边界为起点的段（等值归属写死，不靠浮点比较）。
 */

/** 四段边界，把 0..1440 切成五段；顺序必须非递减。 */
data class StepBoundaries(
    val morningTwilightStart: Int,
    val sunrise: Int,
    val sunset: Int,
    val eveningTwilightEnd: Int,
) {
    /** 四段边界打包成列表：校验与遍历复用同一组值，避免字段漏改。 */
    fun asList(): List<Int> = listOf(
        morningTwilightStart,
        sunrise,
        sunset,
        eveningTwilightEnd,
    )

    /** 是否存在退化段：相邻边界相等即出现零时长段，允许但要可识别。 */
    fun hasDegenerate(): Boolean = asList().zipWithNext { a, b -> a == b }.any { it }

    companion object {
        /** 一日总分钟数；边界上界取 1440。 */
        const val DAY_MINUTES = 1440
    }
}

/** 五段标签；display 为中文段名，落段判定只看枚举顺序，不看文案。 */
enum class SegmentLabel(val display: String) {
    NIGHT_MORNING("前夜"),
    TWILIGHT_MORNING("晨昏"),
    DAY("昼"),
    TWILIGHT_EVENING("暮"),
    NIGHT_EVENING("夜后"),
    ;

    /** 按下标取标签：计划生成与测试对账都用它，越界回前夜兜底。 */
    companion object {
        fun byOrdinal(index: Int): SegmentLabel =
            values().getOrElse(index) { NIGHT_MORNING }
    }
}

/** 一个时段：[start, end)，duration 为右端减左端，退化段为 0。 */
data class Segment(
    val label: SegmentLabel,
    val start: Int,
    val end: Int,
) {
    /** 段时长；起点晚于终点时钳到 0，避免负时长扩散到统计。 */
    val duration: Int
        get() = (end - start).coerceAtLeast(0)

    /** 等值归属判断：minute 落在左闭右开区间内；恰等于 end 不属本段。 */
    fun contains(minute: Int): Boolean = minute in start until end

    /** 段中点分钟：供示意标注；退化段回起点。 */
    val midpoint: Int
        get() = if (duration == 0) start else (start + end) / 2
}

/** 结果错误码：0 成功，1 分钟越界，2 边界顺序非法，3 边界自身越界。 */
object StepCode {
    const val OK = 0
    const val BAD_MINUTE = 1
    const val BAD_ORDER = 2
    const val BAD_BOUNDARY = 3

    /** 错误码转中文提示：上层直接展示，不再另维护码表。 */
    fun message(code: Int): String = when (code) {
        OK -> "正常"
        BAD_MINUTE -> "查询分钟越界"
        BAD_ORDER -> "边界顺序倒挂"
        BAD_BOUNDARY -> "边界超出一日"
        else -> "未知错误"
    }
}

/** 落段结果；非法时标签回前夜、下标 -1，调用方先看 code。 */
data class StepClassifyResult(
    val code: Int,
    val label: SegmentLabel,
    val segmentIndex: Int,
    val minute: Int,
    val note: String,
) {
    val isOk: Boolean
        get() = code == StepCode.OK

    /** 是否落在昼段：亮度权重模块可直接复用该判据。 */
    val isDaytime: Boolean
        get() = isOk && label == SegmentLabel.DAY

    companion object {
        /** 非法落段兜底：标签回前夜、下标 -1，字段仍非空。 */
        fun invalid(code: Int, minute: Int, note: String): StepClassifyResult = StepClassifyResult(
            code = code,
            label = SegmentLabel.NIGHT_MORNING,
            segmentIndex = -1,
            minute = minute,
            note = note,
        )
    }
}

/** 整日分段计划结果；非法时段列表为空列表而不是 null。 */
data class StepPlanResult(
    val code: Int,
    val segments: List<Segment>,
    val note: String,
) {
    val isOk: Boolean
        get() = code == StepCode.OK

    /** 按标签取段；计划非法或缺段回 null 之外用零长段兜底。 */
    fun segmentOf(label: SegmentLabel): Segment =
        segments.firstOrNull { it.label == label } ?: Segment(label, 0, 0)

    companion object {
        fun invalid(code: Int, note: String): StepPlanResult = StepPlanResult(
            code = code,
            segments = emptyList(),
            note = note,
        )
    }
}
