package io.legado.app.ui.book.read.ink

/**
 * 页眉 / 页脚读屏（TalkBack）描述纯函数层（patch252-w31-a11y；W92 接 traversalIndex 与充电后缀）。
 *
 * 背景：电量图标槽是纯 Compose `Canvas.drawRect`，Canvas 自身不带语义；图标槽在装配层用
 * 私有标记 [BATTERY_ICON_MARKER]（`'\u0001'`，SOH）/ [BATTERY_NUMBER_MARKER]
 * （`'\u0002'`，STX）编码「标记 + 百分比」。标记串若直接进语义树，读屏会念出不可见
 * 控制字符。本件只产描述串与遍历索引：不触 Compose / View / Context，可在纯 JVM 单测里跑；
 * Compose 层只把描述与索引挂到 `Modifier.semantics`，不改任何渲染路径。
 *
 * 口径：
 *  - 电量图标规格为 null（不可达哨兵 -1）→ 描述 null，不补假电量；
 *  - 空槽（空串 / 纯空白）跳过，不进整行描述，也不占遍历索引；
 *  - 图标槽描述固定「电量 N%」，N 取规格已夹取后的百分比；充电态追加「，充电中」后缀；
 *  - 普通文本槽：私有标记字符（SOH / STX）一律剔除后原样进描述（标记绝不外泄给读屏）；
 *  - 整行三槽全空 → null（与 `InkChromeLayout.needsRow` 不绘制口径对齐）；
 *  - 描述串超长按码点截断到 [A11Y_MAX_DESCRIPTION_LENGTH]，收尾省略号，避免超长书名撑爆播报。
 */

/** 整行描述槽位标签：左槽。 */
internal const val A11Y_SLOT_LEFT: String = "左"

/** 整行描述槽位标签：中槽。 */
internal const val A11Y_SLOT_MIDDLE: String = "中"

/** 整行描述槽位标签：右槽。 */
internal const val A11Y_SLOT_RIGHT: String = "右"

/** 页眉行区域前缀。 */
internal const val A11Y_REGION_HEADER: String = "页眉"

/** 页脚行区域前缀。 */
internal const val A11Y_REGION_FOOTER: String = "页脚"

/** 描述串最大码点长度；超出按码点截断并收尾省略号。 */
internal const val A11Y_MAX_DESCRIPTION_LENGTH: Int = 64

/**
 * 电量 → 读屏描述（纯 JVM，W92 真实形参入口）。
 *
 * 口径独立声明：读屏描述口径**独立于视觉口径**（视觉槽格式见 [BatteryTextFormat]）——
 * 视觉上可切裸数字 / 带百分号，读屏恒带单位与语义「电量 N%」；二者不一致不是 bug，
 * 无障碍播报必须能听懂「这是电量、占多少」，视觉窄槽只负责省字。
 *
 * @param level 已夹取的电量百分比；`<0` 视为不可达 → 返回 null。
 * @param charging 是否充电中；`true` 时描述追加「，充电中」后缀。未知 / 缺充电态必须传 `false`，
 *   不得把不可得状态播报成充电。
 * @return 「电量 N%」或「电量 N%，充电中」；不可达返回 null。
 */
fun batteryDescription(level: Int, charging: Boolean): String? {
    if (level < 0) return null
    return if (charging) "电量 ${level}%，充电中" else "电量 ${level}%"
}

/**
 * 电量图标规格 → 读屏描述（兼容入口）。
 *
 * 充电态取规格的 `showBolt` 旗标（闪电 / 充电位）；规格不可达（null）→ null。
 * 委托到 [batteryDescription(level, charging)]，描述口径两处一致。
 *
 * @param spec 图标规格；`null` 表示电量不可达，不画图标也不挂描述。
 */
fun batteryDescription(spec: BatteryIconSpec?): String? {
    if (spec == null) return null
    return batteryDescription(spec.percent, spec.showBolt)
}

/**
 * 单槽 → 读屏描述（纯 JVM）。
 *
 *  - 纯空白 / 空串 → null（空槽跳过）；
 *  - 命中图标槽标记且规格非空 → 「电量 N%」（充电态带后缀）；
 *  - 命中标记但规格不可解析 / 不可达 → null（与渲染层不画图标口径一致，不把标记串泄给读屏）；
 *  - 普通文本 → 剔除私有标记字符（SOH / STX）并 trim 后的文本；清洗后为空 → null。
 */
internal fun slotDescription(text: String): String? {
    if (InkChromeLayout.slotIsEmpty(text)) return null
    val iconSpec = InkChromeLayout.batteryIconSlotSpec(text)
    if (iconSpec != null) return batteryDescription(iconSpec.percent, iconSpec.showBolt)
    // 标记一（SOH）/ 标记二（STX）规格不可解析 / 不可达：落空，不把控制字符泄给读屏。
    if (text.startsWith(BATTERY_ICON_MARKER) || text.startsWith(BATTERY_NUMBER_MARKER)) return null
    val cleaned = sanitizeSlotText(text)
    return cleaned.ifEmpty { null }
}

/**
 * 整行 → 读屏描述（纯 JVM）：「页眉 左：书名 中：章节 右：…」。
 *
 * 空槽跳过；图标槽用「电量 N%」；私有标记字符一律不进描述。三槽全空 → null。
 *
 * @param regionLabel 区域前缀（[A11Y_REGION_HEADER] / [A11Y_REGION_FOOTER]）。
 * @param left 左槽原文。
 * @param middle 中槽原文。
 * @param right 右槽原文。
 */
fun rowDescription(
    regionLabel: String,
    left: String,
    middle: String,
    right: String,
): String? {
    val entries = listOf(
        A11Y_SLOT_LEFT to slotDescription(left),
        A11Y_SLOT_MIDDLE to slotDescription(middle),
        A11Y_SLOT_RIGHT to slotDescription(right),
    )
    val parts = entries.mapNotNull { (label, desc) -> desc?.let { "$label：$it" } }
    if (parts.isEmpty()) return null
    return truncateDescription("$regionLabel ${parts.joinToString(" ")}")
}

/** 页眉行描述（取 `slots.headerLeft / headerMiddle / headerRight`）。 */
fun headerDescription(slots: ChromeSlotTexts): String? =
    rowDescription(
        A11Y_REGION_HEADER,
        slots.headerLeft,
        slots.headerMiddle,
        slots.headerRight,
    )

/** 页脚行描述（取 `slots.footerLeft / footerMiddle / footerRight`）。 */
fun footerDescription(slots: ChromeSlotTexts): String? =
    rowDescription(
        A11Y_REGION_FOOTER,
        slots.footerLeft,
        slots.footerMiddle,
        slots.footerRight,
    )

/** 剔除私有标记字符（SOH / STX），其余字符保留；首尾空白 trim。 */
internal fun sanitizeSlotText(text: String): String {
    val cleaned = text.filter { it != BATTERY_ICON_MARKER && it != BATTERY_NUMBER_MARKER }
    return cleaned.trim()
}

/** 按码点截断到 [A11Y_MAX_DESCRIPTION_LENGTH]，超长收尾省略号。 */
internal fun truncateDescription(description: String): String {
    val codePoints = description.codePointCount(0, description.length)
    if (codePoints <= A11Y_MAX_DESCRIPTION_LENGTH) return description
    val end = description.offsetByCodePoints(0, A11Y_MAX_DESCRIPTION_LENGTH)
    return description.substring(0, end) + "…"
}

/**
 * 一行槽位 → 读屏遍历索引（纯 JVM，W92）。
 *
 * 用途：给页眉 / 页脚行各槽显式 `traversalIndex`，把朗读顺序钉死为「左 → 中 → 右」，
 * 不再依赖 `Row` 子节点书写序；空槽不占位，索引只分给可朗读槽，按朗读顺序 0..n-1。
 *
 * 口径：
 *  - [active] 与槽序号同序（左 / 中 / 右）；`false` 为空槽，返回 null 不占索引；
 *  - [isRtl] 为当前布局方向；[mirrorInRtl] 决定 RTL 下是否把朗读序镜像到视觉右→左。
 *    默认 `false`（不镜像）：索引按逻辑槽位角色固定（左 0 / 中 1 / 右 2），与
 *    [rowDescription] 条目顺序一致；RTL 视觉位置由 `Row` 方向感知镜像，索引 0 落在
 *    视觉最右槽，遍历自然呈右→左；
 *  - 空表归一为空表；不产负索引、不越界；整行仅一个可朗读槽时，索引表归一为单元素 `[0]`。
 *
 * @param active 各槽是否有可朗读内容。
 * @param isRtl 当前布局方向是否 RTL。
 * @param mirrorInRtl RTL 下是否镜像朗读序（`true` = 视觉右槽先访）。
 * @return 多槽时与 [active] 同序；空槽 → null；非空槽 → 遍历索引；单槽归一为 `[0]`，空表归一为空表。
 */
internal fun slotTraversalIndices(
    active: List<Boolean>,
    isRtl: Boolean,
    mirrorInRtl: Boolean = false,
): List<Int?> {
    if (active.isEmpty()) return emptyList()
    val logicalOrder = active.indices.toList()
    val readingOrder = if (isRtl && mirrorInRtl) logicalOrder.reversed() else logicalOrder
    val result = MutableList<Int?>(active.size) { null }
    var next = 0
    for (slotIndex in readingOrder) {
        if (active[slotIndex]) {
            result[slotIndex] = next
            next++
        }
    }
    // 单槽归一：整行仅一个可朗读槽时，遍历索引表压缩为单元素 [0]（两方向同口径）；
    // 多槽仍按槽位角色保留 null 占位；空表已在入口归一为空表。
    if (next == 1) return listOf(0)
    return result
}

/**
 * 单槽 → 应进读屏树的可朗读串集合（去重对账口径：一槽至多一份可朗读内容）。
 *
 * 文本槽的可视文本与挂描述只能留一份；图标槽的裸数字不单独成节点，合并进「电量 N%」。
 * 空槽 / 不可解析槽返回空集。
 */
internal fun slotAnnounce(text: String): Set<String> =
    setOfNotNull(slotDescription(text))

/**
 * 整行 → 各槽可朗读串集合（与 [rowDescription] 同源，去重对账用）。
 *
 * 合并描述的每个片段必须能在本集合中找到唯一对应槽；集合内不出现第二份重复朗读。
 */
internal fun rowAnnounce(left: String, middle: String, right: String): Set<String> =
    listOf(left, middle, right).mapNotNull { slotDescription(it) }.toSet()
