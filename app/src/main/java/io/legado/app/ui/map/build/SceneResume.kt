package io.legado.app.ui.map.build

/** 断点恢复后保留的已有 Ok 块：只带坐标与存档摘要，不重建阶段产物。 */
data class KeptChunk(val coord: ChunkCoord, val summary: String?)

/**
 * 断点恢复报告：保留块、本次补齐块、被管线要求重算的区块清单。
 * [requested] 供断言用：已有 Ok 块不得出现在重算清单里。
 */
data class ResumeReport(
    val kept: List<KeptChunk>,
    val regenerated: List<ChunkArtifact>,
    val requested: List<ChunkCoord>,
)

/**
 * 断点恢复：只补齐未完成 / Failed / Stale 块，已有 Ok 块不重算。
 *
 * 计数口径：重算清单 = 范围内状态非 Ok 的块；Ok 块按存档摘要原样保留，不进管线。
 */
class SceneResume(private val pipeline: SceneGenPipeline) {

    /**
     * @param save 既有存档；状态位与摘要按块对齐。
     * @param range 本次需要覆盖的区块范围。
     * @param seed 与初次生成一致的种子；重算块必须复现同一摘要。
     */
    fun resume(save: SceneSave, range: List<ChunkCoord>, seed: Long): ResumeReport {
        val requested = range.filter { save.stateOf(it).needsRegeneration() }
        val kept = range.filter { save.stateOf(it) == ChunkState.Ok }
            .map { KeptChunk(it, save.summaryOf(it)) }

        val regenerated = when (val result = pipeline.generate(seed, requested)) {
            is SceneResult.Generated -> result.artifacts
            SceneResult.PrebakedFallback -> emptyList()
        }
        return ResumeReport(kept, regenerated, requested)
    }
}
