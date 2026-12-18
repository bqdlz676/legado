package io.legado.app.ui.map.chapter

/**
 * 挂载失败 / 回滚留痕原因。
 *
 * 覆盖三类闸：摘要不符 [DIGEST_MISMATCH]，结构损坏 [BAD_JSON] / [MISSING_FIELD]，
 * 版本超口径 [UNSUPPORTED_VERSION]。解析侧失败类别在 [mapInvalidReason] 内一一映射到这里。
 */
enum class ChapterPackFailReason {

    DIGEST_MISMATCH,
    BAD_JSON,
    MISSING_FIELD,
    UNSUPPORTED_VERSION,
}

/**
 * 一次挂载尝试的结果。
 *
 * [Activated] 本次新激活；[AlreadyActive] 同包重复挂载幂等收口；
 * [RolledBackToBuiltin] 坏包已回滚到同 id 内置版本；[Failed] 坏包无内置可回滚，
 * 标记失败且不影响其余包与核心阅读。
 */
sealed interface ChapterPackMountOutcome {

    /** 本次新激活一个包。 */
    data class Activated(val descriptor: ChapterPackDescriptor) : ChapterPackMountOutcome

    /** 同 id 同版本同摘要已在活动集，重复挂载不重复入表。 */
    object AlreadyActive : ChapterPackMountOutcome

    /** 坏包回滚到内置版本，[rollback] 记录原因与内置版本号。 */
    data class RolledBackToBuiltin(val rollback: ChapterPackRollback) : ChapterPackMountOutcome

    /** 坏包无内置可回滚，[reason] 与 [detail] 进失败表。 */
    data class Failed(val reason: ChapterPackFailReason, val detail: String) : ChapterPackMountOutcome
}

/**
 * 回滚记录：哪个包、因何坏掉、回落到哪个内置版本。
 *
 * 进体检页与降级日志；只记事实，不在此触发二次重试。
 */
data class ChapterPackRollback(
    val packId: ChapterPackId,
    val reason: ChapterPackFailReason,
    val builtinVersion: String,
    val detail: String,
)

/** 失败条目内部记录：不进活动集，只供查询与留痕。 */
internal data class FailedEntry(
    val reason: ChapterPackFailReason,
    val detail: String,
)

/**
 * 章节剧本包宿主状态机：挂载 / 卸载 / 回滚 / 恢复的唯一口径。
 *
 * 隔离口径（对应规格断言「卸载不影响核心阅读」）：
 * - 活动包挂载表 [active] 与核心阅读容器 [coreReading] 是两个互不共享的可变容器；
 *   卸载只动 [active]，从不读写 [coreReading]。
 * - 卸载只移除目标 id 的场景 / UI / 建筑 / 音频条目，不碰其余活动包。
 *
 * 回滚口径（对应 kill switch「包损坏回滚内置版本」）：
 * - 摘要不符 / 坏 JSON / 缺字段 / 版本不支持，该包不激活；
 * - 登记册存在同 id 内置版本则激活内置并留痕，否则标记 Failed，其余包与阅读不受影响。
 *
 * 纯 JVM：不依赖 Android 类型，单测可直接喂描述符与临时存储。
 */
class ChapterPackHost(
    private val registry: ChapterPackRegistry = ChapterPackRegistry(),
    private val store: ChapterPackStore = InMemoryChapterPackStore(),
    val coreReading: ChapterCoreReadingState = ChapterCoreReadingState(),
) {

    /** 活动包挂载表：键为包 id；该包的场景 / UI / 建筑 / 音频挂载项都挂在本条目下。 */
    private val active = LinkedHashMap<ChapterPackId, ChapterPackDescriptor>()

    /** 失败留痕表：坏包且无内置可回滚的条目；不进活动集。 */
    private val failed = LinkedHashMap<ChapterPackId, FailedEntry>()

    /** 回滚记录：每次坏包回落内置的留痕，按发生顺序追加。 */
    private val rollbacks = mutableListOf<ChapterPackRollback>()

    /** 登记内置兜底包；内置包默认进入活动集，重复登记覆盖同 id 条目。 */
    fun registerBuiltin(descriptor: ChapterPackDescriptor) {
        registry.register(descriptor)
        active[descriptor.id] = descriptor
        failed.remove(descriptor.id)
        persist()
    }

    /**
     * 从清单 JSON 挂载外部包。
     *
     * @param expectedDigest 台账登记的整包摘要；null 表示本路径不做摘要复核
     */
    fun mountJson(json: String?, expectedDigest: String? = null): ChapterPackMountOutcome {
        return when (val parsed = ChapterPackDescriptor.parse(json)) {
            is ChapterPackParseResult.Valid -> mountDescriptor(parsed.descriptor, expectedDigest)
            is ChapterPackParseResult.Invalid -> {
                val reason = mapInvalidReason(parsed.reason)
                val id = parsed.idHint
                if (id == null) {
                    recordFailed(null, reason, parsed.detail)
                    ChapterPackMountOutcome.Failed(reason, parsed.detail)
                } else {
                    failOrRollback(id, reason, parsed.detail)
                }
            }
        }
    }

    /**
     * 直接挂载已构造的描述符；供装配闸已解析过的路径与单测使用。
     * 直构造路径仍过摘要 / 结构 / 版本三道闸，防绕过解析层直填坏包。
     */
    fun mountDescriptor(
        descriptor: ChapterPackDescriptor,
        expectedDigest: String? = null,
    ): ChapterPackMountOutcome {
        if (expectedDigest != null &&
            !descriptor.digest.equals(expectedDigest, ignoreCase = true)
        ) {
            return failOrRollback(
                descriptor.id,
                ChapterPackFailReason.DIGEST_MISMATCH,
                "摘要不符：台账 $expectedDigest，包内 ${descriptor.digest}",
            )
        }
        if (descriptor.title.isBlank() || descriptor.digest.isBlank() || descriptor.assets.isEmpty()) {
            return failOrRollback(
                descriptor.id,
                ChapterPackFailReason.MISSING_FIELD,
                "必需字段缺失",
            )
        }
        if (descriptor.schemaVersion > ChapterPackDescriptor.SUPPORTED_SCHEMA_VERSION) {
            return failOrRollback(
                descriptor.id,
                ChapterPackFailReason.UNSUPPORTED_VERSION,
                "schema 版本 ${descriptor.schemaVersion} 高于支持上限",
            )
        }

        val existing = active[descriptor.id]
        return when {
            existing == null -> {
                active[descriptor.id] = descriptor
                failed.remove(descriptor.id)
                persist()
                ChapterPackMountOutcome.Activated(descriptor)
            }
            existing.version == descriptor.version && existing.digest == descriptor.digest ->
                ChapterPackMountOutcome.AlreadyActive
            else -> {
                // 同 id 新版本：覆盖为新条目，活动集对同一 id 始终只保留一个。
                active[descriptor.id] = descriptor
                failed.remove(descriptor.id)
                persist()
                ChapterPackMountOutcome.Activated(descriptor)
            }
        }
    }

    /**
     * 卸载指定包：只从活动挂载表移除该 id 的场景 / UI / 建筑 / 音频条目。
     *
     * 不碰其余活动包，不碰 [coreReading]；卸载不存在的包安全收口，重复卸载幂等。
     */
    fun unmount(packId: ChapterPackId) {
        if (active.remove(packId) == null) return
        failed.remove(packId)
        persist()
    }

    /** 按字符串 id 卸载的便捷重载。 */
    fun unmount(packId: String) = unmount(ChapterPackId(packId))

    /** 当前活动包列表：按 id 字典序稳定排序，同一查询次序确定可复现。 */
    fun activePacks(): List<ChapterPackDescriptor> =
        active.values.sortedBy { it.id.normalized() }

    /** 活动包 id 列表（持久化口径），按归一化键排序。 */
    fun activeIds(): List<String> = active.keys.map { it.normalized() }.sorted()

    /** 某包是否在活动集。 */
    fun isActive(id: ChapterPackId): Boolean = active.containsKey(id)

    /** 按 id 取失败留痕；无失败返回 null。 */
    fun failedOf(id: ChapterPackId): FailedEntry? = failed[id]

    /** 回滚记录只读副本，按发生顺序。 */
    fun rollbackRecords(): List<ChapterPackRollback> = rollbacks.toList()

    /**
     * 从存储恢复活动集。
     *
     * 存储无记录（返 null）或读取异常：只保留已登记内置；存储条目对不上任何在册包：
     * 不把坏 id 带进活动集。坏数据回落口径为活动集只含内置，不崩不空白。
     */
    fun restore() {
        val stored = runCatching { store.loadActiveIds() }.getOrNull()
        if (stored == null) {
            retainBuiltinsOnly()
            persist()
            return
        }
        val storedIds = stored.mapNotNull {
            it?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() }
        }.toSet()
        active.keys.toList().forEach { id ->
            if (!registry.has(id) && id.normalized() !in storedIds) {
                active.remove(id)
            }
        }
        persist()
    }

    /** 坏包处理：有同 id 内置则回滚激活内置并留痕；无内置则记失败，其余不动。 */
    private fun failOrRollback(
        id: ChapterPackId,
        reason: ChapterPackFailReason,
        detail: String,
    ): ChapterPackMountOutcome {
        val builtin = registry.builtinOf(id)
        return if (builtin != null) {
            active[id] = builtin
            failed.remove(id)
            val record = ChapterPackRollback(id, reason, builtin.version, detail)
            rollbacks.add(record)
            persist()
            ChapterPackMountOutcome.RolledBackToBuiltin(record)
        } else {
            recordFailed(id, reason, detail)
            ChapterPackMountOutcome.Failed(reason, detail)
        }
    }

    /** 记失败条目；不进活动集，不影响其余包。 */
    private fun recordFailed(
        id: ChapterPackId?,
        reason: ChapterPackFailReason,
        detail: String,
    ) {
        if (id != null) {
            active.remove(id)
            failed[id] = FailedEntry(reason, detail)
        }
        persist()
    }

    /** 清掉所有非内置活动包，只留登记册内置。 */
    private fun retainBuiltinsOnly() {
        active.keys.toList().forEach { id ->
            if (!registry.has(id)) active.remove(id)
        }
    }

    /** 持久化当前活动 id；读写异常收口，不向挂载链抛穿透。 */
    private fun persist() {
        runCatching { store.saveActiveIds(activeIds()) }
    }

    /** 解析失败类别映射到挂载失败留痕类别。 */
    private fun mapInvalidReason(reason: ChapterPackInvalidReason): ChapterPackFailReason =
        when (reason) {
            ChapterPackInvalidReason.BAD_JSON -> ChapterPackFailReason.BAD_JSON
            ChapterPackInvalidReason.MISSING_ID,
            ChapterPackInvalidReason.MISSING_TITLE,
            ChapterPackInvalidReason.MISSING_DIGEST,
            ChapterPackInvalidReason.MISSING_ASSETS -> ChapterPackFailReason.MISSING_FIELD
            ChapterPackInvalidReason.UNSUPPORTED_VERSION -> ChapterPackFailReason.UNSUPPORTED_VERSION
        }
}
