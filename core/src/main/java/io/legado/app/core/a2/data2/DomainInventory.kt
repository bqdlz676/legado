package io.legado.app.core.a2.data2

/** 清单期望条目：键、内容校验和、 schema 版本。 */
data class InventoryEntry(
    val key: String,
    val checksum: String,
    val version: Long,
)

/** 库内实际记录：键、校验和、版本。 */
data class DataRecord(
    val key: String,
    val checksum: String,
    val version: Long,
)

/**
 * 清单与实况对账的问题分型。
 *
 * 为什么 sealed 分型而不是扁平类别字段：缺件只有键，多出件带实况，版本漂移与摘要损坏
 * 各自带期望/实况对照；扁平类会让无关字段空悬。
 */
sealed interface InventoryIssue {

    /** 清单有、实况缺。 */
    data class Missing(val key: String) : InventoryIssue

    /** 实况有、清单无；多出件不破坏既有数据，隔离出正式集即可。 */
    data class Extra(val key: String, val actual: DataRecord) : InventoryIssue

    /** 两边都在但版本号漂移。 */
    data class VersionDrift(val key: String, val expected: Long, val actual: Long) : InventoryIssue

    /** 两边都在但校验和不符。 */
    data class ChecksumMismatch(val key: String, val expected: String, val actual: String) : InventoryIssue
}

/**
 * 对账只读回执：各类问题键表与问题明细。
 *
 * [ok] 无缺件、无漂移、无摘要损坏即成立；多出件不判坏（同导入侧多出件口径）。
 */
data class InventoryReport(
    val ok: Boolean,
    val missing: List<String>,
    val extra: List<String>,
    val drift: List<String>,
    val mismatched: List<String>,
    val issues: List<InventoryIssue>,
)

/**
 * 域清单校验器：以期望清单为准逐键核对版本与校验和。
 *
 * 为什么只对账不做修复：校验回答「数据齐不齐、对不对」，修复归迁移层；本层不写库、不碰 IO。
 */
object InventoryValidator {

    fun validate(
        expected: List<InventoryEntry>,
        actual: Map<String, DataRecord>,
    ): InventoryReport {
        val missing = mutableListOf<String>()
        val extra = mutableListOf<String>()
        val drift = mutableListOf<String>()
        val mismatched = mutableListOf<String>()
        val issues = mutableListOf<InventoryIssue>()

        for (entry in expected) {
            val record = actual[entry.key]
            when {
                record == null -> {
                    missing += entry.key
                    issues += InventoryIssue.Missing(entry.key)
                }
                record.version != entry.version -> {
                    drift += entry.key
                    issues += InventoryIssue.VersionDrift(entry.key, entry.version, record.version)
                }
                record.checksum != entry.checksum -> {
                    mismatched += entry.key
                    issues += InventoryIssue.ChecksumMismatch(entry.key, entry.checksum, record.checksum)
                }
            }
        }

        for (key in actual.keys) {
            if (expected.none { it.key == key }) {
                extra += key
                issues += InventoryIssue.Extra(key, actual.getValue(key))
            }
        }

        return InventoryReport(
            ok = missing.isEmpty() && drift.isEmpty() && mismatched.isEmpty(),
            missing = missing,
            extra = extra,
            drift = drift,
            mismatched = mismatched,
            issues = issues,
        )
    }
}
