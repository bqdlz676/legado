package io.legado.app.ui.map.build

import io.legado.app.core.world.Season
import io.legado.app.ui.map.build.kit.FeatureRuleSet

/**
 * 单阶段纯函数条目：读上一阶段产物（首阶段为 null）、区块坐标与区块专属 RNG，产出本阶段产物。
 *
 * 纯函数口径：条目内部不读时钟、不读全局可变状态，只经 RNG 与入参派生结果，保证可复现。
 */
typealias StageEntry = (previous: StageArtifact?, coord: ChunkCoord, rng: DeterministicRng) -> StageArtifact

/**
 * 确定性场景生成流水线：地形 → 群系 → 特征与结构 → 天空光照 → 标记与交互物。
 *
 * 隔离口径：单区块抛错或产物不合法时，该块标记 [ChunkState.Failed] 并隔离，其余块照常生成；
 * 全程无 Ok 块时 kill switch 返回 [SceneResult.PrebakedFallback]，不落空白、不穿透崩溃。
 */
class SceneGenPipeline(
    entries: List<StageEntry>? = null,
    private val chunkFault: (ChunkCoord) -> Boolean = { false },
    private val season: Season = Season.SPRING,
    private val rules: FeatureRuleSet = FeatureRuleSet.defaults(),
) {

    /** 默认条目表：未注入条目时，特征与结构阶段接入 [FeatureBuildingStage]，其余阶段纯 RNG 派生。 */
    private val entries: List<StageEntry> = entries ?: defaultEntries(season, rules)

    /**
     * 按种子与区块范围生成。
     *
     * @param seed 主种子；同种子同坐标必须复现同一摘要。
     * @param chunkRange 待生成区块；空范围返回空 Generated 结果（空范围安全）。
     */
    fun generate(seed: Long, chunkRange: List<ChunkCoord>): SceneResult {
        if (chunkRange.isEmpty()) return SceneResult.Generated(emptyList())

        val artifacts = chunkRange.map { coord -> generateChunk(seed, coord) }
        val okCount = artifacts.count { it.state == ChunkState.Ok }
        return if (okCount == 0) {
            SceneResult.PrebakedFallback
        } else {
            SceneResult.Generated(artifacts)
        }
    }

    /** 生成单区块：阶段顺序固定；任何异常都收口为 Failed 块，不外抛。 */
    private fun generateChunk(seed: Long, coord: ChunkCoord): ChunkArtifact {
        val subSeed = DeterministicRng.derive(seed, coord)
        val rng = DeterministicRng(subSeed)
        val stages = mutableListOf<StageArtifact>()
        var previous: StageArtifact? = null

        return try {
            if (chunkFault(coord)) throw IllegalStateException("注入故障：$coord")
            Stage.ORDER.forEachIndexed { index, stage ->
                val entry = entries.getOrNull(index)
                    ?: throw IllegalStateException("缺阶段条目：${stage.id}")
                val artifact = entry(previous, coord, rng)
                validateArtifact(stage, artifact)
                stages.add(artifact)
                previous = artifact
            }
            ChunkArtifact(coord, subSeed, stages, ChunkState.Ok)
        } catch (t: Throwable) {
            ChunkArtifact(
                coord = coord,
                seed = subSeed,
                stages = stages,
                state = ChunkState.Failed,
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    /** 产物合法性校验：阶段名必须对齐、令牌表不可为空；不合法即按隔离处理。 */
    private fun validateArtifact(expected: Stage, artifact: StageArtifact) {
        if (artifact.stage != expected) {
            throw IllegalArgumentException("阶段产物错位：期望 ${expected.id}，实际 ${artifact.stage.id}")
        }
        if (artifact.tokens.isEmpty()) {
            throw IllegalArgumentException("阶段产物令牌为空：${expected.id}")
        }
    }

    companion object {

        /**
         * 默认五阶段条目：特征与结构接入 [FeatureBuildingStage]（真实放置器 + 组件库 + 季节变体），
         * 其余阶段维持纯 RNG 派生；季节与规则集可由装配层注入。
         */
        fun defaultEntries(season: Season, rules: FeatureRuleSet): List<StageEntry> =
            Stage.ORDER.map { stage ->
                when (stage) {
                    Stage.FEATURES_STRUCTURES -> FeatureBuildingStage.entry(season, rules)
                    else -> genericEntry(stage)
                }
            }

        /**
         * 无参默认条目：五阶段纯 RNG 占位，保留给条目覆盖与既有断言使用；
         * 不接 kit，行为与单 A 原版一致。
         */
        fun defaultEntries(): List<StageEntry> = Stage.ORDER.map { genericEntry(it) }

        /** 单条纯 RNG 占位条目：锚点 / 细节 / 坐标令牌，顺序与 [Stage.ORDER] 一一对应。 */
        private fun genericEntry(stage: Stage): StageEntry =
            { previous: StageArtifact?, coord: ChunkCoord, rng: DeterministicRng ->
                val a = rng.nextLong()
                val b = rng.nextLong()
                val prevAnchor = previous?.tokens?.get("anchor") ?: 0L
                val tokens = linkedMapOf(
                    "anchor" to a xor prevAnchor,
                    "detail" to b,
                    "coord" to coord.x.toLong() * 31L + coord.z.toLong(),
                )
                StageArtifact(stage, tokens, note = "${stage.label}@${coord.summaryKey}")
            }
    }
}
