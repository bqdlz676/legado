package io.legado.app.ui.map.build

/**
 * 存档迁移入口：把旧版 DTO 升到 [DataVersion.CURRENT]。
 *
 * 支持口径：v0 → v1（坐标列表转为块表，摘要置空）；v1 → v1 原样；更高版本返回 null，
 * 由编解码层以「未知更高版本」原因拒绝，不在此静默降级。
 */
internal object SaveMigration {

    /** 迁移到当前版本；版本不支持返回 null（由调用方带原因收口）。 */
    fun migrate(dto: SaveDto): SceneSave? {
        val version = dto.dataVersion ?: return null
        return when (version) {
            DataVersion.LEGACY_V0 -> migrateV0(dto)
            DataVersion.CURRENT -> migrateV1(dto)
            else -> null
        }
    }

    /** v0 示例迁移：旧版以 chunkKeys 坐标列表存档，无摘要；统一补成 v1 块表。 */
    private fun migrateV0(dto: SaveDto): SceneSave {
        val keys = dto.chunkKeys ?: emptyList()
        val chunks = keys.associateWith { ChunkSaveEntry(ChunkState.Ok, null) }
        return SceneSave(DataVersion.CURRENT, dto.seed ?: 0L, chunks)
    }

    /** v1 读取：逐块解析状态位，非法状态回落 Default。 */
    private fun migrateV1(dto: SaveDto): SceneSave {
        val chunks = dto.chunks.orEmpty().mapValues { (_, v) ->
            ChunkSaveEntry(parseState(v.state), v.summary)
        }
        return SceneSave(DataVersion.CURRENT, dto.seed ?: 0L, chunks)
    }

    private fun parseState(raw: String?): ChunkState =
        runCatching { ChunkState.valueOf(raw ?: ChunkState.Default.name) }
            .getOrDefault(ChunkState.Default)
}
