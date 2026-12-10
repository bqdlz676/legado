package io.legado.app.ui.main.explore

import android.net.Uri
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.data.DataAssets
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.map.replay.SeedReplay
import splitties.init.appCtx
import java.io.File

/**
 * 发现页数据装配（页面模型 ↔ 数据层之间的唯一合并口）。
 *
 * 为什么放这里：[InkExploreModels] 只持有三态与卡片模型，不碰 DAO / assets；本文件把
 * 内置精选、已装数据包、种子战役、topics / allusion 四类来源合并成 UI 模型，纯 JVM 可测，
 * 不持有 Compose 状态。
 *
 * 缺件口径：
 *  - 单条资产读不到 / 解析失败 → 跳过该条并写 [AppLog]，不中断其余条目；
 *  - 整组为空时由 [ExploreScreenHost] 落 Empty 态，本文件不凭空造卡片；
 *  - 不抛异常到 UI 层； unexpected 错误在 Host 侧统一包成 [ExploreLoadState.Error]。
 */
object ExploreDataSource {

    /** 内置精选典籍目录（随 APK 携带，缺数据包时的兜底来源）。 */
    private const val BOOKS_BUNDLED = "books_bundled"

    /** 按需安装数据包内的典籍目录；未装包时 [DataAssets.list] 返空，不抛。 */
    private const val BOOKS_PACK = "books"

    /** 战役沙盘目录；JSON 缺件返空，种子战役仍保底。 */
    private const val CAMPAIGN_DIR = "map/campaigns"

    /**
     * 专题白名单：发现页只收录经过归并、可通览的通识类专题；未登记的专题键不上发现页，
     * 避免把尚未校订成组的内容直接摆到首页。缺清单 / 缺事件子文件的专题按空条目兜底。
     */
    private val TOPIC_LABELS = mapOf(
        "civilizations" to "文明源流",
        "relativity" to "时空观象",
    )

    /** 古籍朝代小表：仅用于内置十部的竖排副标；未登记回落「先秦」，不猜纪年。 */
    private val BOOK_DYNASTY = mapOf(
        "诗经" to "西周",
        "尚书" to "上古",
        "论语" to "春秋",
        "老子道德经王弼注" to "先秦",
        "楚辞" to "战国",
        "山海经" to "先秦",
        "大学" to "宋",
        "中庸" to "宋",
        "世说新语" to "南朝宋",
        "古文观止" to "清",
    )

    /** 古籍体例小表：经 / 子 / 集；未登记回落「典籍」。 */
    private val BOOK_GENRE = mapOf(
        "诗经" to "经",
        "尚书" to "经",
        "论语" to "经",
        "大学" to "经",
        "中庸" to "经",
        "老子道德经王弼注" to "子",
        "楚辞" to "集",
        "山海经" to "子",
        "世说新语" to "集",
        "古文观止" to "集",
    )

    /** 整组装配入口：三组任一为空都照常返回，空组由页面层隐藏并落兜底态。 */
    fun loadContent(): ExploreLoadState.Content = ExploreLoadState.Content(
        battles = battles(),
        classics = classics(),
        topics = topics(),
    )

    // ─────────────────────────── 典籍组 ───────────────────────────

    /**
     * 内置精选 + 已装数据包合并去重，按文件名解析书名；缺数据包时 books_bundled 那十部必须在。
     * 同一文件名在两处重复出现只留一条；非 .txt 条目（清单 / 说明文件）不进典籍栅格。
     */
    fun classics(): List<ClassicBook> {
        val names = LinkedHashSet<String>()
        DataAssets.list(BOOKS_BUNDLED).forEach { if (it.endsWith(".txt")) names.add(it) }
        DataAssets.list(BOOKS_PACK).forEach { if (it.endsWith(".txt")) names.add(it) }
        return names.map { fileName ->
            val stem = fileName.removeSuffix(".txt")
            ClassicBook(
                id = fileName,
                title = stem,
                dynasty = BOOK_DYNASTY[stem] ?: "先秦",
                genre = BOOK_GENRE[stem] ?: "典籍",
                progress = -1f,
            )
        }.filter { it.title.isNotBlank() }
    }

    // ─────────────────────────── 战役组 ───────────────────────────

    /**
     * 种子战役（离线保底）+ 沙盘目录下已装 JSON 合并，按 campaignKey 去重，种子优先。
     * 单份 JSON 解析失败写 [AppLog] 后跳过；目录整体缺件时仍至少有种子那一场可推演。
     */
    fun battles(): List<BattleFeatured> {
        val out = LinkedHashMap<String, BattleFeatured>()
        SeedReplay.all.forEach { campaign ->
            out[campaign.id] = BattleFeatured(
                id = campaign.id,
                title = campaign.title,
                era = campaign.era,
                place = "",
                note = campaign.context,
                year = parseYear(campaign.era),
                campaignKey = campaign.id,
                progress = -1f,
            )
        }
        DataAssets.list(CAMPAIGN_DIR)
            .filter { it.endsWith(".json") }
            .forEach { file ->
                runCatching {
                    val json = DataAssets.readText("$CAMPAIGN_DIR/$file") ?: return@runCatching
                    val root = objOf(JsonParser.parseString(json)) ?: return@runCatching
                    val id = strOrNull(root.get("id"))
                        ?: file.removeSuffix(".json")
                    val title = strOrNull(root.get("title")) ?: return@runCatching
                    val era = strOrNull(root.get("era")).orEmpty()
                    val context = strOrNull(root.get("context")).orEmpty()
                    val focus = objOf(root.get("terrainFocus"))
                    val place = strOrNull(focus?.get("centerName")).orEmpty()
                    out[id] = BattleFeatured(
                        id = id,
                        title = title,
                        era = era,
                        place = place,
                        note = context,
                        year = parseYear(era),
                        campaignKey = id,
                        progress = -1f,
                    )
                }.onFailure {
                    AppLog.put("发现页战役条目跳过：$file", it)
                }
            }
        return out.values.toList()
    }

    // ─────────────────────────── 专题组 ───────────────────────────

    /**
     * topics/ 白名单专题 + allusion.txt 典故汇编；任一来源缺件则对应条目整组跳过，不出空卡。
     * 专题条目以清单文件存在为门槛；事件预览取自 events.json，取不到时条数为 0、预览为空。
     */
    fun topics(): List<AllusionTopic> {
        val out = mutableListOf<AllusionTopic>()
        DataAssets.list("topics").forEach { key ->
            val label = TOPIC_LABELS[key] ?: return@forEach
            val manifestPath = "topics/$key/topic_${key}_manifest.json"
            if (!DataAssets.exists(manifestPath)) return@forEach
            val (count, preview) = readTopicEvents(key)
            out += AllusionTopic(
                id = key,
                title = label,
                allusionCount = count,
                preview = preview,
            )
        }
        readAllusionTopic()?.let { out += it }
        return out
    }

    /** 读专题 events.json 的标题预览；文件缺件 / 结构错位返 (0, 空表)，不抛。 */
    private fun readTopicEvents(key: String): Pair<Int, List<String>> {
        val json = DataAssets.readText("topics/$key/events.json") ?: return 0 to emptyList()
        val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return 0 to emptyList()
        val arr = when {
            root.isJsonObject -> arrOf(root.asJsonObject.get("events"))
            root.isJsonArray -> root.asJsonArray
            else -> null
        } ?: return 0 to emptyList()
        val titles = arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            strOrNull(el.asJsonObject.get("title"))
        }
        return titles.size to titles.take(4)
    }

    /** 典故成语汇编：allusion.txt 缺件 / 零有效行返 null，整组不上发现页。 */
    private fun readAllusionTopic(): AllusionTopic? {
        val stream = DataAssets.open("allusion.txt") ?: return null
        val words = mutableListOf<String>()
        var count = 0
        // 用 try/catch 而不是 runCatching：catch 里要提前 return null，runCatching 的 R 推断会因此失败。
        try {
            // InputStream 没有 useLines（那是 File/Reader 的扩展）：先包一层 reader 再逐行。
            stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isBlank()) return@forEach
                    val p1 = line.indexOf('\t')
                    if (p1 <= 0) return@forEach
                    val word = line.substring(0, p1).trim()
                    if (word.length < 2) return@forEach
                    count++
                    if (words.size < 4) words += word
                }
            }
        } catch (e: Exception) {
            AppLog.put("发现页典故汇编读取失败", e)
            return null
        }
        if (count == 0) return null
        return AllusionTopic(
            id = "allusion",
            title = "典故成语",
            allusionCount = count,
            preview = words,
        )
    }

    // ─────────────────────────── 典籍打开链路 ───────────────────────────

    /**
     * 把发现页典籍解析成书架 [Book]：先按文件名 / 书名在架上找；未在架则把内置或数据包原文
     * 铺到私有目录后走既有 [LocalBook.importFile] 导入，再交回阅读链路。
     * 兜底口径：架上找不到、资产又读不到时返 null，由 Host 弹可读提示，不静默落空。
     */
    fun resolveClassicBook(classic: ClassicBook): Book? {
        val fileName = classic.id.ifBlank { "${classic.title}.txt" }
        appDb.bookDao.getBookByFileName(fileName)?.let { return it }
        appDb.bookDao.findByName(classic.title).firstOrNull { it.name == classic.title }?.let { return it }

        val outDir = File(appCtx.filesDir, "books")
        if (!outDir.exists()) outDir.mkdirs()
        val out = File(outDir, fileName)
        if (!out.exists() || out.length() == 0L) {
            val ins = DataAssets.open("$BOOKS_BUNDLED/$fileName")
                ?: DataAssets.open("$BOOKS_PACK/$fileName")
                ?: return null
            ins.use { stream ->
                out.outputStream().use { o -> stream.copyTo(o) }
            }
        }
        return runCatching { LocalBook.importFile(Uri.fromFile(out)) }.getOrNull()
    }

    // ─────────────────────────── 解析工具 ───────────────────────────

    /** 时期字符串解析年份：前 / 公元前为负，公元后为正；取不到返 0。 */
    private fun parseYear(era: String): Int {
        val bc = Regex("前\\s*(\\d+)|公元前\\s*(\\d+)").find(era)
        if (bc != null) return -(bc.groupValues[1].toIntOrNull() ?: 0)
        val ad = Regex("公元?\\s*(\\d+)").find(era)
        return ad?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    /** Gson 取值守卫：非 primitive / 空白返 null，避免类型错位抛到装配层。 */
    private fun strOrNull(el: JsonElement?): String? {
        if (el == null || !el.isJsonPrimitive) return null
        return el.asString.trim().ifBlank { null }
    }

    /** 对象守卫：非对象返 null，避免 getAsJsonObject 类型错位抛异常。 */
    private fun objOf(el: JsonElement?): JsonObject? =
        if (el != null && el.isJsonObject) el.asJsonObject else null

    /** 数组守卫：非数组返 null，避免 getAsJsonArray 类型错位抛异常。 */
    private fun arrOf(el: JsonElement?): JsonArray? =
        if (el != null && el.isJsonArray) el.asJsonArray else null
}
