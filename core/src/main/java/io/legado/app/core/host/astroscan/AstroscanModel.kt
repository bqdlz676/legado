package io.legado.app.core.host.astroscan

/**
 * 星宿定位状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：赤经按古度整圆 365 度（二十八宿距度合计 365），赤纬 -90..90；越界输入先夹紧
 * 再落宿，夹紧点计入 clampedCount。全部序号为整数，不引天文库、不引 java.time。
 */

/**
 * 待定位的一个天球坐标点。
 *
 * @property ra 赤经，古度 0..364；越界在宿主侧夹紧。
 * @property dec 赤纬，度 -90..90；越界在宿主侧夹紧。
 */
data class SkyPoint(
    val ra: Int,
    val dec: Int,
)

/**
 * 一宿的分界表条目。
 *
 * @property index 宿序 0..27（角宿起）。
 * @property name 宿名（角、亢、氐……）。
 * @property span 距度（本宿跨古度数）。
 * @property start 本宿赤经下界（含）。
 * @property end 本宿赤经上界（不含，末宿为 365）。
 */
data class Mansion(
    val index: Int,
    val name: String,
    val span: Int,
    val start: Int,
    val end: Int,
)

/**
 * 定位后的一条快照条目。
 *
 * @property source 原始坐标（未改写字段）。
 * @property ra 夹紧后的赤经。
 * @property dec 夹紧后的赤纬。
 * @property mansionName 所属宿名。
 * @property withinSpan 距度内偏移（0..span-1）。
 * @property clamped 原始坐标是否发生过夹紧。
 * @property hemisphere 赤纬半球：北 / 南 / 赤道。
 */
data class ScanEntry(
    val source: SkyPoint,
    val ra: Int,
    val dec: Int,
    val mansionName: String,
    val withinSpan: Int,
    val clamped: Boolean,
    val hemisphere: String,
)

/**
 * 定位结果快照（不可变，外部只读）。
 *
 * @property entries 已定位条目。
 * @property locatedCount 成功落宿的条目数。
 * @property clampedCount 发生过赤经或赤纬夹紧的条目数。
 */
data class ScanState(
    val entries: List<ScanEntry>,
    val locatedCount: Int,
    val clampedCount: Int,
)

/** 事件封闭集合：扫描侧发动作，迁移规则收口在 [AstroscanHost]。 */
sealed interface AstroscanEvent {

    /** 全量坐标就绪（逐条夹紧、落宿，最后汇总）。 */
    data class DataReady(val list: List<SkyPoint>) : AstroscanEvent

    /** 星表缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : AstroscanEvent

    /** 复位：清空条目与统计，回 Empty。 */
    data object Reset : AstroscanEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有夹紧。 */
enum class ScanMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有坐标夹紧；[Empty] 零有效坐标；
 * [Failed] 星表缺失，携带可读原因。
 */
enum class ScanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
