package io.legado.app.core.host.omenmark

/**
 * 星图标注状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标注点、标注框与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：把异象落到星图赤经赤纬，按固定画布算出标注框位置；框与已落框重叠时整体错位，
 * 并在标注框上记录横纵位移量。坐标越界先夹紧；时间一律 nowMs: Long 入参。
 */

/**
 * 待标注的一个天象点。
 *
 * @property ra 赤经，古度 0..364；越界在宿主侧夹紧。
 * @property dec 赤纬，度 -90..90；越界在宿主侧夹紧。
 * @property label 标注文字（异象名）。
 */
data class SkyMark(
    val ra: Int,
    val dec: Int,
    val label: String,
)

/**
 * 标注框位置与错位信息。
 *
 * @property x 框左上横坐标。
 * @property y 框左上纵坐标。
 * @property width 框宽（固定）。
 * @property height 框高（固定）。
 * @property dx 相对原始落点的横向位移量。
 * @property dy 相对原始落点的纵向位移量。
 * @property displaced 是否发生过错位。
 */
data class MarkBox(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val dx: Int,
    val dy: Int,
    val displaced: Boolean,
)

/**
 * 标注后的一条快照条目。
 *
 * @property source 原始标注点（未改写字段）。
 * @property box 落点标注框。
 * @property ra 夹紧后的赤经。
 * @property dec 夹紧后的赤纬。
 */
data class MarkEntry(
    val source: SkyMark,
    val box: MarkBox,
    val ra: Int,
    val dec: Int,
)

/**
 * 标注结果快照（不可变，外部只读）。
 *
 * @property entries 已落图标注条目。
 * @property markedCount 标注条目总数。
 * @property displacedCount 发生过错位的条目数。
 * @property markedAt 本次标注时间戳（nowMs 入参原样留存）。
 */
data class MarkState(
    val entries: List<MarkEntry>,
    val markedCount: Int,
    val displacedCount: Int,
    val markedAt: Long,
)

/** 事件封闭集合：标注侧发动作，迁移规则收口在 [OmenmarkHost]。 */
sealed interface OmenmarkEvent {

    /** 标注点序列就绪，携带本次标注时间戳。 */
    data class MarkReady(val points: List<SkyMark>, val nowMs: Long) : OmenmarkEvent

    /** 星图缺失 / 无法装载，落 Failed。 */
    data class MarkMissing(val reason: String) : OmenmarkEvent

    /** 复位：清空条目与统计，回 Empty。 */
    data object Reset : OmenmarkEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 星图缺失；[DEGRADED] 有错位或坐标夹紧。 */
enum class MarkMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有错位或夹紧；[Empty] 零有效标注；
 * [Failed] 星图缺失，携带可读原因。
 */
enum class MarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
