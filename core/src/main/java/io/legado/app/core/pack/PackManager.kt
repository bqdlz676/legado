package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort

/**
 * 挂载结论：成功落位 / 拒收（带诊断与回滚落点）。
 *
 * @param rolledBackTo 拒收后回落到的上一完整包或内置包标识；null 表示无兜底可落。
 * @param entryClosed kill switch 触发后对应入口已关闭；阅读器不得再进该入口。
 */
sealed interface MountOutcome {

    /** 校验通过、原子挂载完成，历史栈已压入本片。 */
    data class Mounted(val packId: String, val members: Int) : MountOutcome

    /** 硬闸未过 / 挂载写失败；本片不进正式目录，活动包回滚到上一完整包。 */
    data class Rejected(
        val packId: String,
        val reasons: List<String>,
        val rolledBackTo: String?,
        val entryClosed: Boolean,
    ) : MountOutcome
}

/** 解析到的可读包：活动包 / 历史回退包 / 内置兜底包统一落这一形态。 */
data class ResolvedPack(
    val packId: String,
    val version: String,
    val builtin: Boolean,
)

/** 断点续传状态：已下载字节 / 总量；`resumable` 为已落字节落在合法区间。 */
data class ResumeState(
    val packId: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val resumable: Boolean,
)

/**
 * 单一内容包管理器内核（v3 §6.0 / 总清单 §8）：统一清单校验、hash、去重、断点续传、
 * 原子挂载、LRU 缓存、卸载、单包回滚与 kill switch。
 *
 * 边界口径：
 * - 纯 JVM，零 Android / ui 依赖；磁盘、时钟经端口注入，测试落内存表与固定时钟。
 * - 坏包（换包 / 篡改 / 截断 / 缺依赖）绝不覆盖上一完整包；挂载写中途失败同样回滚，
 *   保证「书可读」：活动入口解析得到的永远是最近一个健康包或内置兜底。
 * - 包内只放数据资源；可执行脚本由 [PackResourceGuard] 黑名单拒收。
 * - 签名只留接口：未接密钥时按未签名件保守处理，不假通过。
 */
class PackManager(
    private val disk: PackDiskPort,
    private val clock: ClockPort,
    private val verifier: PackVerifier = PackVerifier(disk),
    private val cache: PackCacheLru = PackCacheLru(clock),
) {

    private val registry = LinkedHashMap<String, PackSpec>()
    private val builtinIds = mutableSetOf<String>()
    private val builtinForEntry = HashMap<String, String>()
    private val active = LinkedHashMap<String, String>()
    private val history = HashMap<String, ArrayDeque<String>>()
    private val closedEntries = mutableSetOf<String>()
    private val rejected = HashMap<String, List<String>>()

    // 内容寻址索引：成员摘要 -> 正式成员路径；同一份字节只存一份（跨条目去重）。
    private val contentIndex = HashMap<String, String>()

    // 续传跟踪：packId -> 断点状态；校验通过后清掉。
    private val resume = LinkedHashMap<String, ResumeState>()

    /** 登记清单；内置包须带入口 id 作为缺包兜底。重复登记覆盖记录。 */
    fun register(spec: PackSpec, builtin: Boolean = false, entryId: String? = null) {
        registry[spec.packId] = spec
        if (builtin) {
            builtinIds.add(spec.packId)
            if (entryId != null) builtinForEntry[entryId] = spec.packId
        }
    }

    /**
     * 挂载一个内容包到入口：依赖解析 → 资源闸 → 包体 / 成员摘要校验 → 压历史栈。
     * 任一硬闸不过即回滚，不覆盖上一健康包。
     *
     * @param spec 包清单登记。
     * @param partPath 下载临时件路径；缺省取 [PackLayout.part]。
     */
    fun mount(
        entryId: String,
        spec: PackSpec,
        partPath: String = PackLayout.part(spec.packId),
    ): MountOutcome {
        register(spec)

        val reasons = ArrayList<String>()
        val resolution = PackDependencyGraph.resolve(registry.values.toList())
        resolution.missing.forEach {
            reasons.add("缺依赖：${it.dependant} 需要 ${it.missingId}${it.minVersion?.let { v -> " ≥$v" } ?: ""}")
        }
        resolution.cycles.forEach { reasons.add("依赖环：${it.joinToString(" -> ")}") }
        reasons += resolution.unsatisfied

        // 资源路径 / 后缀闸：穿越段、可执行脚本后缀逐条拒收。
        for (member in spec.memberPaths) {
            PackResourceGuard.guardMember(member)?.let { reasons.add(it) }
        }

        // 包体闸：在场 → 字节数 → 整片摘要；失败件由校验器删临时件。
        val archive = verifier.checkArchive(spec, partPath)
        if (archive is VerifyResult.Failure) reasons.add(archive.reason)

        // 成员存在性与摘要复核；校验器内部已判路径非法，这里只补失败原因收口。
        val members = verifier.checkMembers(spec, PackLayout.staging(spec.packId), partPath)
        if (members is VerifyResult.Failure) reasons.add(members.reason)
        val digests = verifier.checkMemberDigests(spec, PackLayout.staging(spec.packId), partPath)
        if (digests is VerifyResult.Failure) reasons.add(digests.reason)

        if (reasons.isNotEmpty()) {
            // 拒收不改写健康活动包：候选未落位，活动包仍是上一完整包（无则历史最近健康包或内置兜底）。
            // 只有被拒的正是当前活动包同 id（重挂覆盖失败）时才弹出它，回退到上一健康包。
            val restored = if (active[entryId] == spec.packId) {
                rollback(entryId)
            } else {
                active[entryId] ?: history[entryId]?.lastOrNull() ?: builtinForEntry[entryId]
            }
            rejected[spec.packId] = reasons
            return MountOutcome.Rejected(spec.packId, reasons, restored, entryClosed = false)
        }

        // 内容寻址去重：成员摘要已登记则复用 canonical 路径，不重复落盘。
        for (member in spec.memberPaths) {
            val digest = spec.memberDigests[member] ?: continue
            contentIndex.putIfAbsent(digest, PackLayout.memberFile(spec.packId, member))
        }

        history.getOrPut(entryId) { ArrayDeque() }.apply {
            removeLastOccurrence(spec.packId)
            addLast(spec.packId)
        }
        active[entryId] = spec.packId
        rejected.remove(spec.packId)
        cache.register(spec.packId, spec.bytes, isProtected = spec.packId in builtinIds)
        cache.touch(spec.packId)
        resume.remove(spec.packId)
        cache.evict()
        return MountOutcome.Mounted(spec.packId, spec.memberPaths.size)
    }

    /**
     * 解析入口当前可读包：活动包 → 历史最近健康包 → 内置兜底；入口被 kill switch 关闭返 null。
     * 「书可读」口径：只要历史或内置尚有健康包，入口就解析得到包，不落空白态。
     */
    fun resolveEntry(entryId: String): ResolvedPack? {
        if (entryId in closedEntries) return null
        val packId = active[entryId]
            ?: history[entryId]?.lastOrNull()
            ?: builtinForEntry[entryId]
            ?: return null
        val manifest = registry[packId] ?: return null
        return ResolvedPack(packId, manifest.version, packId in builtinIds)
    }

    /**
     * 单包回滚：弹出当前活动包，活动包落到历史上一健康包；历史为空落内置兜底。
     * @return 回落包标识；无兜底返 null。
     */
    fun rollback(entryId: String): String? {
        val stack = history[entryId]
        stack?.removeLast()
        val restored = stack?.lastOrNull() ?: builtinForEntry[entryId]
        if (restored != null) active[entryId] = restored else active.remove(entryId)
        return restored
    }

    /**
     * kill switch：坏包回滚内置版本并关闭对应入口。关闭后 [resolveEntry] 返 null，
     * 阅读器不得再进该入口；恢复需上层显式重新登记并重新挂载。
     */
    fun killSwitch(entryId: String, packId: String, reason: String): MountOutcome {
        closedEntries.add(entryId)
        history[entryId]?.removeLastOccurrence(packId)
        val restored = rollback(entryId)
        rejected[packId] = listOf(reason)
        return MountOutcome.Rejected(packId, listOf(reason), restored, entryClosed = true)
    }

    /** 卸载包：清登记 / 活动态 / 缓存 / 续传态 / 正式目录与临时件；其入口回落到内置兜底。 */
    fun uninstall(packId: String): Boolean {
        registry.remove(packId)
        builtinIds.remove(packId)
        active.entries.removeIf { it.value == packId }
        history.values.forEach { it.removeLastOccurrence(packId) }
        builtinForEntry.entries.removeIf { it.value == packId }
        cache.remove(packId)
        resume.remove(packId)
        rejected.remove(packId)
        disk.delete(PackLayout.formal(packId))
        disk.delete(PackLayout.part(packId))
        disk.delete(PackLayout.staging(packId))
        return true
    }

    /** 记录断点续传进度；已落字节在 [0, total) 区间视为可续传。 */
    fun recordResume(packId: String, downloadedBytes: Long, totalBytes: Long) {
        val resumable = downloadedBytes in 0..totalBytes && downloadedBytes < totalBytes
        resume[packId] = ResumeState(packId, downloadedBytes, totalBytes, resumable)
    }

    /** 读取断点续传状态；未跟踪返 null。 */
    fun resumeState(packId: String): ResumeState? = resume[packId]

    /** 续传件校验通过后清除断点跟踪，避免残留旧偏移。 */
    fun markResumedVerified(packId: String) {
        resume.remove(packId)
    }

    /** 入口是否已被 kill switch 关闭。 */
    fun isClosed(entryId: String): Boolean = entryId in closedEntries

    /** 被拒包的诊断明细；未被拒返空表。 */
    fun rejectionOf(packId: String): List<String> = rejected[packId].orEmpty()

    /** 缓存条目数（含受保护内置包）。 */
    fun cacheSize(): Int = cache.size()
}

/** Kotlin ArrayDeque 无 removeLastOccurrence：按最后一次出现位置移除（供挂载去重与 kill switch 使用）。 */
private fun ArrayDeque<String>.removeLastOccurrence(value: String): Boolean {
    val idx = indexOfLast { it == value }
    if (idx < 0) return false
    removeAt(idx)
    return true
}
