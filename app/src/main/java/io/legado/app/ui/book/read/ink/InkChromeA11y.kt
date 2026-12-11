package io.legado.app.ui.book.read.ink

/**
 * 页眉 / 页脚读屏（TalkBack）描述纯函数层（patch252-w31-a11y）。
 *
 * 背景：电量图标槽是纯 Compose `Canvas.drawRect`，Canvas 自身不带语义；图标槽在装配层用
 * 私有标记 [BATTERY_ICON_MARKER]（`'\u0001'`，SOH）编码「标记 + 百分比」。标记串若直接
 * 进语义树，读屏会念出不可见控制字符。本件只产描述串：不触 Compose / View / Context，
 * 可在纯 JVM 单测里跑；Compose 层只把描述挂到 `Modifier.semantics`，不改任何渲染路径。
 *
 * 口径：
 *  - 电量图标规格为 null（不可达哨兵 -1）→ 描述 null，不补假电量；
 *  - 空槽（空串 / 纯空白）跳过，不进整行描述；
 *  - 图标槽描述固定「电量 N%」，N 取规格已夹取后的百分比；
 *  - 普通文本槽：私有标记字符一律剔除后原样进描述（标记绝不外泄给读屏）；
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
 * 电量图标 → 读屏描述；规格不可达（null）→ null。
 *
 * 口径独立声明：读屏描述口径**独立于视觉口径**（视觉槽格式见 [BatteryTextFormat]）——
 * 视觉上可切裸数字 / 带百分号，读屏恒带单位与语义「电量 N%」；二者不一致不是 bug，
 * 无障碍播报必须能听懂「这是电量、占多少」，视觉窄槽只负责省字。
 *
 * @param spec 图标规格；`null` 表示电量不可达，不画图标也不挂描述。
 * @return 「电量 N%」；不可达返回 null。
 */
fun batteryDescription(spec: BatteryIconSpec?): String? {
    if (spec == null) return null
    return "电量 ${spec.percent}%"
}

/**
 * 单槽 → 读屏描述（纯 JVM）。
 *
 *  - 纯空白 / 空串 → null（空槽跳过）；
 *  - 命中图标槽标记且规格非空 → 「电量 N%」；
 *  - 命中标记但规格不可解析 / 不可达 → null（与渲染层不画图标口径一致，不把标记串泄给读屏）；
 *  - 普通文本 → 剔除私有标记字符并 trim 后的文本；清洗后为空 → null。
 */
internal fun slotDescription(text: String): String? {
    if (InkChromeLayout.slotIsEmpty(text)) return null
    val iconSpec = InkChromeLayout.batteryIconSlotSpec(text)
    if (iconSpec != null) return batteryDescription(iconSpec)
    if (text.startsWith(BATTERY_ICON_MARKER)) return null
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

/** 剔除私有标记字符（SOH），其余字符保留；首尾空白 trim。 */
internal fun sanitizeSlotText(text: String): String {
    val cleaned = text.filter { it != BATTERY_ICON_MARKER }
    return cleaned.trim()
}

/** 按码点截断到 [A11Y_MAX_DESCRIPTION_LENGTH]，超长收尾省略号。 */
internal fun truncateDescription(description: String): String {
    val codePoints = description.codePointCount(0, description.length)
    if (codePoints <= A11Y_MAX_DESCRIPTION_LENGTH) return description
    val end = description.offsetByCodePoints(0, A11Y_MAX_DESCRIPTION_LENGTH)
    return description.substring(0, end) + "…"
}
