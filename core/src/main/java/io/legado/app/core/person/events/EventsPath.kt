package io.legado.app.core.person.events

/**
 * 人物出场分片路径口径：目录 / 索引 / 旧单文件常量，分片与旧单文件两种模式判定。
 *
 * 为什么独立成件：索引器、加载器、查询层都要拼相对路径；路径口径收口一处，避免散落
 * 字符串拼错。旧单文件 person_events.json 虽已从资产删除，回落判定口径保留——一旦后续
 * 装配缺 `_index.json`，仍按单文件降级可读，不把旧路径常量一并删掉（回落路径不许删）。
 */
object EventsPath {

    /** 人物出场资产根目录（相对 assets 根）。 */
    const val ROOT_DIR: String = "people/events"

    /** 分片索引固定文件名。 */
    const val INDEX_FILE: String = "_index.json"

    /** 旧版全量单文件固定文件名；已退役，回落口径留档。 */
    const val LEGACY_FILE: String = "person_events.json"

    /** 索引相对路径。 */
    val INDEX_PATH: String = "$ROOT_DIR/$INDEX_FILE"

    /** 旧单文件相对路径。 */
    val LEGACY_PATH: String = "$ROOT_DIR/$LEGACY_FILE"

    /** 分片文件相对路径：索引内 file 字段拼到根目录下。 */
    fun shardRelPath(file: String): String = "$ROOT_DIR/$file"

    /** 装配探测结论：分片在位走分片；索引缺位但单文件在位回落旧口径；两者均缺为空态。 */
    sealed interface Mode {

        /** 索引在位：按分片口径查询。 */
        object Sharded : Mode

        /** 索引缺位、旧单文件在位：降级读全表，[reason] 记降级说明。 */
        data class LegacySingle(val reason: String) : Mode

        /** 索引与单文件均不在场：查询落空，不出空态以外的猜测。 */
        object Empty : Mode
    }

    /**
     * 按在位判定落模式。索引在位 → [Mode.Sharded]；索引缺、单文件在 → [Mode.LegacySingle]
     * 并带降级说明；两者都不在 → [Mode.Empty]。本判定只读布尔，不碰资产源、不抛异常。
     */
    fun resolveMode(indexPresent: Boolean, legacyPresent: Boolean): Mode = when {
        indexPresent -> Mode.Sharded
        legacyPresent -> Mode.LegacySingle(DEGRADE_FALLBACK_SINGLE)
        else -> Mode.Empty
    }

    /** 回落旧单文件的降级说明文案；供 DegradationLog 记录与体检页读。 */
    const val DEGRADE_FALLBACK_SINGLE: String =
        "缺 people/events/_index.json：回落旧单文件 person_events.json，分片索引不可用，按全表读取口径"
}
