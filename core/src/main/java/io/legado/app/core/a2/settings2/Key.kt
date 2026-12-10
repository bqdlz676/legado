package io.legado.app.core.a2.settings2

/**
 * 键名登记回执状态：VALID 合法登记；INVALID 非法字符或空段；DUP 重复键，保留先登记条目。
 */
enum class KeyStatus { VALID, INVALID, DUP }

/**
 * 键名校验与登记回执。
 * canonical 仅在 VALID/DUP 时带回先登记的规范键名；INVALID 为 null。
 */
data class KeyResult(
    val raw: String,
    val status: KeyStatus,
    val canonical: String?,
)

/**
 * 设置键注册表：校验命名空间并保留先登记条目。
 *
 * 为什么重复键保留先登记：后到的同名键往往是旧配置残留，覆盖会让上层读到半新半旧的
 * 键集；先登记条目稳定，重复只留痕计数，不静默替换。
 */
class KeyRegistry {

    private val store = LinkedHashMap<String, String>()
    private var readCount = 0L
    private var writeCount = 0L
    private var invalidCount = 0L
    private var dupCount = 0L

    /** 已登记合法键数。 */
    fun size(): Int = store.size

    /**
     * 登记一个键名。
     * 非法字符、空段、首尾分隔符判 INVALID；已登记过判 DUP 并保留先登记键名。
     */
    fun register(raw: String): KeyResult {
        if (violation(raw) != null) {
            invalidCount++
            return KeyResult(raw, KeyStatus.INVALID, null)
        }
        if (store.containsKey(raw)) {
            dupCount++
            return KeyResult(raw, KeyStatus.DUP, raw)
        }
        store[raw] = ""
        return KeyResult(raw, KeyStatus.VALID, raw)
    }

    /** 写入键值；键名先过校验，非法拒写；已存在键覆写值并回执 DUP。 */
    fun write(raw: String, value: String): KeyResult {
        writeCount++
        if (violation(raw) != null) {
            invalidCount++
            return KeyResult(raw, KeyStatus.INVALID, null)
        }
        val existing = store.containsKey(raw)
        store[raw] = value
        return if (existing) {
            KeyResult(raw, KeyStatus.DUP, raw)
        } else {
            KeyResult(raw, KeyStatus.VALID, raw)
        }
    }

    /** 读键值；未登记返回 null，读次数照计。 */
    fun read(key: String): String? {
        readCount++
        return store[key]
    }

    /** 登记侧计数收口为画像快照；迁移口径由 Migrator 侧并入。 */
    fun snapshot(): SettingsStats = SettingsStats(
        reads = readCount,
        writes = writeCount,
        invalid = invalidCount,
        dup = dupCount,
        noSource = 0L,
        keepTarget = 0L,
        migrated = 0L,
    )

    companion object {
        /** 合法分段字符：字母数字、下划线、连字符；点为命名空间分段符。 */
        private const val SEGMENT_CHARS =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-"

        /** 校验键名；返回 null 表示合法，否则为非法原因。 */
        fun violation(raw: String): String? {
            if (raw.isBlank()) return "blank"
            if (raw.startsWith('.') || raw.endsWith('.')) return "edge-segment"
            if (raw.contains("..")) return "empty-segment"
            val first = raw[0]
            if (!first.isLetter() && first != '_') return "leading"
            for (c in raw) {
                if (c == '.') continue
                if (SEGMENT_CHARS.indexOf(c) < 0) return "char"
            }
            for (segment in raw.split('.')) {
                if (segment.isEmpty()) return "empty-segment"
            }
            return null
        }
    }
}
