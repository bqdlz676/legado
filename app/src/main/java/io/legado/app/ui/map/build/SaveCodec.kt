package io.legado.app.ui.map.build

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * 存档 JSON 编解码：Gson 实例与既有安全编解码先例一致（私有单例、字段可空、入口 runCatching 收口）。
 *
 * 为什么 DTO 字段全可空：存档可能被截断、缺字段；逐字段判空回落，避免 Gson 把缺字段读成非空后崩在装配链。
 */
internal object SaveCodec {

    private val gson = Gson()

    fun toJson(save: SceneSave): String {
        val dto = SaveDto(
            dataVersion = save.dataVersion,
            seed = save.seed,
            chunks = save.chunks.mapValues { (_, entry) ->
                ChunkDto(state = entry.state.name, summary = entry.summary)
            },
        )
        return gson.toJson(dto)
    }

    fun fromJson(json: String?): SaveParseResult {
        if (json.isNullOrBlank()) return SaveParseResult.Fail("存档文本为空")

        val dto = runCatching { gson.fromJson(json, SaveDto::class.java) }.getOrNull()
            ?: return SaveParseResult.Fail("存档 JSON 解析失败")

        val version = dto.dataVersion ?: return SaveParseResult.Fail("缺 dataVersion 字段")
        if (dto.seed == null) return SaveParseResult.Fail("缺 seed 字段")
        if (version > DataVersion.CURRENT) {
            return SaveParseResult.Fail(
                "未知更高版本 v$version（当前 v${DataVersion.CURRENT}），拒绝降级读取",
            )
        }

        val migrated = SaveMigration.migrate(dto)
            ?: return SaveParseResult.Fail("存档迁移失败：版本 v$version 不支持")
        return SaveParseResult.Ok(migrated)
    }
}

/** 序列化 DTO：与领域模型解耦，字段缺省为 null，便于逐字段兜底。 */
internal data class SaveDto(
    @SerializedName("dataVersion") val dataVersion: Int? = null,
    @SerializedName("seed") val seed: Long? = null,
    @SerializedName("chunks") val chunks: Map<String, ChunkDto>? = null,
    @SerializedName("chunkKeys") val chunkKeys: List<String>? = null,
)

internal data class ChunkDto(
    @SerializedName("state") val state: String? = null,
    @SerializedName("summary") val summary: String? = null,
)
