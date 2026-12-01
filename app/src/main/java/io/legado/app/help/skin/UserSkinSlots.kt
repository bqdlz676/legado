package io.legado.app.help.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.collection.LruCache
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.utils.LogUtils
import java.io.Closeable
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Q-865 视觉素材槽内核：运行时目录 `user_skin/` 的读取、LRU 缓存、热替换与降级。
 *
 * 契约：`docs/契约-视觉槽.md`；上游规格：`docs/统计-视觉与功能项目区分-2026-11-30.md` §五。
 *
 * 前提 C（硬判据）：槽缺失、损坏、尺寸不符时只降级不抛异常——所有读取方法返回 null 或默认值，
 * 功能路径必须走通。本内核不接任何 UI 消费点，消费接线归 Q-866。
 *
 * 热替换口径：不使用 FileObserver，改为「每次读取前比对 mtime + 文件长度」签名，
 * 签名变化即失效重解；外部落盘/批量导入后由调用方手动 [refresh] 清缓存并通知观察者。
 * 选型理由见契约 §五：FileObserver 不递归监听子目录、部分 OEM 会脱落监听、fd 生命周期边界多；
 * mtime 比对是无状态纯判定，跨替换/删除/改名都成立，且可在纯 JVM 测试缝固定验证。
 */
object UserSkinSlots {

    private const val TAG = "UserSkinSlots"

    /** 进程内缓存条目上限：位图/字体/JSON 按槽 id + 读取通道隔离，防止单槽撑爆缓存。 */
    private const val MAX_CACHE_ENTRIES = 32

    /** 单槽位图单边硬上限（px）；超过先按 2 的幂降采样，仍失败返回 null。 */
    private const val MAX_DIMENSION = 4096

    /** 单槽位图体积硬上限（字节，8MB）；超过直接降级，不再进解码。 */
    private const val MAX_BYTES = 8L * 1024 * 1024

    private val IMAGE_EXTS = setOf("png", "webp", "jpg", "jpeg", "svg")
    private val FONT_EXTS = setOf("ttf", "otf")
    private val JSON_EXTS = setOf("json")

    @Volatile
    private var rootDir: File? = null

    private val cache = object : LruCache<String, Entry>(MAX_CACHE_ENTRIES) {}

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /**
     * 平台解码缝（internal，仅供同包单测替换）。生产默认走平台解码；
     * 测试缝安装合成解码器即可在纯 JVM 环境验证缓存命中/失效/降级，不触达 android 桩。
     */
    internal var bitmapDecoder: (File) -> Bitmap? = { decodeBitmapPlatform(it) }
    internal var typefaceDecoder: (File) -> Typeface? = { decodeTypefacePlatform(it) }

    /** 缓存条目：记录文件签名（mtime + 长度）与解码结果；解码失败也入缓存，避免重复撞坏文件。 */
    private class Entry(val mtime: Long, val length: Long, val value: Any?)

    /** 生产初始化：解析槽根、幂等建目录、清缓存与旧观察者。 */
    fun init(context: Context) {
        rootDir = UserSkinPaths.resolveRoot(context)
        cache.evictAll()
        listeners.clear()
        notifyChange()
    }

    /** 测试缝：注入临时目录作为槽根，复位缓存、观察者与解码缝；不触达 Android 存储。 */
    fun initForTest(root: File) {
        rootDir = UserSkinPaths.ensureRoot(root) ?: root
        bitmapDecoder = { decodeBitmapPlatform(it) }
        typefaceDecoder = { decodeTypefacePlatform(it) }
        cache.evictAll()
        listeners.clear()
    }

    /** 清单全部槽 id（含族前缀），供设置页展示与自测遍历。 */
    val slotIds: List<String>
        get() = UserSkinManifest.slotIds

    /** 返回槽对应现存文件；缺失/未知 id/目录不可读返回 null。 */
    fun file(slotId: String): File? {
        val root = rootDir ?: return null
        val spec = UserSkinManifest.specOf(slotId) ?: return null
        return resolveFile(root, spec, slotId, extensionsFor(spec.kind))
    }

    /** 解码位图；缺失/损坏/超上限返回 null，不抛。 */
    fun bitmap(slotId: String): Bitmap? =
        load(slotId, "bitmap", IMAGE_EXTS) { bitmapDecoder(it) }

    /** 加载字体；缺失/损坏返回 null，不抛。 */
    fun typeface(slotId: String): Typeface? =
        load(slotId, "typeface", FONT_EXTS) { typefaceDecoder(it) }

    /** 解析 JSON 槽；缺失/非法 JSON 返回 null，不抛。 */
    fun json(slotId: String): JsonObject? =
        load(slotId, "json", JSON_EXTS) { decodeJsonPlatform(it) }

    /** 订阅槽变更；返回的 [Closeable.close] 退订。回调异常被吞掉，不波及其他订阅者。 */
    fun observe(onChange: () -> Unit): Closeable {
        listeners.addIfAbsent(onChange)
        return Closeable { listeners.remove(onChange) }
    }

    /** 手动清缓存并通知观察者：外部落盘/批量导入槽文件后调用；换图不需重编译、不需重启。 */
    fun refresh() {
        cache.evictAll()
        notifyChange()
    }

    // ---------------------------------------------------------------------
    // 内部实现
    // ---------------------------------------------------------------------

    private fun <T> load(slotId: String, channel: String, exts: Set<String>, decoder: (File) -> T): T? {
        val root = rootDir ?: return null
        val spec = UserSkinManifest.specOf(slotId) ?: return null
        val file = resolveFile(root, spec, slotId, exts) ?: run {
            cache.remove(cacheKey(channel, slotId))
            return null
        }
        val key = cacheKey(channel, slotId)
        val mtime = file.lastModified()
        val length = file.length()
        cache.get(key)?.let { entry ->
            if (entry.mtime == mtime && entry.length == length) {
                @Suppress("UNCHECKED_CAST")
                return entry.value as T?
            }
        }
        val decoded = runCatching { decoder(file) }.getOrNull()
        cache.put(key, Entry(mtime, length, decoded))
        return decoded
    }

    private fun resolveFile(
        root: File,
        spec: SkinSlotSpec,
        slotId: String,
        exts: Set<String>
    ): File? {
        if (spec.kind == SlotKind.SEQUENCE) {
            return File(root, spec.relativePath).takeIf { it.isDirectory }
        }
        val rel = spec.relativePath
        return if (rel.endsWith("/*")) {
            val prefix = rel.removeSuffix("/*")
            findByStem(File(root, prefix), familyStem(slotId, prefix), exts)
        } else {
            val base = File(root, rel)
            if (base.isFile && base.extension.lowercase() in exts) {
                base
            } else {
                findByStem(base.parentFile ?: root, base.nameWithoutExtension, exts)
            }
        }
    }

    private fun findByStem(dir: File, stem: String, exts: Set<String>): File? {
        if (stem.isEmpty()) return null
        val files = runCatching { dir.listFiles()?.toList() }.getOrNull() ?: return null
        return files.firstOrNull {
            it.isFile && it.nameWithoutExtension == stem && it.extension.lowercase() in exts
        }
    }

    /** 族成员名归一：`card_bg/bookshelf` → `bookshelf`；`cover_theme_sepia` → `sepia`。 */
    private fun familyStem(slotId: String, prefix: String): String {
        val rest = slotId.removePrefix(prefix)
        return rest.trimStart('/', '_').ifEmpty { slotId }
    }

    private fun cacheKey(channel: String, slotId: String): String = "$channel:$slotId"

    private fun extensionsFor(kind: SlotKind): Set<String> = when (kind) {
        SlotKind.BITMAP -> IMAGE_EXTS
        SlotKind.TYPEFACE -> FONT_EXTS
        SlotKind.JSON -> JSON_EXTS
        SlotKind.IMAGE_OR_JSON -> IMAGE_EXTS + JSON_EXTS
        SlotKind.SEQUENCE -> IMAGE_EXTS
    }

    private fun notifyChange() {
        listeners.forEach { listener -> runCatching { listener() } }
    }

    /** 平台位图解码：先读 bounds 防 OOM，超体积/超尺寸按 2 的幂降采样，失败返回 null。 */
    private fun decodeBitmapPlatform(file: File): Bitmap? {
        if (file.length() > MAX_BYTES) {
            LogUtils.d(TAG, "槽位图超体积上限 ${file.length()}B，降级: ${file.name}")
            return null
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val sample = sampleSize(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun sampleSize(width: Int, height: Int): Int {
        val maxSide = maxOf(width, height)
        if (maxSide <= MAX_DIMENSION) return 1
        var sample = 1
        while (maxSide / sample > MAX_DIMENSION) sample *= 2
        return sample
    }

    private fun decodeTypefacePlatform(file: File): Typeface? =
        runCatching { Typeface.createFromFile(file.absolutePath) }.getOrNull()

    private fun decodeJsonPlatform(file: File): JsonObject? = runCatching {
        val parsed = JsonParser.parseString(file.readText())
        if (parsed.isJsonObject) parsed.asJsonObject else null
    }.getOrNull()
}
