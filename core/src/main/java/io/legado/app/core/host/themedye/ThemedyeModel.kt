package io.legado.app.core.host.themedye

/**
 * 绢帛暖金基色派生纯数据模型（为什么这样做：把基色沿明度、暖度两条轴派生出
 * 浅化 / 加深各级颜色，全部收口为不可变快照；适用条件：纯 JVM 调度层，只做
 * 定点整数通道算术，不碰渲染与平台类型，四包互不 import）。
 */

/**
 * 一次派生请求入参（不可变，外部只读）。
 *
 * @property base 基色打包 RGB，合法区间 [0, 0xFFFFFF]。
 * @property lightStep 明度偏移，千分比，合法区间 [0, 1000]；浅化向白、加深向黑。
 * @property warmShift 暖度偏移，单通道格数，合法区间 [-64, 64]；正偏加红减蓝。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class DyeSpec(
    val base: Int,
    val lightStep: Int,
    val warmShift: Int,
    val nowMs: Long,
)

/**
 * 一次派生结果（不可变，外部只读）；各级色均为打包 RGB 0xRRGGBB。
 *
 * @property base 原始基色。
 * @property lightOne 一级浅化（向白偏移一个 lightStep）。
 * @property lightTwo 二级浅化（向白偏移两级，步长封顶 1000）。
 * @property deepOne 一级加深（向黑偏移一个 lightStep）。
 * @property deepTwo 二级加深（向黑偏移两级，步长封顶 1000）。
 * @property warmed 暖度偏移后的派生色。
 * @property stepUsed 实际参与算术的明度步长（钳制后）。
 * @property warmUsed 实际参与算术的暖度偏移（钳制后）。
 */
data class DyeEntry(
    val base: Int,
    val lightOne: Int,
    val lightTwo: Int,
    val deepOne: Int,
    val deepTwo: Int,
    val warmed: Int,
    val stepUsed: Int,
    val warmUsed: Int,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的派生结果序列，按发生顺序排列。
 * @property derived 成功收口的派生次数；0 表示尚无派生（Empty 判据⑥）。
 */
data class DyeState(
    val entries: List<DyeEntry>,
    val derived: Int,
)

/** 事件封闭集合：壳层只发事件，明度 / 暖度规则收口在 [ThemedyeHost]。 */
sealed interface DyeEvent {

    /** 提交一次基色派生；偏移越界钳回合法区间，基色非法拒入。 */
    data class Dye(
        val base: Int,
        val lightStep: Int,
        val warmShift: Int,
        val nowMs: Long,
    ) : DyeEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : DyeEvent
}

/** 本包内收口标记：常规接受 / 偏移发生钳制 / 拒入。 */
enum class DyeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 明度或暖度偏移越界被钳回合法区间。 */
    OFFSET_CLAMPED,

    /** 基色打包值非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（偏移钳制过）/ Empty（尚无派生）/ Failed。 */
enum class DyeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
