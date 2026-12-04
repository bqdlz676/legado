package io.legado.app.core.text.layout.arbiter

/** 争用资源类型：规则同时抢的版面位。 */
enum class ResourceKind {

    /** 争用行数。 */
    LINE_COUNT,

    /** 争用高度（注区 / 图块纵向空间）。 */
    HEIGHT,

    /** 争用页位（同页槽位 / 页缝归属）。 */
    PAGE_SLOT,
}

/**
 * 一次同页冲突：同时命中的规则集 + 争用资源与各自需求。
 *
 * [competing] 同时抢同一资源的规则；[demand] 按规则 id 记需求（行数 / 高度 / 页位序号），
 * 仅供上层回贴仲裁结果，仲裁排序本身不读 demand。
 * 签名 [signature] 按 id 排序拼接，同一冲突集复现签名相等，供收敛器判震荡。
 */
data class Conflict(
    val competing: List<Rule>,
    val resource: ResourceKind,
    val demand: Map<String, Int> = emptyMap(),
) {

    /** 冲突内规则数；小于 2 不构成可仲裁冲突。 */
    val size: Int get() = competing.size

    /** 稳定签名：规则 id 排序拼接，与规则传入次序无关。 */
    val signature: String
        get() = competing.map { it.id }.sorted().joinToString(SEPARATOR)

    private companion object {
        const val SEPARATOR = "|"
    }
}
