package io.legado.app.core.metaclean.field

/**
 * 单条待清洗元数据字段。
 * key: 原始字段名（可能是别名，如“作家”）；rawValue: 原始值；origin: 来源标识（站点/导入渠道），可空串。
 * 纯数据载体，不携带时间戳；时间一律由调用方以 nowMs:Long 入参传入。
 */
data class MetaField(
    val key: String,
    val rawValue: String,
    val origin: String
)
