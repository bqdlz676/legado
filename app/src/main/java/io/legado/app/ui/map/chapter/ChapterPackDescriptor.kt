package io.legado.app.ui.map.chapter

import com.google.gson.Gson

/**
 * 描述符解析 / 结构校验失败原因。
 *
 * 回滚闸与失败表都按此枚举留痕，不抛穿透：坏包在任何一类闸上收口为显式结果，
 * 而不是把异常甩到启动链或翻页链上。
 */
enum class ChapterPackInvalidReason {

    /** 清单文本为空，或根节点无法解析成 JSON 对象。 */
    BAD_JSON,

    /** 缺包 id。 */
    MISSING_ID,

    /** 缺标题。 */
    MISSING_TITLE,

    /** 缺整包摘要。 */
    MISSING_DIGEST,

    /** 资产清单缺失，或解析后一条有效资产都没有。 */
    MISSING_ASSETS,

    /** 清单 schema 版本高于本宿主支持口径。 */
    UNSUPPORTED_VERSION,
}

/**
 * 清单解析结果：要么拿到可用描述符 [Valid]，要么拿到带原因的显式失败 [Invalid]。
 *
 * 为什么不用抛异常表达失败：首启包可能尚未下发、被截断或写坏，宿主必须落空清单继续开机，
 * 把「解析失败」留痕给体检页，而不是崩在进入阅读的路径上。
 */
sealed interface ChapterPackParseResult {

    /** 解析完成，描述符可进入挂载闸。 */
    data class Valid(val descriptor: ChapterPackDescriptor) : ChapterPackParseResult

    /**
     * 解析失败。
     *
     * @param reason 失败类别，供回滚闸映射到失败留痕
     * @param detail 可读细节，进降级日志与失败表
     * @param idHint 尽力解析出的包 id；结构未坏到拿不到 id 时带上，便于回滚查同 id 内置版本
     */
    data class Invalid(
        val reason: ChapterPackInvalidReason,
        val detail: String,
        val idHint: ChapterPackId? = null,
    ) : ChapterPackParseResult
}

/**
 * 章节剧本包描述符：一部名著 / 历史剧本对应的场景、UI、建筑、音频挂载项的登记口径。
 *
 * @param id 包唯一标识
 * @param kind 包类别（名著 / 历史 / 内置）
 * @param version 单片语义版本号，原始字符串口径，如 1.0.0
 * @param title 展示标题
 * @param digest 整包摘要，小写十六进制口径
 * @param assets 挂载资产清单（场景 / UI / 建筑 / 音频）
 * @param builtin 是否内置包；内置是坏包回滚目标
 * @param schemaVersion 清单 schema 版本号，高于宿主上限判版本不支持
 */
data class ChapterPackDescriptor(
    val id: ChapterPackId,
    val kind: ChapterPackKind,
    val version: String,
    val title: String,
    val digest: String,
    val assets: List<ChapterPackAsset>,
    val builtin: Boolean,
    val schemaVersion: Int,
) {

    /** 内置判定：显式内置标记，或类别本身就是内置。 */
    val isBuiltin: Boolean get() = builtin || kind == ChapterPackKind.BUILTIN

    companion object {

        /** 本宿主支持的清单 schema 上限；高于此值的包判版本不支持，交回滚闸处理。 */
        const val SUPPORTED_SCHEMA_VERSION: Int = 1

        private val gson by lazy { Gson() }

        /**
         * 从清单 JSON 文本解析描述符。
         *
         * 坏 JSON、缺必需字段、版本不支持一律返回 [ChapterPackParseResult.Invalid]，
         * 不向调用侧抛异常；空文本按坏 JSON 收口。
         */
        @Suppress("UNCHECKED_CAST")
        fun parse(json: String?): ChapterPackParseResult {
            if (json.isNullOrBlank()) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.BAD_JSON,
                    "清单文本为空",
                )
            }
            val root = runCatching { gson.fromJson(json, Map::class.java) }
                .getOrNull() as? Map<String, Any?>
                ?: return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.BAD_JSON,
                    "清单根节点不是 JSON 对象",
                )

            val idRaw = (root["id"] ?: root["packId"] ?: root["pack_id"]) as? String
            val id = idRaw?.trim().orEmpty()
            val idHint = if (id.isEmpty()) null else ChapterPackId(id)
            if (id.isEmpty()) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.MISSING_ID,
                    "缺包 id",
                    idHint,
                )
            }

            val title = (root["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.MISSING_TITLE,
                    "缺标题",
                    idHint,
                )
            }

            val digest = (root["digest"] ?: root["sha256"]) as? String
                ?.trim()?.lowercase().orEmpty()
            if (digest.isEmpty()) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.MISSING_DIGEST,
                    "缺整包摘要",
                    idHint,
                )
            }

            val assetsRaw = root["assets"] as? List<Any?>
                ?: return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.MISSING_ASSETS,
                    "缺资产清单",
                    idHint,
                )
            val assets = assetsRaw.mapNotNull { entry ->
                val obj = entry as? Map<String, Any?> ?: return@mapNotNull null
                val path = (obj["path"] ?: obj["memberPath"] ?: obj["member_path"]) as? String
                    ?.trim().orEmpty()
                if (path.isEmpty()) return@mapNotNull null
                val size = (obj["size"] as? Number)?.toLong() ?: 0L
                val memberDigest = (obj["digest"] ?: obj["memberDigest"] ?: obj["member_digest"]) as? String
                    ?.trim()?.lowercase().orEmpty()
                ChapterPackAsset(path, size, memberDigest)
            }
            if (assets.isEmpty()) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.MISSING_ASSETS,
                    "资产清单为空",
                    idHint,
                )
            }

            val version = (root["version"] as? String)?.trim().orEmpty().ifEmpty {
                (root["version"] as? Number)?.toString() ?: "1.0"
            }
            val kind = ChapterPackKind.fromWire(root["kind"] as? String) ?: ChapterPackKind.CLASSIC
            val builtin = (root["builtin"] as? Boolean) ?: (kind == ChapterPackKind.BUILTIN)
            val schemaVersion = (root["schemaVersion"] ?: root["schema_version"]) as? Number
                ?.toInt() ?: 1
            if (schemaVersion > SUPPORTED_SCHEMA_VERSION) {
                return ChapterPackParseResult.Invalid(
                    ChapterPackInvalidReason.UNSUPPORTED_VERSION,
                    "schema 版本 $schemaVersion 高于支持上限 $SUPPORTED_SCHEMA_VERSION",
                    idHint,
                )
            }

            return ChapterPackParseResult.Valid(
                ChapterPackDescriptor(
                    id = ChapterPackId(id),
                    kind = kind,
                    version = version,
                    title = title,
                    digest = digest,
                    assets = assets,
                    builtin = builtin,
                    schemaVersion = schemaVersion,
                ),
            )
        }
    }
}
