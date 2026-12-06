package io.legado.app.core.meta

/**
 * FU-403 出处与许可标注（Compute，纯 JVM，确定性，零平台依赖；开源合规必需）。
 *
 * 〔干什么〕给每条数据表记录挂一条可回源、可过开源合规闸的出处标注，并提供纯校验函数：
 * 缺字段、许可不在白名单、置信度档位非法三类不合规逐条判红，带稳定原因码。
 *
 * 〔口径冻结〕
 *  - 五个字段任一为空白 → [ProvenanceIssue.MISSING_FIELD]（P-01）；多字段同时缺失也只
 *    报一次 P-01；
 *  - 许可不在白名单 → [ProvenanceIssue.LICENSE_NOT_ALLOWED]（P-02），匹配大小写不敏感；
 *  - 置信度只允许 high / medium / low / unresolved，其余取值 →
 *    [ProvenanceIssue.CONFIDENCE_OUT_OF_RANGE]（P-03）；
 *  - 校验一次性收集全部问题，不短路；返回顺序固定 P-01 → P-02 → P-03；白名单可由调用方
 *    覆盖。
 *
 * 〔适用边界〕[Provenance.fetchedAt] 为供给方注入的时间文本（ISO 日期或 epoch 串），本件
 * 不取时钟、不解析其格式，只判空白；[Provenance.licenseUrl] 不做 URL 合法性校验。
 */

/** 出处与许可标注：一条数据记录的来源合规凭证；五字段均为字符串，空白即判缺。 */
data class Provenance(
    /** 来源标识：文献名 / 数据集名 / 站点名。 */
    val source: String,
    /** 许可标识：SPDX 式短名（如 `CC-BY-4.0`）。 */
    val license: String,
    /** 许可全文链接；必填，暂未挂链接时填占位串而非空白。 */
    val licenseUrl: String,
    /** 抓取时间文本：ISO 日期或 epoch 毫秒串，由供给方注入。 */
    val fetchedAt: String,
    /** 置信度档位：high / medium / low / unresolved 之一。 */
    val confidence: String,
)

/** 不合规原因：三类口径，code 为对外稳定编号，供审计 / 测试逐码断言。 */
enum class ProvenanceIssue(val code: String) {

    /** 必填字段缺失：五字段任一空白。 */
    MISSING_FIELD("P-01"),

    /** 许可不在白名单：license 非空但未出现在允许集合内（大小写不敏感比较）。 */
    LICENSE_NOT_ALLOWED("P-02"),

    /** 置信度档位非法：不在 high / medium / low / unresolved 集合内。 */
    CONFIDENCE_OUT_OF_RANGE("P-03"),
}

/** 合法置信度档位集合；比较前统一小写。 */
private val ALLOWED_CONFIDENCE: Set<String> = setOf("high", "medium", "low", "unresolved")

/**
 * 校验一条出处凭证；[allowed] 覆盖默认白名单。
 *
 * 问题一次性收集：同时缺字段、许可越权、档位非法时多条并列返回；空表即合规。返回顺序
 * 固定为 P-01 → P-02 → P-03，不随字段扫描顺序漂移。
 */
fun validate(
    p: Provenance,
    allowed: Set<String> = setOf("CC0", "CC-BY-4.0", "PD", "ODbL", "MIT", "Apache-2.0"),
): List<ProvenanceIssue> {
    val issues = ArrayList<ProvenanceIssue>()

    val missingField = p.source.isBlank() ||
        p.license.isBlank() ||
        p.licenseUrl.isBlank() ||
        p.fetchedAt.isBlank() ||
        p.confidence.isBlank()
    if (missingField) issues.add(ProvenanceIssue.MISSING_FIELD)

    // 许可空白已记 P-01，不再重复记 P-02；非空才进白名单比对（大小写不敏感）。
    if (p.license.isNotBlank()) {
        val allowedLower = allowed.map { it.trim().lowercase() }.toSet()
        if (p.license.trim().lowercase() !in allowedLower) {
            issues.add(ProvenanceIssue.LICENSE_NOT_ALLOWED)
        }
    }

    // 置信度空白已记 P-01；非空才进档位比对（大小写不敏感）。
    if (p.confidence.isNotBlank() &&
        p.confidence.trim().lowercase() !in ALLOWED_CONFIDENCE
    ) {
        issues.add(ProvenanceIssue.CONFIDENCE_OUT_OF_RANGE)
    }

    return issues.toList()
}
