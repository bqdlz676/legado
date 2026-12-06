package io.legado.app.core.syncdeepen.summary

/**
 * 单条差异记录：条目标识 + 类别。
 * 为什么只携带标识与类别：摘要层只做计数与人读归纳，不承载条目载荷；载荷归变更集层
 * （io.legado.app.core.sync.delta.changeset.EntityChange），本包不跨包复用其类型。
 *
 * @param id 条目全限定标识；空串由调用方保证，本件不做格式校验。
 * @param category 差异类别，见 [DiffCategory]。
 */
data class DiffEntry(
    val id: String,
    val category: DiffCategory,
)
