package io.legado.app.core.timelinedeepen.ticks

/**
 * 年代刻度封闭结果：成功 / 区间非法 / 参数非法，三态互斥禁 `null`。
 *
 * 为什么封成 sealed：倒置区间、同点区间、上限越界都必须落到可回源结果态，不抛异常、
 * 不出空刻度轴；调用方按分支穷尽处理，坏数据不会静默流到视觉侧。
 */
sealed interface TicksPlan {

    /**
     * 成功：刻度轴已生成，首尾边界强制在内，内点按档位向下对齐。
     *
     * @param startYear 区间起始年（含，原样回传）
     * @param endYear 区间结束年（含，原样回传）
     * @param unit 择优命中的档位；刻度数超限时由细到粗自动升档
     * @param marks 全部刻度，按年序升序；首刻 = 起始年，末刻 = 结束年
     * @param actualCount 实际刻度数（与 [marks] 条数一致）
     * @param recordedAtMs 回执时间戳；由接线层以 `nowMs` 传入，本件不读系统钟
     */
    data class Success(
        val startYear: Int,
        val endYear: Int,
        val unit: TickUnit,
        val marks: List<AxisMark>,
        val actualCount: Int,
        val recordedAtMs: Long,
    ) : TicksPlan

    /**
     * 区间非法：起止年相同（退化为单点），或起始年晚于结束年（倒置）。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     */
    data class InvalidInterval(val reason: String) : TicksPlan

    /**
     * 参数非法：刻度数上限 < 2（连首尾两刻都容不下）。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     */
    data class InvalidParameter(val reason: String) : TicksPlan
}
