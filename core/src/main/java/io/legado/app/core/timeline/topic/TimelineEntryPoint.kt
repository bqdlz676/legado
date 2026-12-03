package io.legado.app.core.timeline.topic

/**
 * 时间轴域内核入口：把装载器 / 窗口 / 行迹 / 人物出场四件串成一条纯内核链路。
 *
 * 接线自证：本件是内核侧对外门面，构造期即持有 [TimelineWindow] / [RouteLine] /
 * [PersonPresence] 三件引用；下游观测台 / 实验台 / 地图落点只读本门面，不直连解析件。
 * 本件不读盘、不联网、不取时钟随机；文本由构造缝注入，测试内联样本与生产数据包
 * 同一口径。
 *
 * 〔缺件降级〕任一资产文本缺失，对应件按空表装配；门面不返 null、不抛异常，
 * 调用侧拿到空表即走空白态兜底，不在门面内造占位条目。
 */
class TimelineEntryPoint private constructor(
    private val loader: TopicTimelineLoader,
    private val window: TimelineWindow,
    private val routeLine: RouteLine,
    private val presence: PersonPresence,
) {

    /** 取指定年份时间轴条目；转发自 [TimelineWindow.at]。 */
    fun entriesAt(year: Int): List<TimelineEntry> = window.at(year)

    /** 取闭区间时间轴条目；转发自 [TimelineWindow.between]。 */
    fun entriesBetween(fromYear: Int, toYear: Int): List<TimelineEntry> =
        window.between(fromYear, toYear)

    /** 取起讫年命中指定年的行迹段；转发自 [RouteLine.segmentsAtYear]。 */
    fun segmentsAtYear(year: Int): List<RouteSegment> = routeLine.segmentsAtYear(year)

    /** 取人物在某书的出场回目区间；转发自 [PersonPresence.presenceOf]。 */
    fun presenceOf(person: String, book: String): ChapterSpan? =
        presence.presenceOf(person, book)

    /** 取某一回目出场人物；转发自 [PersonPresence.personsIn]。 */
    fun personsIn(book: String, chapter: Int): List<String> =
        presence.personsIn(book, chapter)

    /** 窗口只读句柄：供需要区间 / 就近检索的下游取用。 */
    fun window(): TimelineWindow = window

    /** 行迹只读句柄：供地图落点层取用。 */
    fun routeLine(): RouteLine = routeLine

    /** 人物出场只读句柄：供人物卡 / 回目层取用。 */
    fun presence(): PersonPresence = presence

    /** 装载坏行计数：键为专题名；供接线层对账。 */
    fun skipped(): Map<String, Int> = loader.skipped

    companion object {

        /**
         * 文本装配入口：五份资产文本分别注入；缺件按空表降级，不抛异常。
         *
         * @param marxTimeline 马克思 timeline.json 文本
         * @param cpcEvents 党史 events.json 文本
         * @param marxRoutes 马克思 routes.json 文本
         * @param marchNodes 长征 long_march.json 文本
         * @param personEvents 人物出场 person_events.json 文本
         */
        fun fromTexts(
            marxTimeline: String?,
            cpcEvents: String?,
            marxRoutes: String?,
            marchNodes: String?,
            personEvents: String?,
        ): TimelineEntryPoint {
            // 先装载归一，再建窗口索引；窗口与行迹共用同一批年份事实，不二次推算。
            val loader = TopicTimelineLoader.fromTexts(marxTimeline, cpcEvents)
            val window = TimelineWindow(loader.entries)
            val routeLine = RouteLine.fromTexts(marxRoutes, marchNodes)
            val presence = PersonPresence.fromText(personEvents)
            return TimelineEntryPoint(loader, window, routeLine, presence)
        }
    }
}
