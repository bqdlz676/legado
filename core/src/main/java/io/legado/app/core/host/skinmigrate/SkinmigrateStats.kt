package io.legado.app.core.host.skinmigrate

/**
 * 旧皮肤迁移统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 旧表色值打包非法被跳过；
 * 冲突数 = 与表内旧值冲突并保留旧值的字段；未知数 = 无对应令牌的旧键；
 * 迁入数 = 落地新令牌表的字段；成功数 = 被接受并改了状态的导入事件。
 */
data class SkinmigrateStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val conflictCount: Int = 0,
    val unknownCount: Int = 0,
    val migratedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "conflictCount" to conflictCount,
        "unknownCount" to unknownCount,
        "migratedCount" to migratedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SkinmigrateStats = SkinmigrateStats()
    }
}
