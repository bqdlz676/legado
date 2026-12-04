package io.legado.app.core.data.migrate

/**
 * 数据清单 / 数据包的 schema 版本号：解析 `"1.0.0"`、`"1.0"` 与整数三种落法，逐段可比较。
 *
 * 为什么独立成值类：版本口径散在清单根（schemaVersion）与片级（minCoreVersion）两处，
 * 一处解析、处处复用；比较时短版本缺段按 0 补，故 `"1.0"` 与 `"1.0.0"` 等值。
 *
 * 非法口径：空串、非数字段、负号、段溢出 Int 都不抛异常，回落 [INVALID] 并置 [valid]=false，
 * 由装配闸据此判 Reject，不让畸形版本号穿透到迁移链查找。
 */
// 注：本类型需要自定义 equals/hashCode（短版本缺段按 0 补后等值），内联值类保留
// equals/hashCode 成员名且禁止身份比较，故落普通包装类；公开构造仍为私有，外部只走 parse。
class SchemaVersion private constructor(
    private val packed: String,
) : Comparable<SchemaVersion> {

    /** 分段数值；非法版本返回空表，调用侧须先看 [valid]。 */
    val segments: List<Int>
        get() = if (packed.isEmpty()) emptyList() else packed.split('.').map { it.toInt() }

    /** 解析是否成功；false 时 [segments] 为空、[canonical] 为 `invalid`。 */
    val valid: Boolean get() = packed.isNotEmpty()

    /** 规范化展示串；非法版本固定回 `invalid`，不回带原始脏串。 */
    val canonical: String get() = if (valid) packed else "invalid"

    override fun compareTo(other: SchemaVersion): Int {
        // 非法版本一律排在合法版本之前；两个非法互不为先后，避免空段参与逐段比较。
        if (!valid && !other.valid) return 0
        if (!valid) return -1
        if (!other.valid) return 1
        val a = segments
        val b = other.segments
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SchemaVersion) return false
        return compareTo(other) == 0 && valid == other.valid
    }

    override fun hashCode(): Int = segments.takeLastWhile { it != 0 }.hashCode()

    override fun toString(): String = canonical

    companion object {
        /** 非法版本单例：解析失败的统一回落，不再 new 第二个空值类。 */
        val INVALID: SchemaVersion = SchemaVersion("")

        /**
         * 解析入口：吃字符串、整数与 JSON 落法的数值；任何脏输入回落 [INVALID] 不抛。
         *
         * 数值只接受整数值：带非零小数部分的 Double（如 1.5）视为非法，避免 1.0 与 1.0.0
         * 之外再引入浮点口径。字符串按 `.` 分段，每段必须纯 ASCII 数字且落在 Int 区间。
         */
        fun parse(raw: Any?): SchemaVersion = when (raw) {
            null -> INVALID
            is SchemaVersion -> raw
            is Int -> fromInt(raw.toLong())
            is Long -> fromInt(raw)
            is Short -> fromInt(raw.toLong())
            is Byte -> fromInt(raw.toLong())
            is Double -> fromDouble(raw)
            is Float -> fromDouble(raw.toDouble())
            is String -> fromString(raw)
            else -> INVALID
        }

        /** 整数段落法：负值与超 Int 上界判非法。 */
        private fun fromInt(value: Long): SchemaVersion {
            if (value < 0 || value > Int.MAX_VALUE) return INVALID
            return SchemaVersion(value.toString())
        }

        /** 浮点落法：仅整数可比的浮点（1.0、2.0）收下，其余判非法。 */
        private fun fromDouble(value: Double): SchemaVersion {
            if (!value.isFinite() || value < 0) return INVALID
            val asLong = value.toLong()
            if (asLong.toDouble() != value) return INVALID
            return fromInt(asLong)
        }

        /** 字符串落法：去空白后按点分段；任一段为空 / 含非数字字符 / 溢出即整体非法。 */
        private fun fromString(raw: String): SchemaVersion {
            val text = raw.trim()
            if (text.isEmpty()) return INVALID
            val parts = text.split('.')
            val segs = parts.map { part ->
                if (part.isEmpty() || !part.all { it in '0'..'9' }) return INVALID
                part.toIntOrNull() ?: return INVALID
            }
            return SchemaVersion(segs.joinToString("."))
        }
    }
}
