package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort
import java.nio.charset.StandardCharsets

/**
 * 一条已装片索引记录：片标识 + 摘要 + 字节数 + 成员清单 + 落位时刻。
 *
 * @param installedAt 落位时刻（epoch 毫秒字符串）；时钟由注入端口给，索引件不取系统时钟。
 */
data class InstalledEntry(
    val packId: String,
    val sha256: String,
    val bytes: Long,
    val memberPaths: List<String>,
    val installedAt: String,
)

/**
 * 成员路径解析状态：在场可读 / 缺失（带所属片与可否补下标记）。
 *
 * 与 [io.legado.app.core.data.source.AssetResolver] 四级分级对接：本件只回答「成员属于哪片、
 * 片在不在」，Healthy / Drifted 等字节口径仍归 Resolver；缺片时带 [Missing.repairable]
 * 标记供上层出「一键补下」入口，不空白、不崩溃。
 */
sealed interface MemberStatus {

    /** 所属片已装且成员在场。 */
    object Installed : MemberStatus

    /**
     * 成员缺失。
     *
     * @param packId 所属片；路径不属于任何已知片时为 null。
     * @param repairable 可否补下：所属片在清单登记（含已卸载）即 true，交编排器按档位补下。
     */
    data class Missing(val packId: String?, val repairable: Boolean) : MemberStatus
}

/**
 * 已装片索引：`pack/installed.json` 的内存镜像 + 持久化，兼成员路径反查与容量预估。
 *
 * 幂等口径：同片重复登记，摘要一致则保留原落位时刻、不重复写索引；摘要不同（片被更新）
 * 才覆盖记录。索引文件缺失 / 畸形 JSON 回落空索引并置 [parseError]，不抛穿透。
 *
 * 卸载口径：[uninstall] 删索引与正式目录，但成员路径仍在清单登记内，反查仍归属该片，
 * 状态落 Missing(repairable=true)，AssetResolver 侧立刻回落可补下，不记成未知野路径。
 */
class PackStore(
    private val disk: PackDiskPort,
    private val clock: ClockPort,
    private val manifest: PackManifest = PackManifest(emptyList(), null),
) {
    private val entries: LinkedHashMap<String, InstalledEntry> = LinkedHashMap()
    private var loaded: Boolean = false

    /** 索引解析失败原因；null 表示索引可读（含空索引）。 */
    var parseError: String? = null
        private set

    /** 已装片 packId 集合；规划器依赖闸消费。 */
    fun installedIds(): Set<String> {
        ensureLoaded()
        return entries.keys.toSet()
    }

    /** 按 packId 取索引记录；未装返 null。 */
    fun entryOf(packId: String): InstalledEntry? {
        ensureLoaded()
        return entries[packId]
    }

    /** 是否已装。 */
    fun isInstalled(packId: String): Boolean {
        ensureLoaded()
        return entries.containsKey(packId)
    }

    /**
     * 登记一片已装；幂等：摘要一致返回既有记录，摘要不同覆盖并刷新落位时刻。
     * 写盘失败不回滚内存结论（下次启动以磁盘索引为准重建），失败原因留 [parseError]。
     */
    fun markInstalled(spec: PackSpec): InstalledEntry {
        ensureLoaded()
        val existing = entries[spec.packId]
        if (existing != null && existing.sha256.equals(spec.sha256, ignoreCase = true)) {
            return existing
        }
        val record = InstalledEntry(
            packId = spec.packId,
            sha256 = spec.sha256.lowercase(),
            bytes = spec.bytes,
            memberPaths = spec.memberPaths,
            installedAt = clock.nowMillis().toString(),
        )
        entries[spec.packId] = record
        persist()
        return record
    }

    /**
     * 卸载一片：摘索引、删正式目录与残留临时件 / 暂存目录；未装返 false。
     * 成员路径仍归清单登记，补下标记保留。
     */
    fun uninstall(packId: String): Boolean {
        ensureLoaded()
        val hit = entries.remove(packId) != null
        if (hit) {
            disk.delete(PackLayout.formal(packId))
            disk.delete(PackLayout.part(packId))
            disk.delete(PackLayout.staging(packId))
            persist()
        }
        return hit
    }

    /** 摘除一片索引并写盘；未装返 false。 */
    fun remove(packId: String): Boolean = uninstall(packId)

    /**
     * LRU 淘汰：已装字节超过 [maxBytes] 时，按落位时刻从旧到新摘除非保留档位的片，
     * 直到总量回落到上限内。保留档位（默认 P0 内置片）不参与淘汰；无可摘片时停手，
     * 不强行摘内置片。返回被摘除的 packId 列表（旧→新顺序）。
     */
    fun evictLru(maxBytes: Long, keepTiers: Set<PackTier> = setOf(PackTier.P0)): List<String> {
        ensureLoaded()
        val evicted = ArrayList<String>()
        var total = entries.values.sumOf { it.bytes }
        while (total > maxBytes) {
            val removable = entries.values
                .filter { entry ->
                    manifest.specs.firstOrNull { it.packId == entry.packId }?.tier !in keepTiers
                }
                .minByOrNull { it.installedAt }
            if (removable == null) break
            uninstall(removable.packId)
            total -= removable.bytes
            evicted.add(removable.packId)
        }
        return evicted
    }

    /** 已装片字节合计；未登记片按 0 计。供 UI 下载前展示已占空间。 */
    fun installedSizeOf(packIds: Collection<String>): Long {
        ensureLoaded()
        return packIds.sumOf { entries[it]?.bytes ?: 0L }
    }

    /**
     * 选择集中待下字节合计：选中且未装的片求和。供 UI 下载前展示「还要占多少空间」，
     * 与 [StorageGuard] 的预检口径一致；已装片不计入。
     */
    fun pendingBytes(selection: PackSelection): Long {
        ensureLoaded()
        return manifest.specs
            .filter { it.packId in selection.chosen && it.packId !in entries }
            .sumOf { it.bytes }
    }

    /** 反查成员路径所属片：先查已装记录，再退回清单登记（含已卸载片）。 */
    fun ownerOfMember(memberPath: String): String? {
        ensureLoaded()
        entries.values.firstOrNull { it.memberPaths.contains(memberPath) }?.let { return it.packId }
        return manifest.specs.firstOrNull { it.memberPaths.contains(memberPath) }?.packId
    }

    /**
     * 成员路径状态：所属片已装且文件在场 → [MemberStatus.Installed]；
     * 所属片在（含已卸载）但文件缺失 → [MemberStatus.Missing]（repairable=true）；
     * 不属于任何已知片 → Missing(repairable=false)。
     */
    fun memberStatus(memberPath: String): MemberStatus {
        ensureLoaded()
        val owner = ownerOfMember(memberPath) ?: return MemberStatus.Missing(null, false)
        if (!entries.containsKey(owner)) {
            return MemberStatus.Missing(owner, repairable = true)
        }
        val onDisk = disk.exists(PackLayout.memberFile(owner, memberPath))
        return if (onDisk) MemberStatus.Installed else MemberStatus.Missing(owner, repairable = true)
    }

    /** 惰性装载索引；只在首次访问时读盘一次。 */
    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val text = runCatching {
            disk.openRead(PackLayout.INDEX_FILE)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return

        val root = PackJson.obj(PackJson.parse(text))
        if (root.isEmpty()) {
            parseError = "已装索引根节点不是 JSON 对象"
            return
        }
        for (raw in PackJson.arr(root["packs"])) {
            val obj = PackJson.obj(raw)
            val packId = PackJson.str(obj["packId"])?.trim().orEmpty()
            val sha = PackJson.str(obj["sha256"]).orEmpty()
            if (packId.isEmpty()) continue
            val members = PackJson.arr(obj["memberPaths"]).mapNotNull { PackJson.str(it) }
            val at = PackJson.str(obj["installedAt"]).orEmpty()
            val bytes = PackJson.num(obj["bytes"])?.toLong() ?: 0L
            entries[packId] = InstalledEntry(packId, sha, bytes, members, at)
        }
    }

    /** 全量回写索引；写失败置 parseError，不清空内存表。 */
    private fun persist() {
        val sink = disk.openWrite(PackLayout.INDEX_FILE)
        if (sink == null) {
            parseError = "索引文件不可写：${PackLayout.INDEX_FILE}"
            return
        }
        runCatching {
            sink.use { out -> out.write(serialize().toByteArray(StandardCharsets.UTF_8)) }
        }.onFailure { parseError = "索引写盘异常：${it.message ?: it.javaClass.simpleName}" }
    }

    /** 手工序列化索引：条目少（百级），不引 JSON 库；字符串转义收口到一处。 */
    private fun serialize(): String {
        val sb = StringBuilder()
        sb.append("{\"packs\":[")
        val list = entries.values.toList()
        for (i in list.indices) {
            val e = list[i]
            if (i > 0) sb.append(',')
            sb.append("{\"packId\":").append(quote(e.packId))
                .append(",\"sha256\":").append(quote(e.sha256))
                .append(",\"bytes\":").append(e.bytes)
                .append(",\"memberPaths\":[")
            e.memberPaths.forEachIndexed { j, m ->
                if (j > 0) sb.append(',')
                sb.append(quote(m))
            }
            sb.append("],\"installedAt\":").append(quote(e.installedAt)).append('}')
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
}
