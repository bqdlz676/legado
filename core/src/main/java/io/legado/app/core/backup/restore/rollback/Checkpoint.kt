package io.legado.app.core.backup.restore.rollback

/**
 * 恢复前快照标记（不可变）：回滚时凭此定位被改写实体的旧态来源。
 *
 * @property entity 实体名，与计划步骤对齐。
 * @property stepNo 步骤序号（从 1 起）；0 表示未挂具体步骤的基底快照。
 * @property atMs 快照时刻（毫秒，入参注入，不读系统时钟）。
 */
data class Checkpoint(
    val entity: String,
    val stepNo: Int,
    val atMs: Long,
)
