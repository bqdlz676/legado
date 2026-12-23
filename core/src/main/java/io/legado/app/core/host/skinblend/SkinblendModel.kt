package io.legado.app.core.host.skinblend

/**
 * 皮肤混算纯数据模型（为什么这样做：把两色按权重混算的入参与结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，只做整数色值算术，不碰 Compose 与平台类型，四包互不 import）。
 */

/**
 * 一次混算入参（不可变，外部只读）。
 *
 * @property a 原色 A，打包 0xRRGGBB。
 * @property b 原色 B，打包 0xRRGGBB。
 * @property weight B 的权重，合法区间 [0, 1]；0 必须精确回 A，1 必须精确回 B。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class BlendSpec(
    val a: Int,
    val b: Int,
    val weight: Float,
    val nowMs: Long,
)

/**
 * 一次混算结果（不可变，外部只读）。
 *
 * @property red 红通道整数，钳到 [0, 255]。
 * @property green 绿通道整数，钳到 [0, 255]。
 * @property blue 蓝通道整数，钳到 [0, 255]。
 * @property packed 结果重新打包的 0xRRGGBB。
 * @property weight 实际参与混算的权重（越界已钳回）。
 * @property mark 本次处置标记。
 */
data class BlendResult(
    val red: Int,
    val green: Int,
    val blue: Int,
    val packed: Int,
    val weight: Float,
    val mark: BlendMark,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的混算结果序列，按发生顺序排列。
 * @property totalMixes 成功收口的混算次数；0 表示尚无混算（Empty 判据⑥）。
 */
data class BlendState(
    val entries: List<BlendResult>,
    val totalMixes: Int,
)

/** 事件封闭集合：壳层只发事件，混算与钳制规则收口在 [SkinblendHost]。 */
sealed interface BlendEvent {

    /** 提交一次两色混算；权重越界钳回 [0, 1]，色值非法拒入。 */
    data class Mix(val a: Int, val b: Int, val weight: Float, val nowMs: Long) : BlendEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : BlendEvent
}

/** 本包内收口标记：常规接受 / 权重越界钳制 / 通道越界钳制 / 拒入。 */
enum class BlendMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 权重越界被钳回 [0, 1]。 */
    WEIGHT_CLAMPED,

    /** 混算通道值越界被钳回 [0, 255]。 */
    CHANNEL_CLAMPED,

    /** 色值打包非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（发生过钳制）/ Empty（尚无混算）/ Failed。 */
enum class BlendStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
