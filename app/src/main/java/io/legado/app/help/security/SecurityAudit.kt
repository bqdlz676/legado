package io.legado.app.help.security

import io.legado.app.constant.AppLog
import io.legado.app.help.CacheManager
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

/**
 * 安全基线告警级别。
 * - [INFO]：记录性留痕，不影响既有场景。
 * - [WARN]：可疑但暂行放行；证据可回源，供后续人工复核。
 * - [BLOCK]：明确拦截，不落地 / 不执行。
 */
enum class AuditLevel { INFO, WARN, BLOCK }

/**
 * 一条可回源的安全证据：哪个来源、哪个字段 / 槽位、命中哪条规则、原文摘录、时刻。
 *
 * 与 `ContentGate.Evidence` 平行分工：ContentGate 管拉取内容（正文 / 图 / 音视频地址）的净化；
 * 本证据管线管书源导入、WebView、脚本、网络四条接入与运行防线。两条管线互不替代、互不改写对方接口。
 */
data class AuditRecord(
    val id: Long,
    val capturedAt: Long,
    val level: AuditLevel,
    /** 防线归属：webview / import / script / network。 */
    val area: String,
    /** 书源 key/url、场景名、脚本 sourceName 等可定位来源。 */
    val source: String,
    /** 字段名、JS 桥名、槽位名或请求方位。 */
    val field: String,
    /** 命中规则编号（见 [SecurityAudit] 内规则清单）。 */
    val ruleId: String,
    /** 原文摘录，超长截断，避免证据条目本身撑爆内存。 */
    val excerpt: String,
    val message: String,
) {
    /** 人读时间戳，避免每个消费方各自格式化。 */
    fun capturedAtText(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date(capturedAt))
}

/**
 * 安全基线统一证据管线。
 *
 * 设计边界：
 * - 只做留痕与告警，不在这里改 ContentGate 规则、不改书源解析引擎语义；
 * - 内存环形缓冲 + 磁盘环形快照（CacheManager，永久口径 saveTime=0，不新增 Room 实体）；
 * - 每条记录必须能回答：哪个源、哪个字段、命中哪条规则；缺任一要素不得写入。
 */
object SecurityAudit {

    private const val STORE_KEY = "security_audit_v1"
    private const val MAX_MEMORY = 300
    private const val MAX_PERSISTED = 100
    private const val EXCERPT_MAX = 160

    private val records = ConcurrentLinkedQueue<AuditRecord>()
    private val sequence = AtomicLong(0)

    @Volatile
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                CacheManager.get(STORE_KEY)?.let { raw ->
                    GSON.fromJsonObject<List<AuditRecord>>(raw).getOrNull()
                }?.let { persisted ->
                    records.addAll(persisted.takeLast(MAX_PERSISTED))
                    persisted.lastOrNull()?.let { last ->
                        sequence.set(last.id)
                    }
                }
            }
            loaded = true
        }
    }

    /**
     * 写入一条证据。
     *
     * @param area 防线归属
     * @param source 来源定位（书源 url/key、场景、脚本名）；空白落 "unknown"
     * @param field 字段 / 槽位；空白落 "-"
     * @param ruleId 规则编号
     * @param excerpt 原文摘录
     * @param message 人读说明
     */
    fun record(
        level: AuditLevel,
        area: String,
        source: String,
        field: String,
        ruleId: String,
        excerpt: String,
        message: String,
    ) {
        ensureLoaded()
        val record = AuditRecord(
            id = sequence.incrementAndGet(),
            capturedAt = System.currentTimeMillis(),
            level = level,
            area = area.ifBlank { "unknown" },
            source = source.ifBlank { "unknown" },
            field = field.ifBlank { "-" },
            ruleId = ruleId.ifBlank { "R-UNSPECIFIED" },
            excerpt = excerpt.trim().take(EXCERPT_MAX),
            message = message,
        )
        records.add(record)
        while (records.size > MAX_MEMORY) records.poll()
        persist()
        // 镜像到 AppLog，沿用既有日志面板可见性；不弹 toast，避免加固告警打扰正常阅读。
        AppLog.put("[${area}/${record.ruleId}] $message", null)
    }

    /** 当前内存 + 快照中的全部证据，时间正序。 */
    fun list(): List<AuditRecord> {
        ensureLoaded()
        return records.toList()
    }

    /** 按防线归属过滤。 */
    fun listByArea(area: String): List<AuditRecord> = list().filter { it.area == area }

    private fun persist() {
        runCatching {
            // ConcurrentLinkedQueue 无 takeLast，先转 List 再取尾部最近 MAX_PERSISTED 条。
            val snapshot = records.toList().takeLast(MAX_PERSISTED)
            CacheManager.put(STORE_KEY, GSON.toJson(snapshot), 0)
        }
    }

    /** 仅供自检 / 测试：清空环形缓冲与快照。 */
    fun clear() {
        synchronized(this) {
            records.clear()
            sequence.set(0)
            runCatching { CacheManager.put(STORE_KEY, "[]", 0) }
        }
    }
}
