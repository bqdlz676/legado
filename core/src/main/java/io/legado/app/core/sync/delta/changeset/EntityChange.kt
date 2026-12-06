package io.legado.app.core.sync.delta.changeset

/**
 * 一条实体变更（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * @param entityId 实体标识；归并按此聚合，空白串视为非法变更，归并时拒绝并留痕。
 * @param kind 变更种类；[ChangeKind.Delete] 时 [payload] 应为 null。
 * @param payload Upsert 的最终态载荷；Delete 为 null。本件不解析载荷内容，只做透传与折叠。
 * @param version 实体版本号（>= 0）；同实体跨侧折叠时版本号高者胜，同号按来源优先兜底。
 * @param side 变更来源侧别；同刻定序的兜底依据。
 * @param updatedAt 最后修改时间戳（毫秒）；只从入参取，本件不读系统时钟，须 > 0。
 */
data class EntityChange(
    val entityId: String,
    val kind: ChangeKind,
    val payload: String?,
    val version: Long,
    val side: ChangeSide,
    val updatedAt: Long,
)
