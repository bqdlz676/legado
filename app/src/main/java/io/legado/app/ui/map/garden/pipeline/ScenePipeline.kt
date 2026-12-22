package io.legado.app.ui.map.garden.pipeline

import io.legado.app.ui.map.garden.gen.GardenGenSpec
import io.legado.app.ui.map.garden.gen.GardenScene
import io.legado.app.ui.map.garden.gen.GardenSceneGenerator

/**
 * MAP-BUILD-01 · 确定性场景生成管线门面（纯 JVM）。
 *
 * 〔流水线阶段〕地形 → 群系 → 特征与结构 → 天空光照 → 标记与交互物；本门面把既有确定性生成器
 * [GardenSceneGenerator] 收口成一条宿主可调用的管线，并透传数据版本号 [DATA_VERSION]。
 *
 * 〔确定性〕同种子 + 同网格两次生成结果一致；坏区块只打隔离标记不删除，其余区块照常渲染；
 * 生成失败回落预烘焙场景包（[prebaked]），不崩、不留白。
 *
 * 〔分块流送〕区块序号稳定（行优先），渲染层可按区块增量挂载 / 卸载；版本号供缓存与损坏隔离判定。
 */
object ScenePipeline {

    /** 整园数据版本号；与生成器内核单一源对齐，不另抄一份。 */
    const val DATA_VERSION: Int = GardenSceneGenerator.DATA_VERSION

    /** 管线阶段枚举（供宿主进度 / 自检收口）。 */
    enum class Stage { TERRAIN, BIOME, FEATURE_STRUCTURE, SKY_LIGHT, MARKER }

    /**
     * 确定性生成整园。
     *
     * @param seed 确定性种子
     * @param chunksX / chunksY 区块网格（必须为正整数）
     * @param prebaked 预烘焙回落包；生成失败时采用，null 时由生成器内部空态兜底
     */
    fun build(
        seed: Long,
        chunksX: Int,
        chunksY: Int,
        prebaked: GardenScene? = null,
    ): GardenScene {
        val spec = GardenGenSpec(seed = seed, chunksX = chunksX, chunksY = chunksY)
        return GardenSceneGenerator.generateOrFallback(spec, prebaked)
    }

    /** 隔离指定坏区块：其余区块可渲染，坏区块模块跳过。 */
    fun isolateBrokenChunk(scene: GardenScene, chunkIndex: Int): GardenScene =
        GardenSceneGenerator.isolateBrokenChunk(scene, chunkIndex)

    /** 可渲染区块数（隔离坏区块后的存活区块）。 */
    fun renderableChunkCount(scene: GardenScene): Int =
        scene.chunks.count { !it.broken }
}
