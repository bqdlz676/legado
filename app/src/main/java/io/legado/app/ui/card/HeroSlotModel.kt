package io.legado.app.ui.card

// ─────────────────────────── 槽位解析（纯 JVM 数据，组合层与单测共用） ───────────────────────────

/** 卡片槽位渲染态：FILLED 有值渲染条目；PENDING 无数据，统一走待核空态文案，不留白、不占位假数据。 */
internal enum class HeroSlotState { FILLED, PENDING }

/**
 * 条目槽位解析结果。
 *
 * @param state 有值 / 待核
 * @param lines 已清洗（去首尾空白、剔空白项）的条目；PENDING 时恒为空列表
 */
internal data class HeroSlot(
    val state: HeroSlotState,
    val lines: List<String>,
) {
    companion object {
        /** null / 空列表 / 全空白项 → PENDING；否则剔空白项后落 FILLED。 */
        fun from(items: List<String>?): HeroSlot {
            val clean = items.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
            return if (clean.isEmpty()) HeroSlot(HeroSlotState.PENDING, emptyList())
            else HeroSlot(HeroSlotState.FILLED, clean)
        }
    }
}

/**
 * 出处许可槽位解析结果；许可对象为 null 或来源名空白 → PENDING。
 *
 * @param sourceName 来源名；PENDING 时为空串
 * @param licenseType 许可类型口径；未核实为空串
 * @param licenseUrl 许可条款链接；无可核链接为空串
 * @param cacheableOffline 是否允许随包离线缓存；未核实恒 false
 */
internal data class HeroLicenseSlot(
    val state: HeroSlotState,
    val sourceName: String,
    val licenseType: String,
    val licenseUrl: String,
    val cacheableOffline: Boolean,
) {
    companion object {
        fun from(license: SourceLicense?): HeroLicenseSlot {
            if (license == null || !license.hasSource) {
                return HeroLicenseSlot(HeroSlotState.PENDING, "", "", "", false)
            }
            return HeroLicenseSlot(
                state = HeroSlotState.FILLED,
                sourceName = license.sourceName.orEmpty().trim(),
                licenseType = license.licenseType.orEmpty().trim(),
                licenseUrl = license.licenseUrl.orEmpty().trim(),
                cacheableOffline = license.cacheableOffline,
            )
        }
    }
}

/**
 * 出处行文案拼装：来源名 + 许可类型；类型空白时不拼空括号 / 空分隔符。
 * 链接与离线缓存位不上卡，留给后续详情层取用，本函数为纯 JVM 可测。
 */
internal fun buildLicenseText(slot: HeroLicenseSlot): String {
    val base = slot.sourceName
    return if (slot.licenseType.isBlank()) base else "$base · ${slot.licenseType}"
}
