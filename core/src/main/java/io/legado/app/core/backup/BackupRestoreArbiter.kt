package io.legado.app.core.backup

/**
 * 备份「恢复前校验与版本兼容裁决」纯 JVM 内核件（零平台依赖）。
 *
 * 为什么归 core：旧版备份包拿回后，格式版本低了怎么逐级升、缺字段怎么补、校验和对不上
 * 是拒绝还是部分恢复、丢一片影响哪些类别，是给定元信息后的纯规则判定；本件不读文件 /
 * 网络 / 系统时钟（当前时刻由调用方经 nowMillis 注入）、不起线程、不持有界面类型，
 * 不解包、不写库、不删文件。解包 / 落表 / 覆盖归后置接线层，本件只出封闭裁决结论。
 * 切段与片校验值计算归 [BackupSegmenter]，本件只消费分片元信息与校验状态。
 *
 * 〔裁决口径〕规格切片无「备份包版本兼容 / 恢复等级 / 迁移链」逐字条文（已 grep 切片目录
 * 备份 / 恢复 / 同步 / 迁移 / 兼容 / 校验和 / 快照 / 加密，仅 落文-原文-03 列了进度 /
 * 批注 / 书签同步内容），下列规则按 C3 兜底，理由写在常量与字段 KDoc：
 * 版本高于上限一律拒绝不许试读；低于下限先迁移，迁移链逐版递进不跳版；校验失败片不静默
 * 跳过，逐片计入影响范围；核心类别（书库 / 进度）受损不可部分恢复；加密包未给档位数据
 * 不足；覆盖现有数据的路径必须先本地快照 + 用户确认；残缺输入落封闭 [RestoreVerdict]，
 * 禁 `null`、禁抛异常、禁静默降级。
 */
object BackupRestoreArbiter {

    /** 分片校验状态：已到齐 / 缺失 / 校验失败。 */
    enum class SegmentState { PRESENT, MISSING, CHECKSUM_FAILED }

    /** 备份数据类别，与 [BackupSegmenter.BackupEntryKind] 口径对齐。 */
    enum class BackupDataKind {
        Book,
        Chapter,
        Bookmark,
        Annotation,
        Progress,
    }

    /** 加密档位；未加密包档位应为 [EncryptionTier.NONE]。 */
    enum class EncryptionTier { NONE, STANDARD, STRONG }

    /** 恢复等级：直读 / 迁移后读 / 部分恢复 / 拒绝。 */
    enum class RestoreGrade { DIRECT_READ, MIGRATED_READ, PARTIAL_RESTORE, REJECTED }

    /** 核心类别：书库 Book 与进度 Progress；这两类受损时不允许部分恢复兜底（任务书口径）。 */
    val CORE_KINDS: Set<BackupDataKind> = setOf(BackupDataKind.Book, BackupDataKind.Progress)

    /** 版本号下界：格式版本 ≤0 视为非法（0 不是合法版本号，负值无意义）。 */
    private const val MIN_VALID_FORMAT_VERSION: Int = 1

    /**
     * 分片元信息（不可变纯数据；裁决函数只读它）。
     * @param segmentNo 片号，1 起始；≤0 或重复落 [RestoreVerdict.NotAcceptable]。
     * @param byteSize 片字节量；负值落不可受理；0 字节片记零字节缺口留痕。
     * @param checksum 片校验值（来自切段阶段）；本件只比对状态，不重算哈希。
     * @param state 逐片校验状态，见 [SegmentState]。
     * @param kinds 该片承载的数据类别；空表表示类别未知，缺口仍按片号列出。
     */
    data class BackupSegmentMeta(
        val segmentNo: Int,
        val byteSize: Long,
        val checksum: String,
        val state: SegmentState,
        val kinds: List<BackupDataKind> = emptyList(),
    )

    /**
     * 备份包元信息（不可变纯数据）。
     * @param formatVersion 包格式版本号；≤0 非法，高于上限拒绝，低于下限走迁移链。
     * @param appVersion 导出端 App 版本串；本件不解析语义版本，仅回写留痕。
     * @param segments 分片清单；空表落数据不足。
     * @param generatedAtMillis 包生成时间毫秒；晚于注入的当前时刻记未来时间存疑。
     * @param encrypted 是否加密。
     * @param encryptionTier 加密档位；加密包为 `null` 落数据不足。
     */
    data class BackupPackageMeta(
        val formatVersion: Int,
        val appVersion: String,
        val segments: List<BackupSegmentMeta>,
        val generatedAtMillis: Long,
        val encrypted: Boolean,
        val encryptionTier: EncryptionTier?,
    )

    /** 当前版本能力区间：最低 / 最高可直读格式版本。 */
    data class VersionBounds(val minSupported: Int, val maxSupported: Int)

    /**
     * 迁移步骤（有序；每步只跨一个版本号，不跳版）。
     * @param fromVersion 迁移前格式版本。
     * @param toVersion 迁移后格式版本（= fromVersion + 1）。
     * @param fieldName 本步改动的字段 / 结构标识。
     * @param reversible 是否可逆；结构升级按不可逆兜底（旧端无法回读新结构）。
     * @param description 本步动作一句话，可直接展示核对。
     */
    data class MigrationStep(
        val fromVersion: Int,
        val toVersion: Int,
        val fieldName: String,
        val reversible: Boolean,
        val description: String,
    )

    /**
     * 缺失 / 受损片影响范围。
     * @param missingSegmentNos 缺失片号，升序。
     * @param failedSegmentNos 校验失败片号，升序。
     * @param zeroByteSegmentNos 零字节片号，升序。
     * @param incompleteKinds 受损类别并集，按枚举顺序去重；类别未知时为空表。
     * @param coreIntact 核心类别（书库 / 进度）是否完好；false 时不允许部分恢复。
     */
    data class RestoreScope(
        val missingSegmentNos: List<Int>,
        val failedSegmentNos: List<Int>,
        val zeroByteSegmentNos: List<Int>,
        val incompleteKinds: List<BackupDataKind>,
        val coreIntact: Boolean,
    ) {
        /** 是否存在任何缺口（缺失 / 失败 / 零字节）。 */
        val hasAnyGap: Boolean
            get() = missingSegmentNos.isNotEmpty() || failedSegmentNos.isNotEmpty() ||
                zeroByteSegmentNos.isNotEmpty()
    }

    /**
     * 裁决封闭结论：五态互斥，禁 `null` 兜底。
     *
     * - [Recoverable]：包可恢复，且本地无待覆盖数据。
     * - [NeedsConfirmation]：包本身可恢复，但会覆盖现有本地数据（或迁移不可逆），待确认 + 快照。
     * - [Unrecoverable]：核心类别受损或结构上无法读回；本件不执行任何丢弃性动作。
     * - [InsufficientData]：清单为空 / 加密档位未知 / 时间存疑等，信息不够下结论。
     * - [NotAcceptable]：版本越界 / 区间为空 / 片号非法重复 / 体积非法等，包本身不被受理。
     */
    sealed interface RestoreVerdict {
        val grade: RestoreGrade
        val scope: RestoreScope
        val migrationSteps: List<MigrationStep>
        val requireSnapshot: Boolean
        val requireUserConfirmation: Boolean
        val notes: List<String>

        data class Recoverable(
            override val grade: RestoreGrade,
            override val scope: RestoreScope,
            override val migrationSteps: List<MigrationStep>,
            override val requireSnapshot: Boolean,
            override val requireUserConfirmation: Boolean,
            override val notes: List<String>,
        ) : RestoreVerdict

        data class NeedsConfirmation(
            override val grade: RestoreGrade,
            override val scope: RestoreScope,
            override val migrationSteps: List<MigrationStep>,
            override val requireSnapshot: Boolean,
            override val requireUserConfirmation: Boolean,
            override val notes: List<String>,
        ) : RestoreVerdict

        data class Unrecoverable(
            override val grade: RestoreGrade,
            override val scope: RestoreScope,
            override val migrationSteps: List<MigrationStep>,
            override val requireSnapshot: Boolean,
            override val requireUserConfirmation: Boolean,
            override val notes: List<String>,
        ) : RestoreVerdict

        data class InsufficientData(
            override val grade: RestoreGrade,
            override val scope: RestoreScope,
            override val migrationSteps: List<MigrationStep>,
            override val requireSnapshot: Boolean,
            override val requireUserConfirmation: Boolean,
            override val notes: List<String>,
        ) : RestoreVerdict

        data class NotAcceptable(
            override val grade: RestoreGrade,
            override val scope: RestoreScope,
            override val migrationSteps: List<MigrationStep>,
            override val requireSnapshot: Boolean,
            override val requireUserConfirmation: Boolean,
            override val notes: List<String>,
        ) : RestoreVerdict
    }

    /**
     * 裁决主入口：备份包元信息 + 当前版本能力 → 恢复等级 + 迁移链 + 缺口范围 + 快照 / 确认要求。
     *
     * 判定顺序（先结构后内容，任一闸命中即落对应 sealed 分支，不混报、不降级）：
     * 版本区间闸 → 版本号合法性闸 → 版本越界闸 → 片号重复 / 非法闸 → 体积非法闸 →
     * 空清单闸 → 加密档位闸 → 未来时间闸 → 缺口归类 → 版本迁移链 → 等级与快照 / 确认。
     * 本函数纯：不读时钟（时刻由 nowMillis 注入）、不抛运行时异常；同输入两次结论一致。
     * @param meta 备份包元信息。
     * @param bounds 当前支持的格式版本区间。
     * @param hasExistingLocalData 本地是否已有待覆盖数据；true 时恢复路径必须快照 + 确认。
     * @param nowMillis 注入的当前时刻毫秒；用于未来时间存疑判定，本件不自行取时钟。
     */
    fun arbitrate(
        meta: BackupPackageMeta,
        bounds: VersionBounds,
        hasExistingLocalData: Boolean,
        nowMillis: Long,
    ): RestoreVerdict {
        val empty = emptyScope()

        // ① 版本区间为空：min > max，能力口径自相矛盾，无法判定兼容。
        if (bounds.minSupported > bounds.maxSupported) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf(
                    "版本区间为空：最低支持 v${bounds.minSupported} 高于最高支持 v${bounds.maxSupported}",
                ),
            )
        }

        // ② 版本号非法：0 / 负值不是合法格式版本。
        if (meta.formatVersion < MIN_VALID_FORMAT_VERSION) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("格式版本号非法：v${meta.formatVersion}，必须为正整数"),
            )
        }

        // ③ 版本高于上限：一律拒绝，不许试读。
        if (meta.formatVersion > bounds.maxSupported) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf(
                    "包格式版本 v${meta.formatVersion} 高于当前支持上限 v${bounds.maxSupported}，拒绝试读",
                ),
            )
        }

        // ④ 片号非法（≤0）与同片重复出现。
        val segmentNos = meta.segments.map { it.segmentNo }
        val invalidNos = segmentNos.filter { it <= 0 }.sorted()
        if (invalidNos.isNotEmpty()) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("片号非法：${invalidNos}，片号必须为正整数"),
            )
        }
        val duplicates = segmentNos
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("同一片重复出现：${duplicates}，分片清单不允许重复片号"),
            )
        }

        // ⑤ 体积非法：字节量为负不是合法体积，不按 0 静默兜底。
        val negativeSize = meta.segments.filter { it.byteSize < 0 }.map { it.segmentNo }.sorted()
        if (negativeSize.isNotEmpty()) {
            return RestoreVerdict.NotAcceptable(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("分片字节量为负：片 ${negativeSize}，体积不能为负"),
            )
        }

        // ⑥ 空分片清单：无数据可恢复。
        if (meta.segments.isEmpty()) {
            return RestoreVerdict.InsufficientData(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("分片清单为空，无数据可恢复"),
            )
        }

        // ⑦ 加密包未给档位：视为数据不足，不猜档位。
        if (meta.encrypted && meta.encryptionTier == null) {
            return RestoreVerdict.InsufficientData(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("加密包未给加密档位，无法判定解密口径，数据不足"),
            )
        }

        // ⑧ 未来时间：生成时间晚于注入的当前时刻，时钟口径存疑。
        if (meta.generatedAtMillis > nowMillis) {
            return RestoreVerdict.InsufficientData(
                grade = RestoreGrade.REJECTED,
                scope = empty,
                migrationSteps = emptyList(),
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = listOf("生成时间在未来：${meta.generatedAtMillis} > 当前 $nowMillis，时间口径存疑"),
            )
        }

        // 缺口归类：缺失 / 校验失败 / 零字节片与受损类别。
        val scope = classifyScope(meta.segments)

        // 迁移链：低于最低支持版本时逐版递进，不跳版。
        val steps = migrationChain(meta.formatVersion, bounds.minSupported)

        val notes = mutableListOf<String>()
        notes += "导出端 App 版本：${meta.appVersion.ifBlank { "未知" }}"
        if (meta.encrypted) {
            notes += "加密包，档位 ${meta.encryptionTier?.name ?: "未知"}"
        }
        if (meta.formatVersion < bounds.minSupported) {
            notes += "包格式版本 v${meta.formatVersion} 低于最低支持 v${bounds.minSupported}，" +
                "需逐级迁移 ${steps.size} 步后读取"
        }
        if (scope.missingSegmentNos.isNotEmpty()) {
            notes += "缺失片：${scope.missingSegmentNos}"
        }
        if (scope.failedSegmentNos.isNotEmpty()) {
            notes += "校验失败片：${scope.failedSegmentNos}（不计入静默跳过）"
        }
        if (scope.zeroByteSegmentNos.isNotEmpty()) {
            notes += "零字节片：${scope.zeroByteSegmentNos}（无可读载荷，接线层按缺口处理）"
        }

        // 等级裁决：核心受损不可恢复 → 有缺口部分恢复 → 低版本迁移后读 → 直读。
        val grade = when {
            !scope.coreIntact -> RestoreGrade.REJECTED
            scope.hasAnyGap -> RestoreGrade.PARTIAL_RESTORE
            meta.formatVersion < bounds.minSupported -> RestoreGrade.MIGRATED_READ
            else -> RestoreGrade.DIRECT_READ
        }

        // 快照与确认：覆盖现有数据必须快照 + 用户确认；迁移链不可逆，同样先做快照。
        val requireSnapshot = hasExistingLocalData || steps.isNotEmpty()
        val requireConfirmation = hasExistingLocalData

        if (grade == RestoreGrade.REJECTED) {
            notes += "核心类别（书库 / 进度）受损或类别未知，不可部分恢复"
            return RestoreVerdict.Unrecoverable(
                grade = grade,
                scope = scope,
                migrationSteps = steps,
                requireSnapshot = false,
                requireUserConfirmation = false,
                notes = notes,
            )
        }

        if (hasExistingLocalData) {
            notes += "本地已有数据，恢复将覆盖现有内容，须先快照并经用户确认"
            return RestoreVerdict.NeedsConfirmation(
                grade = grade,
                scope = scope,
                migrationSteps = steps,
                requireSnapshot = true,
                requireUserConfirmation = true,
                notes = notes,
            )
        }

        return RestoreVerdict.Recoverable(
            grade = grade,
            scope = scope,
            migrationSteps = steps,
            requireSnapshot = requireSnapshot,
            requireUserConfirmation = requireConfirmation,
            notes = notes,
        )
    }

    /** 归类缺口：缺失 / 失败 / 零字节片号与受损类别并集；类别未知按核心不可证完好收口。 */
    private fun classifyScope(segments: List<BackupSegmentMeta>): RestoreScope {
        val missing = segments
            .filter { it.state == SegmentState.MISSING }
            .map { it.segmentNo }
            .sorted()
        val failed = segments
            .filter { it.state == SegmentState.CHECKSUM_FAILED }
            .map { it.segmentNo }
            .sorted()
        val zeroByte = segments
            .filter { it.byteSize == 0L }
            .map { it.segmentNo }
            .sorted()
        val affected = segments.filter {
            it.state == SegmentState.MISSING || it.state == SegmentState.CHECKSUM_FAILED
        }
        val kinds = affected.flatMap { it.kinds }.distinct().sortedBy { it.ordinal }
        // 失败 / 缺失片类别未知时，不能证明核心完好，按收口不可部分恢复处理。
        val unknownKindGap = affected.any { it.kinds.isEmpty() }
        val coreIntact = !unknownKindGap && kinds.none { it in CORE_KINDS }
        return RestoreScope(
            missingSegmentNos = missing,
            failedSegmentNos = failed,
            zeroByteSegmentNos = zeroByte,
            incompleteKinds = kinds,
            coreIntact = coreIntact,
        )
    }

    /** 迁移链：从 fromVersion 逐版升到 minSupported，每步 +1，不跳版；版本已达下限返回空链。 */
    private fun migrationChain(fromVersion: Int, minSupported: Int): List<MigrationStep> {
        if (fromVersion >= minSupported) return emptyList()
        val chain = mutableListOf<MigrationStep>()
        var current = fromVersion
        while (current < minSupported) {
            val next = current + 1
            chain += MigrationStep(
                fromVersion = current,
                toVersion = next,
                fieldName = "schema",
                reversible = false,
                description = "格式结构 v$current → v$next：补齐旧版缺省字段并按新口径重排",
            )
            current = next
        }
        return chain
    }

    /** 空范围：非法 / 不足分支共用的零缺口留痕对象。 */
    private fun emptyScope(): RestoreScope = RestoreScope(
        missingSegmentNos = emptyList(),
        failedSegmentNos = emptyList(),
        zeroByteSegmentNos = emptyList(),
        incompleteKinds = emptyList(),
        coreIntact = true,
    )
}
