package io.legado.app.ui.map.garden.pipeline

/**
 * MAP-BUILD-01 · 特征放置规则（与模型分离，纯 JVM）。
 *
 * 〔口径〕植被 / 灯火 / 石桥 / 建筑密度等特征规则与建筑模型分离：规则只描述「在哪类槽位、放哪类特征、
 * 密度几何」，具体构件样板归 [io.legado.app.ui.map.garden.module.ModuleCatalog]。
 * 规则表可独立增删，不改动生成器内核；确定性生成时按规则槽位抽样。
 */
data class FeatureRule(
    /** 规则键（稳定标识，序列化 / 回链用）。 */
    val key: String,
    /** 可读名。 */
    val label: String,
    /** 适用槽位：water / path / wall / courtyard / entrance。 */
    val slot: String,
    /** 密度档位（0..100），由生成器折算成候选数量。 */
    val density: Int,
) {
    init {
        require(density in 0..100) { "特征密度必须在 0..100" }
    }
}

object FeatureRules {

    /** 内置特征规则表；新增特征只在此追加一行，不动生成器。 */
    val all: List<FeatureRule> = listOf(
        FeatureRule("vegetation", "植被", "courtyard", 60),
        FeatureRule("stone", "山石", "courtyard", 40),
        FeatureRule("bridge", "石桥", "water", 50),
        FeatureRule("lantern", "灯火", "path", 35),
        FeatureRule("tree_row", "植栽列", "wall", 45),
    )

    /** 按槽位取规则；无适配规则返回空表，生成器跳过该槽位特征。 */
    fun forSlot(slot: String): List<FeatureRule> = all.filter { it.slot == slot }
}
