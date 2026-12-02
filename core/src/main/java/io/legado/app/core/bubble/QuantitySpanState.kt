package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 气泡正文「数量 + 常见单位」识别的阈值与封闭单位表集中处；上层只引用本对象，不在实现里散落魔法数与单位清单。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md:6` 只给气泡正文「2~3 行解释」的篇幅口径，
 * `docs/落文-规格切片/切片-02-气泡协议.md:21` 只给 Provider 识别优先级（纪年 → 典故 → 人名 →
 * 地名 → 多字词 → 单字）；两份口径均未给扫描文本长度上限、并列命中上限与度量单位表。`docs/落文-规矩总纲.md`
 * 全篇亦无数量 / 量词识别条目。本件阈值与单位表均为兜底，取值理由见各常量 / 映射 KDoc；
 * B 段接线若规格补单位面或长度口径，只改本对象一处。
 */
object QuantityBudget {

    /**
     * 单次扫描文本的字符长度上限（按码元计，非字节）。
     * 兜底理由：规格切片未给扫描文本线；取 4096，覆盖一段短正文（切片-02:6 气泡仅 2~3 行），
     * 同时拦超长串把扫描拖成 O(n) 长尾；core 内核不触网、不读章文全量，超长串交上层分段后再扫。
     */
    const val MAX_TEXT_LENGTH: Int = 4096

    /**
     * 单次扫描回报的命中条数上限；超出后截断回报，[QuantityState.Identified.totalCount] 仍记真实总数。
     * 兜底理由：气泡正文内并列度量（年月日 / 金额 / 距离 / 重量 / 层级）数量有限；取 32 留足并列余量，
     * 防止一篇长摘录把命中清单撑爆；截断只裁回报集，不改识别规则。
     */
    const val MAX_HITS: Int = 32

    /**
     * 封闭单位后缀表：后缀原字 → 归一单位键；未知后缀不在表内即不入结果，禁按近形 / 近音猜测。
     * 百分比 `%` 与全角 `％` 同归 [UnitKey.PERCENT]；层级词（章 / 卷 / 回 / 部 / 节）同归
     * [UnitKey.LEVEL]。新增单位只改本映射一处；识别器按后缀长度降序最长匹配，「公里 / 公斤」先于「米」命中。
     */
    val UNIT_TABLE: Map<String, UnitKey> = mapOf(
        "年" to UnitKey.YEAR,
        "月" to UnitKey.MONTH,
        "日" to UnitKey.DAY,
        "元" to UnitKey.YUAN,
        "公里" to UnitKey.KILOMETER,
        "公斤" to UnitKey.KILOGRAM,
        "米" to UnitKey.METER,
        "度" to UnitKey.DEGREE,
        "%" to UnitKey.PERCENT,
        "％" to UnitKey.PERCENT,
        "章" to UnitKey.LEVEL,
        "卷" to UnitKey.LEVEL,
        "回" to UnitKey.LEVEL,
        "部" to UnitKey.LEVEL,
        "节" to UnitKey.LEVEL,
    )
}

/**
 * 归一单位键封闭集；原始单位字留在 [QuantitySpan.unitRaw]，归一键供上层按类分组与换算。
 */
enum class UnitKey {

    /** 时间单位：年。 */
    YEAR,

    /** 时间单位：月。 */
    MONTH,

    /** 时间单位：日。 */
    DAY,

    /** 货币单位：元。 */
    YUAN,

    /** 长度单位：米。 */
    METER,

    /** 长度单位：公里（千米）。 */
    KILOMETER,

    /** 重量单位：公斤（千克）。 */
    KILOGRAM,

    /** 度数单位：度（温度 / 角度，本件不细分）。 */
    DEGREE,

    /** 百分比：`%` / `％` 单独成键，不并入其他度量。 */
    PERCENT,

    /** 层级单位：章 / 卷 / 回 / 部 / 节等篇章层级（如「第三章」）。 */
    LEVEL,
}

/** 拒绝态原因码：文本超长 / 空文本 / 单位表为空分档，便于上层按码分流，不共用一条笼统失败。 */
enum class QuantityRejectReason {

    /** 文本码元数超过 [QuantityBudget.MAX_TEXT_LENGTH]，拒绝扫描，交上层分段。 */
    TEXT_TOO_LONG,

    /** 空串 / 纯空白输入，无可识别对象。 */
    EMPTY_TEXT,

    /** 单位表为空集，识别无封闭依据，按配置错误拒绝，不启用内置猜测单位。 */
    EMPTY_UNIT_TABLE,
}

/**
 * 一条数量 + 单位命中（不可变纯数据；原文片段留痕，数值与单位键为归一结果，无显式单位时不入结果）。
 *
 * 〔偏移口径〕[start] 含、[end] 不含，均为码元下标，与 Kotlin `substring(start, end)` 一致；
 * 层级命中（如「第三章」）[start] 含可选前缀「第」，普通度量 [start] 落在数字首字。
 *
 * @param start 命中起点下标（含）；恒 ≥ 0。
 * @param end 命中止点下标（不含）；恒 > [start]。
 * @param raw 原文片段（数字 + 单位原字，层级含可选「第」），留痕回源，不做改写。
 * @param numeric 归一数值：阿拉伯 / 全角 / 中文数字统一转成十进制小数；整数记 `.0`。
 * @param unitKey 归一单位键，取自 [QuantityBudget.UNIT_TABLE]。
 * @param unitRaw 识别到的单位原字（如「公里」「%」「章」），留痕原始后缀。
 */
data class QuantitySpan(
    val start: Int,
    val end: Int,
    val raw: String,
    val numeric: Double,
    val unitKey: UnitKey,
    val unitRaw: String,
)

/**
 * 数量 / 单位识别状态机事件；封闭分支，上层按事件驱动 [QuantityRecognizer] 推进识别。
 */
sealed class QuantityEvent {

    /**
     * 一次扫描请求：给出待识别正文与可选单位表；解析与归一在裁决入口内完成，事件只携带输入。
     *
     * @param text 待扫描气泡正文；空 / 纯空白 / 超长 / 单位表为空分别落拒绝态。
     * @param unitTable 封闭后缀 → 单位键表；不传取 [QuantityBudget.UNIT_TABLE]，传空集落拒绝。
     */
    data class Scan(
        val text: String,
        val unitTable: Map<String, UnitKey> = QuantityBudget.UNIT_TABLE,
    ) : QuantityEvent()
}

/**
 * 数量 / 单位识别密封结论（sealed 三分支；边界态各带非空原因或总数留痕，禁 `null` 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽三分支：无命中与拒绝必须留原因，命中态携带跨度清单与真实总数；
 * 截断只裁回报集，[Identified.totalCount] 不随截断缩水。
 */
sealed class QuantityState {

    /**
     * 已识别：正文内存在至少一条「数字 + 封闭单位」命中。
     *
     * @param spans 命中清单，按起点下标升序稳定排列；条数 ≤ [QuantityBudget.MAX_HITS]。
     * @param totalCount 真实命中总数；未截断时恒等于 [spans] 条数，截断时 > [spans.size]。
     */
    data class Identified(
        val spans: List<QuantitySpan>,
        val totalCount: Int,
    ) : QuantityState()

    /**
     * 无命中：文本合法但没有可归表的「数字 + 单位」组合（裸数字、未知单位均不入结果）。
     *
     * @param reason 无命中原因留痕；非空。
     */
    data class NoHit(val reason: String) : QuantityState()

    /**
     * 拒绝：文本超长 / 空文本 / 单位表为空；不补默认结论、不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param message 拒绝说明留痕；非空，带实际长度或配置口径。
     * @param length 输入文本实际码元数，供上层核对拒绝线。
     */
    data class Rejected(
        val reason: QuantityRejectReason,
        val message: String,
        val length: Int,
    ) : QuantityState()
}
