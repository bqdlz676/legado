package io.legado.app.core.datamigrate

/**
 * 迁移状态机状态（DL-MIGRATE-01 口径）。
 *
 * - [IDLE] 未启动；[PREPARING] 校验清单 / 取源快照中；[RUNNING] 迁移进行中；
 * - [PAUSED] 已暂停，保留断点偏移；[DEGRADED] 部分资源未迁，进入降级范围说明；
 * - [COMPLETED] 全部迁完；[FAILED] 迁移失败；[ROLLED_BACK] 已回滚且源数据保留。
 */
enum class MigrationState {
    IDLE,
    PREPARING,
    RUNNING,
    PAUSED,
    DEGRADED,
    COMPLETED,
    FAILED,
    ROLLED_BACK,
}
