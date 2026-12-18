package io.legado.app.core.datamigrate

/**
 * 未迁资源条目。
 *
 * @param id 资源稳定标识，编排层据此对齐清单与文案。
 * @param label 资源可读名称，直接进降级说明文案。
 * @param stillReadable 本机存量是否仍可离线阅读；true 归入「仍可读」档，false 归入「暂不可用」档。
 */
data class UnmigratedResource(
    val id: String,
    val label: String,
    val stillReadable: Boolean,
)

/**
 * 降级范围说明：把未迁资源分成「暂不可用」与「仍可读」两档，给出可行动文案。
 *
 * 规格口径（DL-MIGRATE-01 / §4.2 断网兜底）：未迁资源必须说清哪些暂不可用、哪些仍可读，
 * 文案不空白；资源全部迁完时降级为空（[description] 为空串，两档清单皆空）。
 */
data class DegradeScope(
    val unavailable: List<UnmigratedResource>,
    val stillReadable: List<UnmigratedResource>,
) {

    /** 完整降级说明文案；资源全部迁完时返回空串（空降级）。 */
    val description: String by lazy {
        if (unavailable.isEmpty() && stillReadable.isEmpty()) return@lazy ""
        val parts = mutableListOf<String>()
        if (unavailable.isNotEmpty()) {
            parts.add("暂不可用：" + unavailable.joinToString("、") { it.label })
        }
        if (stillReadable.isNotEmpty()) {
            parts.add("仍可阅读：" + stillReadable.joinToString("、") { it.label })
        }
        parts.add("完成迁移后自动恢复")
        parts.joinToString("；")
    }
}

/**
 * 按未迁资源清单构建降级范围：[stillReadable] 为 true 的进可读档，其余进不可用档。
 * 入参为空时返回空降级（两档皆空、文案为空串）。
 */
fun degradeScopeOf(resources: List<UnmigratedResource>): DegradeScope {
    val readable = resources.filter { it.stillReadable }
    val unavailable = resources.filterNot { it.stillReadable }
    return DegradeScope(unavailable = unavailable, stillReadable = readable)
}
