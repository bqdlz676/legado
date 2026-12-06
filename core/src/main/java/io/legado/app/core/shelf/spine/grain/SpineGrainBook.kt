package io.legado.app.core.shelf.spine.grain

/**
 * 纹理颗粒输入快照（不可变纯数据；core 侧不读系统钟，时间由上层注入）。
 *
 * @param id 稳定标识；仅用于结果回传核对，不参与强度计算。
 * @param addedTimeMs 入库时间戳（毫秒）；与 [nowMs] 相减得书龄；负数属非法输入。
 * @param nowMs 当前时间戳（毫秒），由调用方注入；本件不读系统钟，保证纯 JVM 可复现。
 * @param category 分类名；空白折叠后回落默认分类；同类书共用同一分类分量（去重）。
 */
data class SpineGrainBook(
    val id: String,
    val addedTimeMs: Long,
    val nowMs: Long,
    val category: String,
)
