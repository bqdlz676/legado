package io.legado.app.core.timeline.topic

/**
 * 专题时间轴条目类别（归一后的封闭分型；纯 JVM，零平台依赖）。
 *
 * 为什么单独枚举：马克思 schema v2 的 `kind` 取 event / work / 章节 / world 四类，
 * 党史 events 的 `kind` 是会议 / 政策制度 / 战斗等自由文案；两侧归一到同一枚举后，
 * 窗口检索与地图落点不必再判原始字符串，类别口径单点维护。
 */
enum class TimelineKind {
    /** 生平 / 史事事件（马克思 event；党史全部事件条目）。 */
    EVENT,

    /** 著作条目（马克思 work）。 */
    WORK,

    /** 选读件章节条目（马克思 章节）。 */
    CHAPTER,

    /** 同期世界史锚点（马克思 world）。 */
    WORLD,

    /** 原始类别未在四类口径内的兜底；新增类别先扩枚举，不在文案侧猜。 */
    OTHER,
}

/**
 * 归一后的时间轴条目（不可变纯数据；字段缺失一律 null，不填默认值）。
 *
 * 〔口径〕id / topic / title 为必填锚点：解析不出 id 的行进坏行清单，其余字段缺考
 * 即 null——不补空串、不补零年、不补假坐标。本件只承载事实快照，不持有视图状态、
 * 不读时钟 / 随机 / 文件 / 网络。
 *
 * @param id 条目唯一锚点（回源资产记录 id；同年内去重排序兜底键）
 * @param topic 所属专题：marx / cpc / 后续专题名
 * @param year 公历年（带符号；缺失为 null，不进按年索引）
 * @param month 月（1–12；缺失为 null）
 * @param day 日（1–31；缺失为 null；马克思 schema 无日字段，恒为 null）
 * @param title 条目标题（必填锚点；解析不出标题的记录不进条目表）
 * @param detail 展开说明 / 摘要；缺失为 null
 * @param kind 归一类别 [TimelineKind]
 * @param place 地点名；缺失为 null
 * @param lon 经度（十进制度；缺失为 null，不打点）
 * @param lat 纬度（十进制度；缺失为 null，不打点）
 * @param source 出处锚点；缺失为 null
 * @param confidence 置信度文案（high / medium / low 等）；缺失为 null
 */
data class TimelineEntry(
    val id: String,
    val topic: String,
    val year: Int?,
    val month: Int?,
    val day: Int?,
    val title: String,
    val detail: String?,
    val kind: TimelineKind,
    val place: String?,
    val lon: Double?,
    val lat: Double?,
    val source: String?,
    val confidence: String?,
)
