package io.legado.app.core.settings

/**
 * 设置「版本迁移与默认值回填裁决」纯 JVM 内核件（零平台依赖）。
 *
 * 为什么存在：旧版设置快照升级到目标版本后，老键名怎么映射到新键、弃用键怎么清、
 * 新加的键按老用户习惯给保守默认而不是一律给新用户默认、转换失败怎么留原值待确认、
 * 怎么凭回退快照撤回，是给定快照与映射表后的纯规则判定。本件不读写存储、不读时钟、
 * 不碰网络、不起线程、不持有界面类型；落写 / 回滚由后置接线层执行，本件只出封闭裁决。
 *
 * 与同目录既有件的分工（W22 冲突矩阵见交付报告）：[SettingsSearchIndex] 只做文本检索
 * 与排序；[SettingDependencyResolver] 做四层依赖联动与禁用回落默认；
 * `core/backup/BackupRestoreArbiter` 裁备份包格式版本兼容，均不裁设置键值迁移。
 *
 * 〔裁决口径〕规格切片无「设置项版本迁移 / 键名映射 / 默认值回填」逐字条文（已 grep
 * 切片目录：设置 / 偏好 / 首次启动 / 迁移 / 默认值 / 版本号，仅 切片-03:138 设置页组件
 * 描述、切片-23:40「首次安装全响」为新用户默认示例），下列规则按 C3 兜底：同版本
 * 快照一字不动；老用户缺键只回保守默认，绝不静默吃新用户默认；转换失败不丢原值，进
 * 需确认并保留快照；映射成环 / 一旧键多新键 / 两旧键一新键显式报冲突不替选；非法
 * 版本号、空映射表落不可受理；禁 `null`、禁抛异常、禁静默降级。
 */
object SettingsMigrationArbiter {

    /** 单值长度上限（字符数，按原值计）。兜底 + 理由：任务书点名「值超长 10000 字」；设置值不存在长文输入场景，超限不截断不丢弃，进失败与待确认清单。规格未给上限，故为兜底取值。 */
    const val MAX_VALUE_LENGTH: Int = 10_000

    /** 合法版本号下界：0 与负值不是合法版本（与备份件版本闸同一口径）。 */
    private const val MIN_VALID_VERSION: Int = 1

    /** 声明式值类型；字符串化表示由调用侧给出，本件只按此类型收口。 */
    enum class ValueKind { STRING, BOOLEAN, INTEGER, DECIMAL }

    /** 回填默认值来源：新用户默认（首次安装）/ 老用户保守默认（升级保留旧习惯）。 */
    enum class DefaultSource { NEW_USER_DEFAULT, LEGACY_CONSERVATIVE_DEFAULT }

    /** 被删键原因：弃用 / 声明不兼容 / 转换后越界。 */
    enum class DeletionReason { DEPRECATED, TYPE_INCOMPATIBLE, OUT_OF_RANGE }

    /** 映射表冲突种类：一旧键对多新键 / 两旧键指一新键 / 映射链成环。 */
    enum class ConflictKind { OLD_KEY_MULTI_TARGET, NEW_KEY_MULTI_SOURCE, CHAIN_CYCLE }

    /** 一条键映射规则（不可变纯数据）。 */
    data class MigrationRule(
        val oldKey: String,
        val newKey: String,
        val kind: ValueKind,
        val deprecated: Boolean = false,
        val incompatible: Boolean = false,
        val min: Long? = null,
        val max: Long? = null,
        val note: String = "",
    )

    /** 一条被删键：旧键、原因、一句细节。 */
    data class DeletedEntry(val oldKey: String, val reason: DeletionReason, val detail: String)

    /** 一条回填键：新键、回填值、来源标记。 */
    data class BackfillEntry(val newKey: String, val value: String, val source: DefaultSource)

    /** 一条转换失败：旧键 / 目标新键、保留的原值、失败细节；原值不丢，进待确认。 */
    data class ConversionFailure(
        val oldKey: String,
        val newKey: String,
        val rawValue: String,
        val detail: String,
    )

    /** 一条需用户确认项：键、当前保留值、一句说明。 */
    data class ConfirmItem(val key: String, val currentValue: String, val detail: String)

    /** 一条映射表冲突：种类、涉及键、一句细节。 */
    data class ConflictIssue(val kind: ConflictKind, val keys: List<String>, val detail: String)

    /**
     * 回退快照所需字段：裁决层不写盘，只把撤回原快照必须的字段原样回带。
     * @param originalSnapshot 迁移前完整快照（逐字保留，不改写）。
     * @param removedKeys 本次清出快照的旧键清单。
     * @param unresolvedRetained 转换失败、原值保留待裁决的旧键清单。
     */
    data class RollbackPlan(
        val originalSnapshot: Map<String, String>,
        val oldVersion: Int,
        val targetVersion: Int,
        val removedKeys: List<String>,
        val unresolvedRetained: List<String>,
    )

    /** 裁决产出面：迁移后的键值与各类清单，五态结论共用同一装配。 */
    data class MigrationResult(
        val migrated: Map<String, String>,
        val deleted: List<DeletedEntry>,
        val backfilled: List<BackfillEntry>,
        val failures: List<ConversionFailure>,
        val confirmItems: List<ConfirmItem>,
        val confirmMissing: List<String>,
        val retainedUnknown: List<String>,
        val unresolvedBackfill: List<String>,
        val rollback: RollbackPlan,
    )

    /**
     * 裁决封闭结论：五态互斥，禁 `null` 兜底。
     * [NoMigrationRequired] 同版本一字不动；[Migrated] 全部落位无待确认；
     * [PartialMigration] 部分项失败保留原值；[NeedsConfirmation] 存在阻塞性待拍板项；
     * [NotAcceptable] 版本非法 / 越界、映射表为空或存在冲突，不受理迁移。
     */
    sealed interface MigrationVerdict {
        val result: MigrationResult
        val reversible: Boolean
        val notes: List<String>

        data class NoMigrationRequired(
            override val result: MigrationResult,
            override val reversible: Boolean,
            override val notes: List<String>,
        ) : MigrationVerdict

        data class Migrated(
            override val result: MigrationResult,
            override val reversible: Boolean,
            override val notes: List<String>,
        ) : MigrationVerdict

        data class PartialMigration(
            override val result: MigrationResult,
            override val reversible: Boolean,
            override val notes: List<String>,
        ) : MigrationVerdict

        data class NeedsConfirmation(
            override val result: MigrationResult,
            override val reversible: Boolean,
            override val notes: List<String>,
        ) : MigrationVerdict

        data class NotAcceptable(
            override val result: MigrationResult,
            override val reversible: Boolean,
            override val notes: List<String>,
            /** 映射表冲突清单；非冲突类不可受理时为空表。 */
            val conflicts: List<ConflictIssue>,
        ) : MigrationVerdict
    }

    /**
     * 裁决主入口：旧快照 + 版本区间 + 映射表 + 两张默认表 + 确认键集合 → 封闭结论。
     * 判定顺序：版本合法性闸 → 同版本闸 → 空映射表闸 → 映射冲突闸 → 逐规则迁移 →
     * 未知键保留 → 确认键核对 → 保守 / 新用户默认回填 → 结论收口。纯函数：同输入两次
     * 结论一致，不抛运行时异常。
     * @param snapshot 旧设置快照（键 → 字符串化值）；空表视为首次安装。
     * @param oldVersion 迁移前版本号；≤0 非法。
     * @param targetVersion 目标版本号；≤0 非法，低于 [oldVersion] 拒绝回退迁移。
     * @param rules 键映射表；空表不可受理。
     * @param newUserDefaults 新用户默认值表（激进档位，仅首次安装取用）。
     * @param legacyDefaults 老用户保守默认值表（升级用户缺键只从此表取）。
     * @param confirmKeys 需用户确认的键集合；不在快照中只留痕不命中。
     */
    fun arbitrate(
        snapshot: Map<String, String>,
        oldVersion: Int,
        targetVersion: Int,
        rules: List<MigrationRule>,
        newUserDefaults: Map<String, String>,
        legacyDefaults: Map<String, String>,
        confirmKeys: Set<String>,
    ): MigrationVerdict {
        val emptyRollback = RollbackPlan(snapshot, oldVersion, targetVersion, emptyList(), emptyList())

        // ① 版本合法性：0 / 负值不是合法版本；目标版本同样必须为正。
        if (oldVersion < MIN_VALID_VERSION || targetVersion < MIN_VALID_VERSION) {
            return notAcceptable(emptyRollback, emptyList(),
                listOf("版本号非法：旧 v$oldVersion / 目标 v$targetVersion，必须为正整数"))
        }

        // ② 旧版本高于目标版本：拒绝按回退路径迁移，不试读。
        if (oldVersion > targetVersion) {
            return notAcceptable(emptyRollback, emptyList(),
                listOf("旧版本 v$oldVersion 高于目标 v$targetVersion，拒绝回退迁移"))
        }

        // ③ 同版本：快照一字不动，不做映射、不回填。
        if (oldVersion == targetVersion) {
            val result = MigrationResult(
                migrated = snapshot, deleted = emptyList(), backfilled = emptyList(),
                failures = emptyList(), confirmItems = emptyList(),
                confirmMissing = confirmKeys.filter { it !in snapshot },
                retainedUnknown = emptyList(), unresolvedBackfill = emptyList(),
                rollback = emptyRollback,
            )
            return MigrationVerdict.NoMigrationRequired(
                result, reversible = true,
                notes = listOf("旧版本与目标版本同为 v$targetVersion，快照不改动"),
            )
        }

        // ④ 空映射表：没有可执行的迁移规则，无法判定键名去向，不可受理。
        if (rules.isEmpty()) {
            return notAcceptable(emptyRollback, emptyList(), listOf("映射表为空，无法判定旧键去向，不可受理"))
        }

        // ⑤ 映射冲突闸：成环 / 一旧键多新键 / 两旧键一新键，显式报冲突不替选。
        val conflicts = detectConflicts(rules)
        if (conflicts.isNotEmpty()) {
            return notAcceptable(emptyRollback, conflicts,
                conflicts.map { "${it.kind.name}：${it.detail}" })
        }

        val isFreshInstall = snapshot.isEmpty()
        val migrated = LinkedHashMap<String, String>()
        val deleted = mutableListOf<DeletedEntry>()
        val backfilled = mutableListOf<BackfillEntry>()
        val failures = mutableListOf<ConversionFailure>()
        val confirmItems = mutableListOf<ConfirmItem>()
        val retainedUnknown = mutableListOf<String>()
        val unresolvedBackfill = mutableListOf<String>()
        val removedKeys = mutableListOf<String>()
        val unresolvedRetained = mutableListOf<String>()
        val notes = mutableListOf<String>()

        val rulesByOld = rules.associateBy { it.oldKey }

        // ⑥ 逐规则迁移：弃用 / 不兼容先清；再按类型转换；失败留原值，越界清出并待确认。
        rules.forEach { rule ->
            val raw = snapshot[rule.oldKey] ?: return@forEach
            when {
                rule.deprecated -> {
                    deleted += DeletedEntry(rule.oldKey, DeletionReason.DEPRECATED,
                        "旧键已弃用：${rule.note.ifBlank { "目标版本不再保留该键" }}")
                    removedKeys += rule.oldKey
                }
                rule.incompatible -> {
                    deleted += DeletedEntry(rule.oldKey, DeletionReason.TYPE_INCOMPATIBLE,
                        "跨版本结构不兼容：${rule.note.ifBlank { "无安全转换通路" }}")
                    removedKeys += rule.oldKey
                }
                else -> when (val outcome = convertValue(rule, raw)) {
                    is Conversion.Ok -> migrated[rule.newKey] = outcome.value
                    is Conversion.OutOfRange -> {
                        deleted += DeletedEntry(rule.oldKey, DeletionReason.OUT_OF_RANGE, outcome.detail)
                        removedKeys += rule.oldKey
                        confirmItems += ConfirmItem(rule.newKey, raw, "值越界，待用户重新设定")
                    }
                    is Conversion.Fail -> {
                        failures += ConversionFailure(rule.oldKey, rule.newKey, raw, outcome.detail)
                        unresolvedRetained += rule.oldKey
                    }
                }
            }
        }

        // ⑦ 未知键：映射表未认领，按原值保留进迁移快照，不静默剔除。
        snapshot.forEach { (key, value) ->
            if (key !in rulesByOld) {
                migrated[key] = value
                retainedUnknown += key
            }
        }

        // ⑧ 确认键核对：命中快照进待确认；不在快照只留痕。
        val confirmMissing = confirmKeys.filter { it !in snapshot }
        confirmKeys.forEach { key ->
            snapshot[key]?.let { current ->
                confirmItems += ConfirmItem(key, current, "迁移前需用户确认保留与否")
            }
        }

        // ⑨ 回填：候选域只取两张默认表声明的键；新用户取新用户默认表，老用户只取保守
        // 默认表，缺表键不静默落另一张表。规则新键未进任何默认表即保持不回填，不记缺项。
        val candidateKeys = newUserDefaults.keys + legacyDefaults.keys
        candidateKeys.distinct().forEach { candidate ->
            if (candidate in migrated) return@forEach
            val table = if (isFreshInstall) newUserDefaults else legacyDefaults
            val source = if (isFreshInstall) {
                DefaultSource.NEW_USER_DEFAULT
            } else {
                DefaultSource.LEGACY_CONSERVATIVE_DEFAULT
            }
            val backfillValue = table[candidate]
            if (backfillValue != null) {
                backfilled.add(BackfillEntry(candidate, backfillValue, source))
            } else {
                unresolvedBackfill.add(candidate)
            }
        }

        notes += if (isFreshInstall) "首次安装快照：缺键取新用户默认值"
        else "升级用户快照：缺键只回老用户保守默认，不套用新用户默认"
        if (retainedUnknown.isNotEmpty()) notes += "未映射未知键按原值保留：$retainedUnknown"
        if (unresolvedBackfill.isNotEmpty()) notes += "缺可回填默认值的键：$unresolvedBackfill"

        val result = MigrationResult(
            migrated = migrated, deleted = deleted, backfilled = backfilled,
            failures = failures, confirmItems = confirmItems, confirmMissing = confirmMissing,
            retainedUnknown = retainedUnknown, unresolvedBackfill = unresolvedBackfill,
            rollback = RollbackPlan(snapshot, oldVersion, targetVersion, removedKeys, unresolvedRetained),
        )

        // ⑩ 结论收口：阻塞待确认优先于部分迁移；无失败无待确认才是已迁移。
        val blocking = confirmItems.isNotEmpty() || unresolvedBackfill.isNotEmpty()
        return when {
            blocking -> MigrationVerdict.NeedsConfirmation(result, reversible = true, notes)
            failures.isNotEmpty() -> MigrationVerdict.PartialMigration(result, reversible = true, notes)
            else -> MigrationVerdict.Migrated(result, reversible = true, notes)
        }
    }

    /** 映射冲突检测：一旧键多新键、两旧键一新键、映射链成环，逐条出冲突清单。 */
    private fun detectConflicts(rules: List<MigrationRule>): List<ConflictIssue> {
        val issues = mutableListOf<ConflictIssue>()

        rules.groupBy { it.oldKey }.forEach { (oldKey, group) ->
            val targets = group.map { it.newKey }.distinct()
            if (targets.size > 1) {
                issues += ConflictIssue(ConflictKind.OLD_KEY_MULTI_TARGET, listOf(oldKey) + targets,
                    "旧键 $oldKey 同时映射到多个新键 $targets，必须显式拆分规则")
            }
        }

        rules.groupBy { it.newKey }.forEach { (newKey, group) ->
            val sources = group.map { it.oldKey }.distinct()
            if (sources.size > 1) {
                issues += ConflictIssue(ConflictKind.NEW_KEY_MULTI_SOURCE, sources + newKey,
                    "新键 $newKey 被旧键 $sources 同时指向，取值歧义不替选")
            }
        }

        issues += detectCycles(rules)
        return issues
    }

    /** 映射链成环检测：沿 oldKey → newKey 步进，回访链内节点即记一环。 */
    private fun detectCycles(rules: List<MigrationRule>): List<ConflictIssue> {
        val byOld = rules.associate { it.oldKey to it.newKey }
        val issues = mutableListOf<ConflictIssue>()
        val visited = mutableSetOf<String>()

        rules.forEach { start ->
            if (start.oldKey in visited) return@forEach
            val path = mutableListOf<String>()
            var current = start.oldKey
            while (true) {
                if (current in path) {
                    val cycle = path.drop(path.indexOf(current)) + current
                    issues += ConflictIssue(ConflictKind.CHAIN_CYCLE, cycle,
                        "映射链成环：${cycle.joinToString(" → ")}，无法定迁移次序")
                    break
                }
                if (current in visited) break
                path += current
                current = byOld[current] ?: break
            }
            visited += path
        }
        return issues
    }

    /** 单值转换结果封闭族：成功 / 失败 / 越界；失败与越界都不丢弃原值。 */
    private sealed interface Conversion {
        data class Ok(val value: String) : Conversion
        data class Fail(val detail: String) : Conversion
        data class OutOfRange(val detail: String) : Conversion
    }

    /** 按规则类型收口一个字符串化值；空串对非字符串类型判失败，超长判失败。 */
    private fun convertValue(rule: MigrationRule, raw: String): Conversion {
        if (raw.length > MAX_VALUE_LENGTH) {
            return Conversion.Fail("值超长 ${raw.length} 字，超过上限 $MAX_VALUE_LENGTH")
        }
        return when (rule.kind) {
            ValueKind.STRING -> Conversion.Ok(raw)
            ValueKind.BOOLEAN -> when (raw.lowercase()) {
                "true", "1" -> Conversion.Ok("true")
                "false", "0" -> Conversion.Ok("false")
                else -> Conversion.Fail("\"$raw\" 不是合法布尔值（true / false）")
            }
            ValueKind.INTEGER -> {
                val number = raw.toLongOrNull()
                    ?: return Conversion.Fail("\"$raw\" 不是合法整数")
                val below = rule.min != null && number < rule.min!!
                val above = rule.max != null && number > rule.max!!
                when {
                    below || above -> Conversion.OutOfRange(
                        "整数 $number 越界" +
                            (rule.min?.let { " ≥$it" } ?: "") +
                            (rule.max?.let { " ≤$it" } ?: ""),
                    )
                    else -> Conversion.Ok(number.toString())
                }
            }
            ValueKind.DECIMAL -> {
                val number = raw.toDoubleOrNull() ?: return Conversion.Fail("\"$raw\" 不是合法数值")
                Conversion.Ok(number.toString())
            }
        }
    }

    /** 不可受理结论装配：迁移面全空，回带原快照与冲突清单。 */
    private fun notAcceptable(
        rollback: RollbackPlan,
        conflicts: List<ConflictIssue>,
        notes: List<String>,
    ): MigrationVerdict.NotAcceptable {
        val emptyResult = MigrationResult(
            migrated = emptyMap(), deleted = emptyList(), backfilled = emptyList(),
            failures = emptyList(), confirmItems = emptyList(), confirmMissing = emptyList(),
            retainedUnknown = emptyList(), unresolvedBackfill = emptyList(), rollback = rollback,
        )
        return MigrationVerdict.NotAcceptable(emptyResult, reversible = false, notes, conflicts)
    }
}
