package io.legado.app.core.pack

/**
 * 内容包回滚闸（总规格 §6.0：坏包 / 换包 / 篡改 / 截断 / 缺依赖四类坏包回滚上一完整包且书可读）。
 *
 * 口径：
 * - [snapshotBeforeInstall] 在换新包前登记上一完整包的索引快照；
 * - [rollbackFailed] 坏包落盘失败后，清掉本轮新包的 formal / staging / part 残留，
 *   把上一完整包索引恢复回去——旧正式目录在原子 rename 之前一直保留在磁盘上，回滚后仍可读；
 * - [rollbackSingle] 单包回滚：只摘片清残留，不恢复旧包（用户主动撤选 / 废弃片口径）。
 *
 * 边界：回滚只动数据包目录与索引，不回滚已写入的阅读记录 / 藏书库；快照在内存表内，
 * 进程重启后以磁盘索引为准重建，不跨进程保留 checkpoint。
 */
class PackRollbackGuard(
    private val store: PackStore,
    private val disk: PackDiskPort,
    private val manifest: PackManifest = PackManifest(emptyList(), null),
) {

    /** packId → 换新包前的上一完整包快照；回滚成功即摘除。 */
    private val checkpoints: HashMap<String, PackSpec> = HashMap()

    /** 安装前登记旧包快照；该片原本未装则不留 checkpoint。 */
    fun snapshotBeforeInstall(spec: PackSpec) {
        val entry = store.entryOf(spec.packId) ?: return
        checkpoints[spec.packId] = manifest.specOf(spec.packId)?.copy(
            sha256 = entry.sha256,
            bytes = entry.bytes,
            memberPaths = entry.memberPaths,
        ) ?: PackSpec(
            packId = entry.packId,
            tier = PackTier.P1,
            bytes = entry.bytes,
            sha256 = entry.sha256,
            memberPaths = entry.memberPaths,
            minCoreVersion = "",
            requires = emptyList(),
        )
    }

    /**
     * 坏包回滚：清本轮新包残留并恢复上一完整包。
     *
     * @return 恢复回来的上一完整包快照；原本未装（无旧包可回）返 null。
     */
    fun rollbackFailed(packId: String): PackSpec? {
        disk.delete(PackLayout.formal(packId))
        disk.delete(PackLayout.staging(packId))
        disk.delete(PackLayout.part(packId))
        store.uninstall(packId)
        val previous = checkpoints.remove(packId) ?: return null
        store.markInstalled(previous)
        return previous
    }

    /** 单包回滚：摘片并清残留，不恢复旧包。返回是否摘除成功。 */
    fun rollbackSingle(packId: String): Boolean = store.uninstall(packId)
}
