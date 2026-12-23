package io.legado.app.core.readpace.forecast

/**
 * 完成时刻估算状态封闭集合。
 *
 * 为什么单列状态而不是给假时刻：数据不足时硬估一个完成时间会被上层当成承诺展示；
 * 显式 [Uncertain] 让界面走「节奏不足、暂不预测」分支，跨日则走单独的跨日提示分支。
 */
sealed interface ForecastStatus {

    /** 已读完：剩余字数非正，完成时刻即当前时刻。 */
    data object Done : ForecastStatus

    /** 当日可读完：按今日节奏推算，完成时刻仍落在同一个本地自然日。 */
    data object SameDay : ForecastStatus

    /** 跨日读完：推算完成时刻落到今天之后，结果带跨日天数。 */
    data object CrossDay : ForecastStatus

    /** 数据不足：今日无字数 / 无时长 / 时刻非法，完成时刻不可信，回不确定态。 */
    data object Uncertain : ForecastStatus
}
