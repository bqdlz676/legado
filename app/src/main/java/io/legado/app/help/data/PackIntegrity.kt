package io.legado.app.help.data

import io.legado.app.core.pack.PackDiskPort
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * 已装片离线复核的读侧摘要口（X99 / X105 / X116）。
 *
 * 为什么单独成件：core [io.legado.app.core.pack.PackVerifier] 的摘要闸只对着下载临时件
 * `.part`；解包落位后归档件已清，数据馆页要对正式目录里的成员做离线复核，需要一道
 * 只读流的分块哈希口。本件不持有校验结论、不写安装索引；编排层拿到摘要后自行归类完好 / 损坏。
 *
 * 哈希口径（与打包链 `data_scripts/build-data-packs.py` 对齐）：
 * - 分块 8 KiB 流式喂给 SHA-256，大表不整份读进内存；
 * - 摘要输出小写 hex；缺件 / 流读失败返 null，由编排层归「缺成员 / 不可读」，不抛穿透。
 *
 * 边界（解包后不可复算归档摘要）：清单 `sha256` 对 P1+ 是 zip 归档摘要；成员字节经
 * DEFLATE 压缩后归档，解包落位的成员字节不可反推出归档摘要。本件只提供成员级分块
 * 哈希、落盘时刻读取口与成员摘要读侧缓存；归档摘要比对只能在归档件在位（下载临时件 /
 * 重下链路）时做。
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
    fun memberDigest(disk: PackDiskPort, packId: String, member: String): String? =
        digestOf { disk.openRead(memberFile(packId, member)) }

    /**
     * 通用流式 SHA-256 口：给定输入流提供者，返回小写 hex。
     *
     * 为什么单独抽：P1+ 成员从磁盘接缝读，P0 内置成员从资产源（APK assets）读，
     * 两路供数不同但哈希口径必须一致；编排层按档位选供数口，本件只认流。
     *
     * @param openStream 输入流提供者；返回 null 表示缺件 / 不可读。
     * @return 摘要 hex；缺流 / 读异常返 null，不抛穿透。
     */
    fun digestOf(openStream: () -> InputStream?): String? {
        val stream = openStream() ?: return null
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

    /**
     * 成员摘要读侧缓存（X116）：深校验逐件重算 SHA-256 是整表 IO；本轮复校 / 重启后复校
     * 先命中缓存，未命中再读盘重算。缓存只存「实测成员摘要」，对照值永远取清单登记值，
     * 缓存值本身不作为通过依据。
     *
     * 为什么独立成件：core 已装索引（`PackStore`）只持久化片级归档摘要与成员路径，
     * 不背成员摘要表；本缓存在 App 读侧叠一层，不回写 core 索引、不造第二份安装记录。
     *
     * 失效条件（快照键任一段变化，整包缓存条目作废重算）：
     * 1. 包重装：索引记录归档摘要 `entrySha` 或落位时刻 `installedAt` 变化（覆盖装 / 重装）；
     * 2. 清单版本变化：清单根 `generatedAtUtc`（`manifestVersion`）变化；
     * 3. 摘要表变化：清单 `memberDigests` 键值表指纹变化。
     *
     * 边界口径：
     * - 旁路文件读不出 / JSON 畸形 / 条目字段非法：整表或该包条目丢弃，按未命中重算，
     *   不崩、不拿脏摘要去比对；
     * - 缓存内单条摘要非法（非 64 位十六进制）：摘除该成员条目，其余成员缓存保留；
     * - 写盘失败只留内存结论，不抛到校验主链（与 `PackStore.persist` 同口径）。
     */
    object MemberDigestCache {

        /** 旁路文件路径：与 `installed.json` 同目录、隐藏文件名，不进安装器 / 卸载器清理面。 */
        private const val CACHE_FILE: String = "pack/.member-digest-cache.json"

        /** packId → 包条目；LinkedHashMap 保插入序，序列化稳定。 */
        private val packs = LinkedHashMap<String, PackEntry>()

        /** 惰性装载只做一次：损坏文件不每次深校验都重读一遍。 */
        private var loaded = false

        /** 单包缓存条目：[snapshot] 为失效快照键，[digests] 成员路径 → 实测摘要 hex。 */
        private data class PackEntry(
            var snapshot: String,
            val digests: LinkedHashMap<String, String>,
        )

        /**
         * 算快照键：四段拼成单一字符串。任一段为空也参与拼接，避免不同包键位互串；
         * 调用方只需把本键透传，不自行拆段比较。
         *
         * @param entrySha 索引记录归档摘要（[io.legado.app.core.pack.InstalledEntry.sha256]）；P0 内置片为空串。
         * @param installedAt 索引落位时刻（[io.legado.app.core.pack.InstalledEntry.installedAt]）；P0 为空串。
         * @param manifestVersion 清单根 `generatedAtUtc`；取不到传「—」或空串。
         * @param digestTable 清单 `memberDigests` 登记表；参与指纹的是键值全集。
         */
        fun snapshotKey(
            entrySha: String,
            installedAt: String,
            manifestVersion: String,
            digestTable: Map<String, String>,
        ): String {
            val fingerprint = digestTable.entries
                .sortedBy { it.key }
                .joinToString(";") { "${it.key}=${it.value}" }
            return "$entrySha|$installedAt|$manifestVersion|${digestTable.size}|$fingerprint"
        }

        /**
         * 取缓存摘要；快照不符 / 条目损坏返 null，由调用侧重算。
         *
         * @param disk 落盘接缝；仅用于首次惰性装载旁路缓存，命中路径不碰盘。
         * @param packId 片标识。
         * @param snapshot 当前快照键；与缓存键不一致整包作废。
         * @param member 成员相对路径。
         */
        fun cached(disk: PackDiskPort, packId: String, snapshot: String, member: String): String? {
            ensureLoaded(disk)
            val entry = packs[packId] ?: return null
            if (entry.snapshot != snapshot) {
                packs.remove(packId)
                return null
            }
            val digest = entry.digests[member] ?: return null
            if (isValidHex(digest)) return digest
            // 单条损坏：摘除此成员条目，其余保留；按未命中重算。
            entry.digests.remove(member)
            return null
        }

        /**
         * 写一条实测摘要进内存缓存；快照变了先清该包旧条目再落新值。
         * 只更内存，不落盘；一片成员比对完由 [persist] 批量回写，避免逐成员整表重写。
         */
        fun store(disk: PackDiskPort, packId: String, snapshot: String, member: String, digest: String) {
            ensureLoaded(disk)
            val entry = packs.getOrPut(packId) { PackEntry(snapshot, LinkedHashMap()) }
            if (entry.snapshot != snapshot) {
                entry.digests.clear()
                entry.snapshot = snapshot
            }
            entry.digests[member] = digest
        }

        /** 批量回写旁路缓存；一片深校验结束后调一次。写失败收口到 runCatching，不清内存表。 */
        fun persist(disk: PackDiskPort) {
            runCatching {
                val sink = disk.openWrite(CACHE_FILE) ?: return
                sink.use { out -> out.write(serialize().toByteArray(Charsets.UTF_8)) }
            }
        }

        /** 摘除一片缓存：卸载 / 重装链路调用；索引记录本身由 core `PackStore` 收口。 */
        fun evict(packId: String) {
            packs.remove(packId)
        }

        /** 整表清空：清单版本整体切换等场景的兜底入口。 */
        fun clear() {
            packs.clear()
        }

        /** 惰性装载旁路缓存；任何解析异常都回落空缓存，不抛穿透。 */
        private fun ensureLoaded(disk: PackDiskPort) {
            if (loaded) return
            loaded = true
            val text = runCatching {
                disk.openRead(CACHE_FILE)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull() ?: return

            runCatching {
                val root = JSONObject(text)
                val arr = root.optJSONArray("packs") ?: return@runCatching
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pid = obj.optString("packId")
                    val snap = obj.optString("snapshot")
                    if (pid.isEmpty() || snap.isEmpty()) continue
                    val digests = LinkedHashMap<String, String>()
                    val digObj = obj.optJSONObject("digests") ?: continue
                    val keys = digObj.keys()
                    while (keys.hasNext()) {
                        val member = keys.next()
                        val digest = digObj.optString(member)
                        if (isValidHex(digest)) digests[member] = digest
                    }
                    packs[pid] = PackEntry(snap, digests)
                }
            }.onFailure {
                // 缓存损坏：整表丢弃，按空缓存重算；异常不上抛到校验链。
                packs.clear()
            }
        }

        /** 手工序列化：条目少（百级片 × 十数成员），不引 JSON 库；字符串转义收口到一处。 */
        private fun serialize(): String {
            val sb = StringBuilder()
            sb.append("{\"packs\":[")
            packs.entries.forEachIndexed { i, (pid, entry) ->
                if (i > 0) sb.append(',')
                sb.append("{\"packId\":").append(quote(pid))
                    .append(",\"snapshot\":").append(quote(entry.snapshot))
                    .append(",\"digests\":{")
                // Map 本身不可迭代；forEachIndexed 走 entries（Iterable），与外层 packs 同型。
                entry.digests.entries.forEachIndexed { j, (member, digest) ->
                    if (j > 0) sb.append(',')
                    sb.append(quote(member)).append(':').append(quote(digest))
                }
                sb.append("}}")
            }
            sb.append("]}")
            return sb.toString()
        }

        /** JSON 字符串转义：引号 / 反斜杠 / 控制字符；其余字符原样落。 */
        private fun quote(raw: String): String {
            val sb = StringBuilder("\"")
            for (ch in raw) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch < ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
                }
            }
            return sb.append('"').toString()
        }

        /** 摘要合法性：64 位十六进制；非法值不进缓存、不参与比对。 */
        private fun isValidHex(value: String): Boolean =
            value.length == 64 && value.all {
                it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
            }
    }
}
