package io.legado.app.core.pack.wire

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.pack.PackDiskPort
import io.legado.app.core.pack.PackLayout
import java.io.InputStream

/**
 * 包内优先资产源：先在已装片正式目录按成员路径取字节，未命中回落注入的内置源（P0 assets）。
 *
 * 为什么加这一层：解析层只认 [AssetSource] 接缝，不感知片目录；本件把「已装片 → 内置」两级供数
 * 收口成同一个源，上层 Resolver 无需改判定次序。归属在盘上无文件（半片 / 被清残留）时不算命中，
 * 交内置回落；任一读取失败返 null / false / -1，不抛异常穿透（缺数据不崩口径）。
 */
class PackAssetSource(
    private val disk: PackDiskPort?,
    private val index: PackPresenceIndex,
    private val builtin: AssetSource,
) : AssetSource {

    override fun open(path: String): InputStream? {
        ownedMember(path)?.let { member ->
            disk?.openRead(member)?.let { return it }
        }
        return builtin.open(path)
    }

    override fun exists(path: String): Boolean {
        if (ownedMember(path) != null) return true
        return builtin.exists(path)
    }

    override fun bytes(path: String): Long {
        ownedMember(path)?.let { member ->
            disk?.length(member)?.takeIf { it >= 0 }?.let { return it }
        }
        return builtin.bytes(path)
    }

    override fun list(prefix: String): List<String> = builtin.list(prefix)

    /** 取已装归属对应的正式目录成员路径；归属在盘上无文件时返 null，交内置回落。 */
    private fun ownedMember(path: String): String? {
        val ref = index.presentOwner(path) ?: return null
        val disk = disk ?: return null
        val member = PackLayout.memberFile(ref.packId, path)
        return if (disk.exists(member)) member else null
    }
}
