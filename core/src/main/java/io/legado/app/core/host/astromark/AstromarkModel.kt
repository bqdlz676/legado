package io.legado.app.core.host.astromark

/**
 * 星等亮度映射状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：星等以十分之一等整数传入（magTenths，数值越小越亮）；可见上限 6.5 等（65），
 * 超上限落不可见。映射只出整数半径与 0..100 透明度，不引天文库、不引 java.time。
 */

/**
 * 待映射的一颗星。
 *
 * @property id 星标唯一标识；空 id 视为非法，被拒收。
 * @property magTenths 十分之一星等；合法区间 -30..100，越界拒收。
 */
data class StarSource(
    val id: String,
    val magTenths: Int,
)

/**
 * 映射后的一条快照条目。
 *
 * @property source 原始星标（未改写字段）。
 * @property magTenths 入参十分之一星等。
 * @property radius 渲染半径（1..14 整数）。
 * @property opacity 渲染透明度（10..100 整数）。
 * @property visible 是否在肉眼可见上限以内。
 */
data class MarkEntry(
    val source: StarSource,
    val magTenths: Int,
    val radius: Int,
    val opacity: Int,
    val visible: Boolean,
)

/**
 * 映射结果快照（不可变，外部只读）。
 *
 * @property entries 已映射条目（被拒收者不在其内）。
 * @property visibleCount 可见条目数。
 * @property invisibleCount 不可见条目数。
 */
data class MarkState(
    val entries: List<MarkEntry>,
    val visibleCount: Int,
    val invisibleCount: Int,
)

/** 事件封闭集合：映射侧发动作，迁移规则收口在 [AstromarkHost]。 */
sealed interface AstromarkEvent {

    /** 全量星标就绪（先拒收非法，再逐条映射）。 */
    data class DataReady(val stars: List<StarSource>) : AstromarkEvent

    /** 星表缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : AstromarkEvent

    /** 复位：清空条目与统计，回 Empty。 */
    data object Reset : AstromarkEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有拒收。 */
enum class MarkMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 有可见星且无拒收；[Degraded] 有拒收；[Empty] 零有效条目或全部不可见；
 * [Failed] 星表缺失，携带可读原因。
 */
enum class MarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
