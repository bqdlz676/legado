package io.legado.app.core.a2.preset2

/**
 * 预设层统计快照。
 *
 * @param merges 合并次数
 * @param inheritedKeys 累计继承保留的键次
 * @param overriddenKeys 累计被覆盖的键次
 * @param migrations 迁移次数
 * @param reachedTarget 迁达目标版本次数
 * @param invalidInputs 非法输入次数（版本非正 / 降级）
 * @param invalidMerges 空预设参与合并的次数
 * @param tagDistribution 三态标记各自条数，键为标记枚举名
 */
data class PresetStatsSnapshot(
    val merges: Int,
    val inheritedKeys: Int,
    val overriddenKeys: Int,
    val migrations: Int,
    val reachedTarget: Int,
    val invalidInputs: Int,
    val invalidMerges: Int,
    val tagDistribution: Map<String, Int>,
) {
    /** 空基线：计数归零，避免下游对空快照拆字段。 */
    companion object {
        val EMPTY = PresetStatsSnapshot(0, 0, 0, 0, 0, 0, 0, emptyMap())
    }
}

/**
 * 预设层统计记录仪；合并、继承 / 覆盖、迁移与非法输入分别留痕。
 *
 * 为什么计数放在记录仪而不是合并 / 迁移件：单件只回答一次操作结果，跨多次调用
 * 的累计属于会话级状态，单列一件避免业务件被统计职责污染。
 */
class PresetStatsRecorder {

    private var merges = 0
    private var inherited = 0
    private var overridden = 0
    private var migrations = 0
    private var reached = 0
    private var invalid = 0
    private var invalidMerges = 0
    private val tagCounts = mutableMapOf<String, Int>()

    /** 记一次合并，连带累计继承与覆盖键次；空预设合并计入无效合并。 */
    fun recordMerge(result: PresetMergeResult) {
        merges++
        inherited += result.inherited.size
        overridden += result.overridden.size
        if (PresetMerger.isEmpty(result.merged)) invalidMerges++
    }

    /** 记一次迁移；按是否达目标分别入账，连带累计三态分布。 */
    fun recordMigration(result: MigrateResult) {
        migrations++
        tagCounts[result.tag.name] = tagCounts.getOrDefault(result.tag.name, 0) + 1
        if (result.tag == EntryTag.INVALID) {
            invalid++
        } else if (result.tag == EntryTag.ASSUMED) {
            reached++
        }
    }

    /** 取当前快照；分布映射复制出去，不暴露可变内部状态。 */
    fun snapshot(): PresetStatsSnapshot = PresetStatsSnapshot(
        merges = merges,
        inheritedKeys = inherited,
        overriddenKeys = overridden,
        migrations = migrations,
        reachedTarget = reached,
        invalidInputs = invalid,
        invalidMerges = invalidMerges,
        tagDistribution = tagCounts.toMap(),
    )

    /** 画像是否为空基线；供接线层判断是否需要清零重记。 */
    fun isEmpty(): Boolean = merges == 0 && migrations == 0 && invalidInputs == 0
}
