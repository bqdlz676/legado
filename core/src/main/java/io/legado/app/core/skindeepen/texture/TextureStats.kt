package io.legado.app.core.skindeepen.texture

/**
 * 材质解析统计画像：跨轮累计的只读快照，与单次材质轮廓解耦，不污染 [SkinTexture]。
 *
 * 〔口径〕`rounds` 为解析轮次；`resolvedCount` 为落地材质参数条数（每轮三类）；
 * `fallbackCount` 为标识空白走默认种子的轮次。
 */
data class TextureStats(
    val rounds: Int,
    val resolvedCount: Int,
    val fallbackCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: TextureStats = TextureStats(0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            resolvedCount: Int,
            fallbackCount: Int,
        ): TextureStats = TextureStats(rounds, resolvedCount, fallbackCount)
    }
}

/**
 * 材质画像累计器：逐轮 [record] 喂入轮廓，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class TextureStatsRecorder {

    private var rounds: Int = 0
    private var resolvedCount: Int = 0
    private var fallbackCount: Int = 0

    /** 记录一轮解析结论；兜底轮次单独计数，不丢空标识口径。 */
    fun record(profile: SkinTexture) {
        rounds += 1
        resolvedCount += profile.params.size
        if (profile.fallback) fallbackCount += 1
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): TextureStats = TextureStats.snapshot(
        rounds = rounds,
        resolvedCount = resolvedCount,
        fallbackCount = fallbackCount,
    )
}
