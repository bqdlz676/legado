package io.legado.app.ui.card

/**
 * 出处许可模型（FU-403 落地类型，Q-855）。
 *
 * 背景：仓内当前 0 条马恩 / 党史条目、0 份可回灌种子（`docs/研究-D18D19数据管线-2026-12-01.md:19`），
 * 本结构只承载「条目出自哪个来源、何种许可、条款链接、可否离线缓存」四类事实位；
 * 不接线任何真实数据源，不写死任何条目或许可结论。后续公开源适配落地后，由适配层填充。
 *
 * 设计口径：
 * - 四个字段全部可空 / 带默认值，旧构造面零改动即可编译；
 * - 许可未核实时 [licenseType] 不得填肯定结论（如「公版」「CC0」），留 null 由卡片走待核态；
 * - [cacheableOffline] 默认 false：许可未核实前不随包离线缓存，避免 copyleft 文案被整包重分发。
 *
 * @param sourceName 来源名（公版底本 / 已核实汇编等）；未接入为 null。
 * @param licenseType 许可类型口径（如 CC0 / 公版 / 未核实）；未核实留 null。
 * @param licenseUrl 许可条款链接；无可核链接为 null。
 * @param cacheableOffline 是否允许随包离线缓存；默认 false，许可核实后由适配层置 true。
 */
data class SourceLicense(
    val sourceName: String? = null,
    val licenseType: String? = null,
    val licenseUrl: String? = null,
    val cacheableOffline: Boolean = false,
) {
    /** 来源名是否可展示：空白视为无出处，卡片走待核空态，不渲染空出处行。 */
    val hasSource: Boolean
        get() = !sourceName.isNullOrBlank()
}
