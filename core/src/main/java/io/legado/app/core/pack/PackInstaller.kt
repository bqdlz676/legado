package io.legado.app.core.pack

import io.legado.app.core.data.source.DegradationLog
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * 安装结论：整片落位完成 / 失败（带原因）。失败不影响编排器处理其它片。
 */
sealed interface InstallOutcome {

    /** 成员全部落位正式目录，索引已登记。 */
    data class Done(val packId: String) : InstallOutcome

    /** 落盘失败；临时件与暂存目录已清，不进正式目录。 */
    data class Failed(val packId: String, val reason: String) : InstallOutcome

    /** 运行期撤选取消；断点 .part 保留，不进安装链路。 */
    data class Cancelled(val packId: String, val reason: String) : InstallOutcome
}

/**
 * 原子落盘安装器：`.part` 校验 → 解包 staging → 成员核对 → rename 到正式目录。
 *
 * 断电 / 崩溃口径：正式目录只在「成员全部落位 staging 且核对通过」后由一次 rename 出现；
 * 中途断电只留 `.part` 与 `.staging/`，下次启动由 [cleanupOrphans] 清掉重来。
 * 半片绝不进正式目录；任一步失败都清临时件并向降级缓冲记一条。
 */
class PackInstaller(
    private val disk: PackDiskPort,
    private val verifier: PackVerifier,
    private val store: PackStore,
    private val degradationLog: DegradationLog = DegradationLog(),
) {

    /**
     * 安装一片。正式目录已在且索引已登记时幂等返回 Done，不重复解包。
     */
    fun install(spec: PackSpec): InstallOutcome {
        val part = PackLayout.part(spec.packId)
        val staging = PackLayout.staging(spec.packId)
        val formal = PackLayout.formal(spec.packId)

        if (store.isInstalled(spec.packId) && disk.exists(formal)) {
            return InstallOutcome.Done(spec.packId)
        }

        // 旧残留先清，避免上一轮断电的 staging / part 污染本轮。
        disk.delete(staging)

        val archiveCheck = verifier.checkArchive(spec, part)
        if (archiveCheck is VerifyResult.Failure) {
            return fail(spec.packId, archiveCheck.reason)
        }

        if (!disk.mkdir(staging)) {
            return fail(spec.packId, "暂存目录创建失败：$staging")
        }

        val extractError = extractToStaging(part, staging)
        if (extractError != null) {
            disk.delete(staging)
            disk.delete(part)
            return fail(spec.packId, extractError)
        }

        val memberCheck = verifier.checkMembers(spec, staging, part)
        if (memberCheck is VerifyResult.Failure) {
            disk.delete(staging)
            return fail(spec.packId, memberCheck.reason)
        }

        // 切片成员（如 books/全唐文.txt.part01）必须在改名进正式目录前拼回原文件：
        // 读取侧 PackAssetSource.ownedMember 只按原路径查 pack/<id>/<path>，不拼回则超 BOOK_FILE_CAP 的
        // 大书装了也读不到（表现为「下完了却打不开」）。核对已在分片口径上完成，故重组放在核对之后。
        val coalesceError = coalesceParts(spec, staging)
        if (coalesceError != null) {
            disk.delete(staging)
            disk.delete(part)
            return fail(spec.packId, coalesceError)
        }

        if (!disk.rename(staging, formal)) {
            disk.delete(staging)
            disk.delete(part)
            return fail(spec.packId, "暂存目录改名正式目录失败：$staging → $formal")
        }

        disk.delete(part)
        // 索引登记逻辑路径：磁盘已是拼好的原文件，若索引仍记 .partNN，DataAssets.list 会把片段名当书名列出，
        // 首启导入就会去导一本不存在的书。两处口径必须同时归一。
        store.markInstalled(spec.copy(memberPaths = spec.memberPaths.map(::logicalMember).distinct()))
        return InstallOutcome.Done(spec.packId)
    }

    /** 去掉分片后缀得到逻辑路径；非分片原样返回。 */
    private fun logicalMember(member: String): String = PART_SUFFIX.replace(member, "")

    /**
     * 把暂存目录里的分片按序拼成原文件并删片段。成功返 null，失败返原因（调用方据此判失败）。
     *
     * 只按本片清单里的分片成员处理，不做目录递归：清单是唯一权威，递归反而会把别的模拟分片卷进来。
     * 缺号一律判失败而不是凑一个短文件——短文件会让阅读器读到被截断的书，比缺书更难排查。
     */
    private fun coalesceParts(spec: PackSpec, staging: String): String? {
        val groups = LinkedHashMap<String, MutableList<String>>()
        for (member in spec.memberPaths) {
            val match = PART_SUFFIX.find(member) ?: continue
            groups.getOrPut(logicalMember(member)) { ArrayList() }.add(member)
        }
        for ((logical, members) in groups) {
            val indexed = members.mapNotNull { name ->
                PART_SUFFIX.find(name)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { it to name }
            }.sortedBy { it.first }
            val indexes = indexed.map { it.first }
            if (indexes != (1..indexed.size).toList()) {
                return "分片缺号，拒绝重组：$logical 期望 1..${indexed.size} 实得 $indexes"
            }
            val parent = logical.substringBeforeLast("/", "")
            if (parent.isNotEmpty() && !disk.exists("$staging/$parent") && !disk.mkdir("$staging/$parent")) {
                return "重组目录不可建：$staging/$parent"
            }
            val sink = disk.openWrite("$staging/$logical")
                ?: return "重组目标不可写：$logical"
            sink.use { out ->
                for ((_, name) in indexed) {
                    val source = disk.openRead("$staging/$name")
                        ?: return "分片不可读：$name"
                    source.use { it.copyTo(out, BUFFER) }
                }
            }
            for ((_, name) in indexed) disk.delete("$staging/$name")
        }
        return null
    }

    /**
     * 启动期清残留：上一轮断电 / 崩溃留下的 `.part` 与 `.staging/` 一律删除。
     *
     * @return 被清掉的条目名列表；无残留返空表。
     */
    fun cleanupOrphans(): List<String> {
        val cleaned = ArrayList<String>()
        for (child in disk.children(PackLayout.ROOT)) {
            when {
                child.endsWith(".part") -> {
                    if (disk.delete("${PackLayout.ROOT}/$child")) cleaned.add(child)
                }
                child.endsWith(".staging") -> {
                    if (disk.delete("${PackLayout.ROOT}/$child")) cleaned.add(child)
                }
            }
        }
        return cleaned
    }

    /** 解包 zip 到 staging；条目路径做目录穿越拦截。成功返 null，失败返原因。 */
    private fun extractToStaging(part: String, staging: String): String? {
        val stream = disk.openRead(part) ?: return "临时件不可读：$part"
        return runCatching {
            ZipInputStream(stream, StandardCharsets.UTF_8).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    val name = safeEntryName(entry.name)
                        ?: return "压缩条目路径非法：${entry.name}"
                    if (entry.isDirectory) {
                        disk.mkdir("$staging/$name")
                    } else {
                        val parent = name.substringBeforeLast("/", "")
                        if (parent.isNotEmpty()) disk.mkdir("$staging/$parent")
                        val sink = disk.openWrite("$staging/$name")
                            ?: return "成员落位不可写：$name"
                        sink.use { out -> zip.copyTo(out, BUFFER) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            null
        }.getOrElse { error -> "解包异常：${error.message ?: error.javaClass.simpleName}" }
    }

    /** 条目名归一化并拦截 `..` 穿越；非法返 null。 */
    private fun safeEntryName(raw: String?): String? {
        val name = raw?.trim()?.replace('\\', '/')?.removePrefix("/").orEmpty()
        if (name.isEmpty() || name.split("/").any { it == ".." }) return null
        return name
    }

    /** 记降级日志并收口失败结论。 */
    private fun fail(packId: String, reason: String): InstallOutcome {
        degradationLog.record("pack/$packId", reason)
        return InstallOutcome.Failed(packId, reason)
    }

    private companion object {
        /** 解包拷贝块 8 KiB：解压期内存占用封顶。 */
        const val BUFFER: Int = 8 * 1024

        /** 分片后缀：打包脚本按行切成 `.part01`、`.part02`…；此处是读写两侧唯一约定的归一锚。 */
        val PART_SUFFIX: Regex = Regex("\\.part(\\d{2})$")
    }
}
