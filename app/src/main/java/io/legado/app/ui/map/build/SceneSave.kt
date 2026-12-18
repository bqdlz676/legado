package io.legado.app.ui.map.build

/**
 * 单块存档记录：状态位 + 生成摘要。
 * 摘要用于断点恢复时比对；旧版缺摘要时为 null，迁移侧按空处理。
 */
data class ChunkSaveEntry(
    val state: ChunkState,
    val summary: String?,
)

/** 存档解析结果：成功带存档，失败带原因；坏 JSON / 缺字段 / 未知版本都收口为 Fail，不抛穿透。 */
sealed interface SaveParseResult {
    data class Ok(val save: SceneSave) : SaveParseResult
    data class Fail(val reason: String) : SaveParseResult
}

/**
 * 场景存档：DataVersion + 种子 + 每块状态位 + 已生成块索引。
 *
 * 可迁移：[dataVersion] 记录结构版本，读入口经 [SaveCodec] 走版本门禁与迁移；
 * 可隔离损坏：单块坏状态不影响其余块读取；可断点恢复：[SceneResume] 只补非 Ok 块。
 */
data class SceneSave(
    val dataVersion: Int,
    val seed: Long,
    /** 键为 [ChunkCoord.summaryKey]；状态位与摘要按块记录。 */
    val chunks: Map<String, ChunkSaveEntry>,
) {

    /** 已生成（Ok）块索引；断点恢复与装配层挂载按此表取块。 */
    val generatedChunks: List<String> get() =
        chunks.filter { it.value.state == ChunkState.Ok }.keys.toList()

    /** 查块状态；缺记录回落 [ChunkState.Default]（默认值安全）。 */
    fun stateOf(coord: ChunkCoord): ChunkState =
        chunks[coord.summaryKey]?.state ?: ChunkState.Default

    /** 查块摘要；缺记录或旧版缺摘要返回 null。 */
    fun summaryOf(coord: ChunkCoord): String? = chunks[coord.summaryKey]?.summary

    /** 序列化为存档文本；序列化失败由 Gson 层收口，不在此抛穿透。 */
    fun toJson(): String = SaveCodec.toJson(this)

    companion object {

        /** 新建空存档：当前版本、给定种子、空块表。 */
        fun fresh(seed: Long): SceneSave = SceneSave(DataVersion.CURRENT, seed, emptyMap())

        /** 读入口：坏 JSON / 缺字段 / 未知版本返回 [SaveParseResult.Fail] 并带原因。 */
        fun fromJson(json: String?): SaveParseResult = SaveCodec.fromJson(json)
    }
}
