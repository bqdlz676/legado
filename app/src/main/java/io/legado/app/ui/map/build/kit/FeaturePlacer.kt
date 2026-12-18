package io.legado.app.ui.map.build.kit

import io.legado.app.core.world.Season
import kotlin.math.abs

/**
 * 确定性特征放置器（纯函数，纯 Long 运算 PRNG，不依赖 java.util.Random）。
 *
 * 规则与模型分离：planner 只读规则对象与模型模板，不回写规则集；同一 chunk 坐标加
 * 种子加季节加规则集，两次放置结果逐元素一致。规则表描述「放什么、放多少、隔多远」，
 * 模型模板描述「长什么样」，二者由本放置器衔接，互不内嵌。
 */
object FeaturePlacer {

    /** 区块网格边长（格）；候选坐标落在 0  until [CHUNK_SIZE]。 */
    private const val CHUNK_SIZE = 16

    /** 内置模型模板：按种类取键，供实例引用。 */
    private val models: Map<FeatureKind, FeatureModel> = mapOf(
        FeatureKind.VEGETATION to FeatureModel("veg_canopy", FeatureKind.VEGETATION, 1.0),
        FeatureKind.LIGHT to FeatureModel("lamp_post", FeatureKind.LIGHT, 0.8),
        FeatureKind.STONE_BRIDGE to FeatureModel("stone_bridge", FeatureKind.STONE_BRIDGE, 1.2),
        FeatureKind.BUILDING_DENSITY to FeatureModel("density_plot", FeatureKind.BUILDING_DENSITY, 1.0),
    )

    /** 按种类取模型模板；表内缺省回落 null，宿主侧走兜底模板。 */
    fun modelFor(kind: FeatureKind): FeatureModel? = models[kind]

    /**
     * 放置入口：给定块坐标、种子、季节与规则集，输出该块特征实例列表。
     * 满足：季节 mask 过滤；每类不超 maxPerChunk；同类间距 ≥ minSpacing；
     * 结果按权重降序、id 升序稳定排序。空规则集 / 空块安全返回空列表。
     */
    fun place(
        chunkX: Int,
        chunkZ: Int,
        seed: Long,
        season: Season,
        rules: FeatureRuleSet,
    ): List<FeatureInstance> {
        val eligible = rules.rules.filter { appliesSeason(it, season) }
        // 规则排序：权重降序，种类 wire 升序；同序再按枚举序兜底，稳定可复算。
        val ordered = eligible.sortedWith(
            compareByDescending<FeatureRule> { it.weight }.thenBy { it.kind.wire },
        )
        val placed = mutableListOf<FeatureInstance>()
        val prng = DeterministicRng(
            seed xor chunkX.toLong() xor (chunkZ.toLong() shl 16) xor season.ordinal.toLong(),
        )
        ordered.forEachIndexed { index, rule ->
            val model = models[rule.kind] ?: FeatureModel(rule.kind.wire, rule.kind, 1.0)
            var count = 0
            var candidateIndex = 0
            val maxCandidates = CHUNK_SIZE * CHUNK_SIZE
            while (count < rule.maxPerChunk && candidateIndex < maxCandidates) {
                val cell = prng.nextCell()
                candidateIndex++
                val tooNear = placed.any {
                    it.kind == rule.kind && manhattan(it.x, it.z, cell.first, cell.second) < rule.minSpacing
                }
                if (tooNear) continue
                val id = "${rule.kind.wire}_${chunkX}_${chunkZ}_${index}_$count"
                placed.add(FeatureInstance(id, rule.kind, model.key, cell.first, cell.second, rule.weight))
                count++
            }
        }
        return placed.sortedWith(
            compareByDescending<FeatureInstance> { it.weight }.thenBy { it.id },
        )
    }

    /** 季节掩码判定：0 位掩码四季通用；否则按季节 ordinal 取位。 */
    private fun appliesSeason(rule: FeatureRule, season: Season): Boolean {
        if (rule.seasonMask == 0) return true
        return (rule.seasonMask shr season.ordinal) and 1 == 1
    }

    /** 曼哈顿距离（格），间距判定依据。 */
    private fun manhattan(x1: Int, z1: Int, x2: Int, z2: Int): Int =
        abs(x1 - x2) + abs(z1 - z2)

    /**
     * 确定性 Long PRNG（splitmix64 口径）：状态纯 Long 位移与混合，不引 java.util.Random。
     * 同种子序列同结果；nextCell 落在区块网格内。
     */
    private class DeterministicRng(seed: Long) {
        private var state: Long = seed

        /** 混合出下一个 Long；状态自增偏移量固定，序列可复算。 */
        fun nextLong(): Long {
            state += 0x9E3779B97F4A7C15L
            var z = state
            z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9L
            z = (z xor (z ushr 27)) * 0x94D049BB133111EBL
            return z xor (z ushr 31)
        }

        /** 取下一个块内格子坐标。 */
        fun nextCell(): Pair<Int, Int> {
            val x = (nextLong() and 0x7fffffffL).toInt() % CHUNK_SIZE
            val z = (nextLong() and 0x7fffffffL).toInt() % CHUNK_SIZE
            return x to z
        }
    }
}
