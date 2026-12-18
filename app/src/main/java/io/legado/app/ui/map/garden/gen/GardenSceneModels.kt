package io.legado.app.ui.map.garden.gen

import io.legado.app.ui.map.garden.module.PlacedModule

/**
 * 场景生成输入规格。
 *
 * @param seed 确定性种子；同一 seed + 同一网格规模必须生成同一结果
 * @param chunksX 东西向区块数；必须为正整数
 * @param chunksY 南北向区块数；必须为正整数
 */
data class GardenGenSpec(
    val seed: Long,
    val chunksX: Int,
    val chunksY: Int,
) {
    /** 合法边界：区块网格必须至少 1×1；种子允许任意 Long（含 0，由 RNG 内部兜底）。 */
    val isValid: Boolean get() = chunksX > 0 && chunksY > 0
}

/**
 * 单个区块的生成结果。
 *
 * @param index 区块序号（行优先：cy * chunksX + cx），跨场景稳定标识
 * @param modules 本区块内已放置、校验通过的模块；broken 时这些模块仍保留但不参与渲染
 * @param dataVersion 区块数据版本号，供渲染层做缓存 / 资源兼容判定
 * @param broken 是否被隔离；隔离后 [GardenScene.renderableModules] 跳过本区块全部模块
 */
data class SceneChunk(
    val index: Int,
    val modules: List<PlacedModule>,
    val dataVersion: Int = 1,
    val broken: Boolean = false,
)

/**
 * 整园场景：若干区块的不可变集合。
 *
 * @param dataVersion 整园数据版本号，逐区块透传到 [SceneChunk.dataVersion]
 * @param chunks 区块列表；行优先，序号与位置一致
 * @param cameFromFallback 是否由回落预烘焙包产出；正常生成路径为 false，便于观测降级路径
 */
data class GardenScene(
    val dataVersion: Int,
    val chunks: List<SceneChunk>,
    val cameFromFallback: Boolean = false,
) {
    /** 可渲染模块：跳过全部 broken 区块，其余区块模块按原顺序保留。 */
    fun renderableModules(): List<PlacedModule> =
        chunks.filterNot { it.broken }.flatMap { it.modules }
}
