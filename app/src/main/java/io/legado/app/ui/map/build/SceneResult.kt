package io.legado.app.ui.map.build

/**
 * 场景生成结果：要么是已生成区块表，要么是预烘焙回落包（kill switch 显式结果）。
 *
 * 全程失败不落空白、不崩管线：返回 [PrebakedFallback]，由装配层加载内置预烘焙场景包。
 */
sealed interface SceneResult {

    /** 已生成区块；可能含被隔离的 Failed 块，Ok 块仍可渲染。 */
    data class Generated(val artifacts: List<ChunkArtifact>) : SceneResult {
        /** 可渲染的 Ok 块；被隔离的 Failed 块不进此表。 */
        val okChunks: List<ChunkArtifact> get() = artifacts.filter { it.state == ChunkState.Ok }
    }

    /** 全部区块生成失败：回落预烘焙场景包。 */
    object PrebakedFallback : SceneResult
}
