package io.legado.app.core.host.shardblank

// 统计层：兜底快照。坏输入路径派生量一律取零值，标记 fallback 让上层知道这是保守值。

/**
 * 空态快照：kind 记命中类别，原始三尺寸原样回传，派生量在坏路径取 0.0。
 * 为什么派生量取零而不是 NaN：上层渲染要直接绑数值，零值可显式标“不可用”，NaN 会扩散到除法。
 */
data class ShardBlankStats(
    /** 命中的空态类别，默认 VALID 之外的兜底件取 EMPTY。 */
    val kind: BlankKind = BlankKind.EMPTY,

    /** 严重度：FATAL / GUARD / OK 三档。 */
    val severity: BlankSeverity = BlankSeverity.GUARD,

    /** 原始长，原样回传便于对账。 */
    val length: Double = 0.0,

    /** 原始宽。 */
    val width: Double = 0.0,

    /** 原始拱高。 */
    val arch: Double = 0.0,

    /** 有限值个数 0..3；非有限计入丢失维度。 */
    val finiteCount: Int = 0,

    /** 负值维度个数。 */
    val negativeCount: Int = 0,

    /** 零值维度个数。 */
    val zeroCount: Int = 0,

    /** 直墙高度估算，仅正常路径有值。 */
    val wallHeight: Double = 0.0,

    /** 拱顶截面估算，仅正常路径有值。 */
    val archArea: Double = 0.0,

    /** 容坯量估算；坏路径记 0。 */
    val capacity: Double = 0.0,

    /** 升温均匀度评分 0..100；坏路径记 0。 */
    val uniformity: Double = 0.0,

    /** 拱顶应力指数；坏路径记 0。 */
    val stressIndex: Double = 0.0,

    /** 是否为兜底保守值：六种坏输入记 true，正常路径记 false。 */
    val fallback: Boolean = true,

    /** 分类命中规则名，便于回查是哪条判据认领了该输入。 */
    val trace: String = "",

    /** 修复建议：缺什么维度、该补什么口径，坏路径给可执行提示。 */
    val hint: String = "",

    /** 长维度判定标记：ok / zero / neg / nan / huge / tiny。 */
    val lengthFlag: String = "ok",

    /** 宽维度判定标记，口径同长。 */
    val widthFlag: String = "ok",

    /** 拱高维度判定标记，口径同长。 */
    val archFlag: String = "ok",

    /** 修复优先级：1 致命先修，2 护栏次修，3 正常无需处理。 */
    val priority: Int = 3,

    /** 输入指纹：三维度标记拼接，同一类坏输入指纹一致便于聚合。 */
    val fingerprint: String = "",

    /** 丢失维度个数：三维度中非有限的条数。 */
    val missingCount: Int = 0,

    /** 待修维度清单：非 ok 标记按长/宽/拱顺序拼接，供补录队列。 */
    val repairOrder: String = "",

    /** 长维度是否通过基本校验。 */
    val lengthValid: Boolean = true,

    /** 宽维度是否通过基本校验。 */
    val widthValid: Boolean = true,

    /** 拱高维度是否通过基本校验。 */
    val archValid: Boolean = true,

    /** 入参回显：长宽拱原样拼成串，便于对账时回看坏值。 */
    val echo: String = "",

    /** 维度齐全度评语：三维齐全或缺几维。 */
    val finiteLabel: String = "",

    /** 修复优先级评语：致命先修 / 护栏次修 / 正常不排队。 */
    val priorityLabel: String = "",

    /** 分类说明：命中哪条规则、保守值怎么来的。 */
    val note: String = ""
) {

    /** 只读快照：自身不可变，直接回传保证幂等。 */
    fun snapshot(): ShardBlankStats = this

    companion object {
        /** 空态默认件：供各兜底路径回传，杜绝 null。 */
        val Empty: ShardBlankStats = ShardBlankStats()
    }
}
