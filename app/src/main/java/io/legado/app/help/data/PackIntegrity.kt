package io.legado.app.help.data

import io.legado.app.core.pack.PackDiskPort
import java.io.File
import java.security.MessageDigest

/**
 * 已装片离线复核的读侧摘要口（X99）。
 *
 * 为什么单独成件：core [io.legado.app.core.pack.PackVerifier] 的摘要闸只对着下载临时件
 * `.part`；解包落位后归档件已清，数据馆页要对正式目录里的成员做离线复核，需要一道
 * 只读流的分块哈希口。本件不持有状态、不写盘，编排层拿到摘要后自行归类完好 / 损坏。
 *
 * 哈希口径（与打包链 `data_scripts/build-data-packs.py` 对齐）：
 * - 分块 8 KiB 流式喂给 SHA-256，大表不整份读进内存；
 * - 摘要输出小写 hex；缺件 / 流读失败返 null，由编排层归「缺成员 / 不可读」，不抛穿透。
 *
 * 边界（解包后不可复算归档摘要）：清单 `sha256` 对 P1+ 是 zip 归档摘要；成员字节经
 * DEFLATE 压缩后归档，解包落位的成员字节不可反推出归档摘要。本件只提供成员级分块
 * 哈希与落盘时刻读取口；归档摘要比对只能在归档件在位（下载临时件 / 重下链路）时做。
 */
object PackIntegrity {

    /**
     * 单片成员文件的流式 SHA-256（小写 hex）。
     *
     * @param disk 落盘接缝；路径相对 filesDir。
     * @param packId 片标识；成员落位在 `pack/<packId>/<member>`。
     * @param member 成员相对路径（清单 memberPaths 原值）。
     * @return 摘要 hex；缺件 / 不可读 / 读异常返 null。
     */
    fun memberDigest(disk: PackDiskPort, packId: String, member: String): String? {
        val stream = disk.openRead(memberFile(packId, member)) ?: return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            stream.use { input ->
                val buf = ByteArray(CHUNK)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    /**
     * 正式目录下成员文件的最新落盘时刻（epoch 毫秒）。
     *
     * 口径：索引记录时刻缺失 / 无效时的回落来源，取该片全部在册成员 `lastModified()`
     * 的最大值；成员都取不到返 -1，由编排层显「—」，不拿清单生成时间充数。
     *
     * @param root 落盘根目录（filesDir）；与 [FilePackDisk] 同一物理分区。
     * @param packId 片标识。
     * @param members 在册成员相对路径。
     */
    fun newestMemberMtime(root: File, packId: String, members: List<String>): Long {
        var newest = -1L
        for (member in members) {
            val safe = member.trim().replace('\\', '/').removePrefix("/")
            if (safe.isEmpty() || safe.split("/").any { it == ".." }) continue
            val f = File(root, memberFile(packId, safe))
            if (f.isFile) newest = maxOf(newest, f.lastModified())
        }
        return newest
    }

    /** 成员落位相对路径；与 core `PackLayout.memberFile` 同口径。 */
    private fun memberFile(packId: String, member: String): String = "$PACK_ROOT/$packId/$member"

    /** 摘要读块 8 KiB：大表不整份进内存，与下载 / 解包块口径一致。 */
    private const val CHUNK: Int = 8 * 1024

    /** 数据包根目录（相对磁盘接缝根）；与 core `PackLayout.ROOT` 同口径。 */
    private const val PACK_ROOT: String = "pack"
}
