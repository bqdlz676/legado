package io.legado.app.core.a2.settings2

/**
 * 设置层画像只读快照：读写次数、invalid/dup/noSource/keepTarget 计数、迁移条数。
 *
 * 为什么用不可变快照：计数在登记、写入、迁移三条支路累加，暴露可变字段会被上层读到
 * 半更新状态；冻结一帧便于对账与测试断言。
 */
data class SettingsStats(
    val reads: Long,
    val writes: Long,
    val invalid: Long,
    val dup: Long,
    val noSource: Long,
    val keepTarget: Long,
    val migrated: Long,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: SettingsStats = SettingsStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 被拒输入占比：分母为写入次数，为 0 不除零；上层据此判断配置脏数据程度。 */
    val rejectedRatio: Double
        get() = if (writes == 0L) 0.0 else invalid.toDouble() / writes
}
