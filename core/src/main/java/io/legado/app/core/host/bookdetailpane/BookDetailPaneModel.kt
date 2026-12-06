package io.legado.app.core.host.bookdetailpane

/**
 * 书籍详情面板状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（reviewpanel / authorpage）。
 *
 * 主线：数据装载、折叠切换与字段复制收口在
 * [io.legado.app.core.host.bookdetailpane.BookDetailPaneHost]，外部只消费不可变 [DetailState]。
 */

/** 未知值占位：字段 value 为 null 或纯空白时，界面显示本串。 */
const val UNKNOWN_PLACEHOLDER = "未知"

/** 折叠态最多可见字段行数；展开态回显全部字段。 */
const val MAX_VISIBLE_COLLAPSED = 6

/**
 * 单条书籍详情字段。
 *
 * @property key 字段标识（去重依据，重复 key 后写覆盖）。
 * @property value 字段原值；null 或纯空白由 Host 兜底为 [UNKNOWN_PLACEHOLDER]。
 */
data class DetailField(
    val key: String,
    val value: String?,
)

/**
 * 书籍详情面板不可变快照。
 *
 * @property title 书籍标题。
 * @property fields 已按 key 去重后的字段表（原始值，占位由展示层经 Host 解析）。
 * @property coverPath 封面路径；无封面为 null。
 * @property collapsed 是否折叠；折叠只限制可见行数，不丢字段。
 */
data class DetailState(
    val title: String,
    val fields: List<DetailField>,
    val coverPath: String?,
    val collapsed: Boolean,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [DetailState]。 */
sealed interface DetailEvent {
    /** 数据装载完成；重复 key 后写覆盖，空值兜底占位。 */
    data class DataReady(
        val title: String,
        val fields: List<DetailField>,
        val coverPath: String?,
    ) : DetailEvent

    /** 数据缺失；已有数据时进 Failed 并保留，无数据时进 Empty。 */
    data class DataMissing(val reason: String) : DetailEvent

    /** 折叠 / 展开切换；只翻 [DetailState.collapsed]，字段内容不丢。 */
    data object ToggleCollapse : DetailEvent

    /** 请求复制指定字段；不存在或值为占位的字段被拒。 */
    data class CopyField(val key: String) : DetailEvent

    /** 复位到初始空快照；累计统计不清零。 */
    data object Reset : DetailEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class DetailMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（未知字段 / 占位字段等）。 */
    REJECTED,

    /** 有字段落入未知占位。 */
    FALLBACK,

    /** 有重复 key 被后写覆盖。 */
    OVERWRITE,
}

/** 宿主显式状态：Ready / Degraded（有 fallback 或 overwrite）/ Empty（无字段）/ Failed（数据缺失且已有数据）。 */
enum class DetailStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
