package io.legado.app.core.host.themepal

/**
 * 绢帛主题五色位纯数据模型（为什么这样做：把一套主题的纸 / 墨 / 金 / 朱 / 边线
 * 五个色位收口成不可变快照，缺项由基色派生补足；适用条件：纯 JVM 调度层，
 * 只做定点整数通道算术，不碰渲染与平台类型，四包互不 import）。
 */

/**
 * 一次主题配色请求入参（不可变，外部只读）。
 *
 * @property base 基色打包 RGB，合法区间 [0, 0xFFFFFF]。
 * @property paper 纸色；-1 表示缺项待派生。
 * @property ink 墨色；-1 表示缺项待派生。
 * @property gold 金色；-1 表示缺项待派生。
 * @property vermilion 朱色；-1 表示缺项待派生。
 * @property edge 边线色；-1 表示缺项待派生。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class PalSpec(
    val base: Int,
    val paper: Int,
    val ink: Int,
    val gold: Int,
    val vermilion: Int,
    val edge: Int,
    val nowMs: Long,
)

/**
 * 一次配色结果（不可变，外部只读）；五色位均为打包 RGB 0xRRGGBB。
 *
 * @property paper 纸色位。
 * @property ink 墨色位。
 * @property gold 金色位。
 * @property vermilion 朱色位。
 * @property edge 边线色位。
 * @property supplied 由入参直接给出的色位个数。
 * @property derived 由基色派生补足的色位个数。
 */
data class PalEntry(
    val paper: Int,
    val ink: Int,
    val gold: Int,
    val vermilion: Int,
    val edge: Int,
    val supplied: Int,
    val derived: Int,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的配色结果序列，按发生顺序排列。
 * @property paletted 成功收口的配色次数；0 表示尚无配色（Empty 判据⑥）。
 */
data class PalState(
    val entries: List<PalEntry>,
    val paletted: Int,
)

/** 事件封闭集合：壳层只发事件，缺项派生规则收口在 [ThemepalHost]。 */
sealed interface PalEvent {

    /** 提交一套主题配色；色位越界拒入，缺项按基色推。 */
    data class Pal(
        val base: Int,
        val paper: Int,
        val ink: Int,
        val gold: Int,
        val vermilion: Int,
        val edge: Int,
        val nowMs: Long,
    ) : PalEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : PalEvent
}

/** 本包内收口标记：常规接受 / 缺项派生补足 / 拒入。 */
enum class PalMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 存在缺项，已由基色派生补足。 */
    DERIVED_FILL,

    /** 基色或已给色位打包值非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready（五席全给）/ Degraded（有缺项派生）/ Empty（尚无配色）/ Failed。 */
enum class PalStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
