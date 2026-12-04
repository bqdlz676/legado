package io.legado.app.core.pack.wire

import io.legado.app.core.pack.PackStore

/**
 * 卸载钩子：摘片后立刻清在场索引对应项，相关成员路径当轮查询即落 Missing，不留脏命中。
 *
 * 为什么独立成缝：卸载动作归 [PackStore]（摘索引 + 删正式目录与残留临时件），在场表归 wire 索引；
 * 两边必须在同一调用口径内先后完成，否则中间态会出现「目录已删、索引仍命中」的脏读。本件把两步
 * 绑成一个入口，调用方不必记得手工补清索引。
 */
class PackRemovalHooks(
    private val store: PackStore?,
    private val index: PackPresenceIndex,
) {

    /**
     * 卸载一片：先交 [PackStore.uninstall] 摘索引删目录，命中后重建在场表；未装返 false。
     * 清单归属（可补下标记）保留，缺件结论仍能带 `needsPack` 与档位供一键补下。
     */
    fun uninstall(packId: String): Boolean {
        val hit = store?.uninstall(packId) ?: return false
        if (hit) index.evictPack(packId)
        return hit
    }
}
