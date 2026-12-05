package io.legado.app.core.host.tapzone

/**
 * 触控分区枚举：左列上 / 中 / 下、中栏菜单区、右列上 / 中 / 下。
 * 中栏不论纵向落点一律归 [CENTER]，仅作菜单呼出，不参与双击判定。
 */
enum class Zone {
    LEFT_TOP,
    LEFT_MID,
    LEFT_BOTTOM,
    CENTER,
    RIGHT_TOP,
    RIGHT_MID,
    RIGHT_BOTTOM,
}

/**
 * 分区边界比例（相对控件宽 / 高，取值区间 (0,1)）。
 *
 * @property leftRatio 左列宽度占比；右列从 `1 - rightRatio` 处起。
 * @property rightRatio 右列宽度占比。
 * @property topRatio 上行高度占比；下行从 `1 - bottomRatio` 处起。
 * @property bottomRatio 下行高度占比。
 */
data class TapConfig(
    val leftRatio: Float,
    val rightRatio: Float,
    val topRatio: Float,
    val bottomRatio: Float,
) {
    /**
     * 配置合法性判据：四个比例均须在 (0,1) 开区间内；
     * 左右占比之和 < 1，上下占比之和 < 1。
     */
    fun isValid(): Boolean {
        fun inside(v: Float): Boolean = v > 0f && v < 1f
        if (!inside(leftRatio) || !inside(rightRatio)) return false
        if (!inside(topRatio) || !inside(bottomRatio)) return false
        if (leftRatio + rightRatio >= 1f) return false
        if (topRatio + bottomRatio >= 1f) return false
        return true
    }

    companion object {
        /** 非法配置回落默认值：0.3 / 0.3 / 0.25 / 0.25。 */
        val Default: TapConfig = TapConfig(0.30f, 0.30f, 0.25f, 0.25f)
    }
}

/**
 * 触控分区快照（不可变，外部只读）。
 *
 * @property config 当前生效配置；非法入参已回落到 [TapConfig.Default]。
 * @property lastZone 最近一次判定分区；尚无点击为 null。
 * @property pendingMs 挂起待二次确认的点击时刻（毫秒值由事件携带）；null 表示无挂起。
 */
data class ZoneState(
    val config: TapConfig,
    val lastZone: Zone?,
    val pendingMs: Long?,
)

/** 事件封闭集合：视觉侧把手势翻译成事件，迁移规则收口在 [TapZoneHost]。 */
sealed interface TapZoneEvent {
    /** 下发分区配置；非法配置回落默认并计 invalid。 */
    data class SetConfig(val cfg: TapConfig) : TapZoneEvent

    /** 一次点击；坐标 / 尺寸 / 时刻全部由入参携带，Host 不读系统时钟。 */
    data class Tap(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val atMs: Long,
    ) : TapZoneEvent

    /** 外部显式双击信号：消费既有挂起点击，无挂起则计 rejected。 */
    data object DoubleTap : TapZoneEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : TapZoneEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class TapMark {
    /** 常规单次落区。 */
    PLAIN,

    /** 落点压在边界线上，归 CENTER。 */
    BORDER,

    /** 300ms 窗口内同区二次点击，判双击并消费挂起。 */
    DOUBLED,

    /** 中栏菜单呼出，不参与双击。 */
    CENTER_TAP,

    /** 单次点击已挂起，等待超时或二次确认。 */
    PENDING,

    /** 非法配置 / 参数。 */
    INVALID,

    /** 事件被拒收（无尺寸、无挂起可消费等）。 */
    REJECTED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过非法配置；
 * - [Empty] 尚未拿到有效尺寸（w / h ≤ 0）；
 * - [Failed] 不变量被破坏（如坐标非数值）。
 */
enum class TapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
