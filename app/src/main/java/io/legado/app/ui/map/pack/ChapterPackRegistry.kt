package io.legado.app.ui.map.pack

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * MAP-CHAPTER-01 · 章节剧本包注册表（纯 JVM）。
 *
 * 〔挂载 / 卸载〕包按 bookKey 独立挂载；卸载只摘掉场景包，不触碰核心阅读数据。
 * 〔损坏回滚〕包校验 / 解析失败时回滚内置版本（[builtin]），不把坏包挂进主路径。
 * 〔回链〕点位带 sourceChapter / sourceQuote，供阅读 ↔ 场景双向锚定；不新造无出处点位。
 */
class ChapterPackRegistry {

    private val mounted = mutableMapOf<String, ChapterScenePack>()

    /** 已挂载包键表（只读快照）。 */
    fun mountedKeys(): Set<String> = mounted.keys.toSet()

    /** 挂载一包；同键覆盖旧包。 */
    fun mount(pack: ChapterScenePack) {
        mounted[pack.bookKey] = pack
    }

    /** 卸载一包；未挂载幂等返回，不抛异常。卸载不影响核心阅读。 */
    fun unmount(bookKey: String) {
        mounted.remove(bookKey)
    }

    /** 取已挂载包；未挂载返回 null。 */
    fun packFor(bookKey: String): ChapterScenePack? = mounted[bookKey]

    /** 某章可见点位：sourceChapter 命中该章；未挂章节的点位在章节视图不露出。 */
    fun placesForChapter(bookKey: String, chapter: Int): List<ScenePlace> =
        packFor(bookKey)?.places.orEmpty().filter { it.sourceChapter == chapter }

    /**
     * 解析 sandbox 场景 JSON（honglou / sanguo / shuihu / xiyou 同构）。
     * 缺字段回落空值 / 空表，不抛；JSON 非法返回 null，由调用方走损坏回滚。
     */
    fun parse(json: String): ChapterScenePack? = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val bookKey = root.optString("bookKey") ?: return@runCatching null
        val bookTitle = root.optString("bookTitle") ?: bookKey
        val synthetic = root.optObject("identity")?.optBoolean("synthetic") ?: false
        val places = root.optArray("places").map { it.asPlace() }
        val persons = root.optArray("persons").map { it.asPerson() }
        ChapterScenePack(bookKey, bookTitle, synthetic, places, persons)
    }.getOrNull()

    /**
     * 损坏包回滚：解析 / 校验失败时用内置版本顶替；内置也缺则摘掉坏包，主路径不挂坏数据。
     * @return 回滚后挂载的包；无可用版本返回 null。
     */
    fun rollbackToBuiltin(bookKey: String, builtin: ChapterScenePack?): ChapterScenePack? {
        if (builtin != null) {
            mounted[bookKey] = builtin
            return builtin
        }
        mounted.remove(bookKey)
        return null
    }

    private fun JsonObject.optArray(key: String): JsonArray =
        getAsJsonArray(key) ?: JsonArray()

    private fun JsonObject.optObject(key: String): JsonObject? =
        getAsJsonObject(key)

    private fun JsonObject.optString(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString

    private fun JsonObject.optBoolean(key: String): Boolean? =
        get(key)?.takeIf { !it.isJsonNull }?.asBoolean

    private fun com.google.gson.JsonElement.asPlace(): ScenePlace {
        val o = asJsonObject
        val tags = o.optArray("tags").map { it.asString }
        return ScenePlace(
            id = o.optString("id").orEmpty(),
            name = o.optString("name").orEmpty(),
            type = o.optString("type").orEmpty(),
            x = o.get("x")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
            y = o.get("y")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
            elevation = o.get("elevation")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
            parentId = o.optString("parentId"),
            patchRef = o.optString("patchRef"),
            sourceChapter = o.get("sourceChapter")?.takeIf { !it.isJsonNull }?.asInt,
            sourceQuote = o.optString("sourceQuote"),
            tags = tags,
        )
    }

    private fun com.google.gson.JsonElement.asPerson(): ScenePerson {
        val o = asJsonObject
        val aliases = o.optArray("aliases").map { it.asString }
        return ScenePerson(
            id = o.optString("id").orEmpty(),
            name = o.optString("name").orEmpty(),
            aliases = aliases,
            role = o.optString("role").orEmpty(),
            homePlaceId = o.optString("homePlaceId"),
            sourceChapter = o.get("sourceChapter")?.takeIf { !it.isJsonNull }?.asInt,
        )
    }
}
