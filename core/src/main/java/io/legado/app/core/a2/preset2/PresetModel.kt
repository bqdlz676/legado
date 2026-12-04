package io.legado.app.core.a2.preset2

/**
 * 预设合并标记三态：供上层按档统计消费，本层不据此改判合并结论。
 *
 * 为什么本地各包自带一份枚举：包间约定互不 import，不能跨包共用标记件；
 * 三态口径与同族裁决件一致，命名对齐便于上层统一聚合。
 */
enum class EntryTag {
    /** 取值沿用既有预设，未做继承或拒收。 */
    ASSUMED,

    /** 缺项由基础预设补齐（继承），取值来源已留痕。 */
    CLAMPED,

    /** 预设结构非法（版本非正、键值缺失），合并收口到空值并留痕。 */
    INVALID,
}

/**
 * 预设配置回执。
 *
 * @param version 预设版本号；用于迁移链定位，非正视为非法
 * @param values 键值配置；值统一以字符串承载，类型解析归上层
 */
data class PresetConfig(
    val version: Int,
    val values: Map<String, String>,
)

/**
 * 合并结果回执。
 *
 * @param merged 合并后的预设；override 同键覆盖 base，base 独有键继承保留
 * @param inherited 仅来自 base、被继承保留的键
 * @param overridden 被 override 覆盖的键
 */
data class PresetMergeResult(
    val merged: PresetConfig,
    val inherited: List<String>,
    val overridden: List<String>,
)

/**
 * 预设合并器：基础预设与定制预设叠加，缺项继承基础值。
 *
 * 为什么按键合并而不是整体替换：定制预设通常只改部分键，整包替换会丢掉基础
 * 预设其余键；逐键补值保留两侧，并把继承 / 覆盖分别留痕供对账。
 */
/**
 * 预设差异回执。
 *
 * @param added override 新增的键
 * @param removed base 有而 override 未带的键（合并时仍继承保留，不删除）
 * @param changed 同键值被覆盖的键
 */
data class PresetDiff(
    val added: List<String>,
    val removed: List<String>,
    val changed: List<String>,
)

object PresetMerger {

    /**
     * 合并 [base] 与 [override]；override 同键胜出，base 独有键进入继承列表。
     * 合并后版本取 override 版本，override 缺版本时沿用 base 版本。
     */
    fun merge(base: PresetConfig, override: PresetConfig): PresetMergeResult {
        val inherited = base.values.keys.filterNot { it in override.values }.sorted()
        val overridden = base.values.keys.filter { it in override.values }.sorted()
        val mergedValues = base.values + override.values
        val mergedVersion = if (override.version > 0) override.version else base.version
        return PresetMergeResult(
            PresetConfig(mergedVersion, mergedValues),
            inherited,
            overridden,
        )
    }

    /** 两预设键值差异：新增 / 缺失 / 覆盖分列，供合并前预览。 */
    fun diff(base: PresetConfig, override: PresetConfig): PresetDiff {
        val added = (override.values.keys - base.values.keys).sorted()
        val removed = (base.values.keys - override.values.keys).sorted()
        val changed = base.values.keys.filter { it in override.values && base.values[it] != override.values[it] }.sorted()
        return PresetDiff(added, removed, changed)
    }

    /** 预设是否为空：版本非正且无任何键值。 */
    fun isEmpty(config: PresetConfig): Boolean =
        config.version <= 0 && config.values.isEmpty()
}
