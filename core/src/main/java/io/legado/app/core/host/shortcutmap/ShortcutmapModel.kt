package io.legado.app.core.host.shortcutmap

/**
 * 按键映射模型：按键事件 → 动作。纯 JVM 纯数据，不持有平台 KeyEvent / 类型；
 * 本包独立声明命中结论、状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 编码口径（整数位掩码，稳定可复算）：
 * - 修饰位占低 4 位：bit0 Ctrl、bit1 Alt、bit2 Shift、bit3 Meta；
 * - 稳定编码 = (modifiers and 0xF) shl 16 or (keyCode and 0xFFFF)；
 * - 同一修饰组合 + 同一键码必然落到同一编码，跨包只传 Int 编码。
 */

/** 命中结论：命中已绑定动作 / 未绑定 / 非法入参。 */
enum class MapHit {
    /** 编码在映射表中命中，携带动作标识。 */
    HIT,

    /** 编码未绑定任何动作。 */
    UNBOUND,

    /** 入参非法（负键码 / 空动作标识等），不落绑定结论。 */
    INVALID,
}

/**
 * 一次按键匹配的不可变快照（外部只读）。
 *
 * @property code 修饰位与键码合成的稳定编码。
 * @property modifiers 原始修饰位掩码（0..15）。
 * @property keyCode 原始键码。
 * @property actionId 命中动作标识；未绑定或非法时为空串。
 * @property bound 该编码当前是否有绑定。
 * @property hit 最近一次匹配结论。
 */
data class MapState(
    val code: Int,
    val modifiers: Int,
    val keyCode: Int,
    val actionId: String,
    val bound: Boolean,
    val hit: MapHit,
)

/** 事件封闭集合：壳层把按键事件换算成事件，迁移规则收口在 [ShortcutmapHost]。 */
sealed interface MapEvent {
    /** 绑定：修饰位 + 键码 → 动作标识；动作标识空白或修饰位越界落非法态。 */
    data class Bind(val modifiers: Int, val keyCode: Int, val actionId: String) : MapEvent

    /** 匹配：修饰位 + 键码查映射表；nowMs 入参代替系统钟。 */
    data class Match(val modifiers: Int, val keyCode: Int, val nowMs: Long) : MapEvent

    /** 解绑：按动作标识反查并移除绑定；动作不存在按乱序拒收。 */
    data class Unbind(val actionId: String) : MapEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : MapEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class MapMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 命中已绑定动作。 */
    HIT,

    /** 编码未绑定。 */
    UNBOUND,

    /** 乱序 / 查无此项，拒收且不改快照。 */
    REJECTED,

    /** 非法入参：负键码 / 修饰位越界 / 空标识。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 已有绑定且完成有效匹配；
 * - [Degraded] 出现过未绑定命中（用户按到空编码）；
 * - [Empty] 尚无绑定样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class MapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
