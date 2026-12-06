package io.legado.app.core.shelfdensity.prefetch

/**
 * 预取槽位输入快照（不可变纯数据；core 侧不读系统钟，时间由上层注入）。
 *
 * @param id 稳定标识；供计划序号回查槽位标识。
 * @param index 槽位在整条书架上的序号；与预取计划的序号口径一致。
 */
data class PrefetchSlot(
    val id: String,
    val index: Int,
)
