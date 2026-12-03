package io.legado.app.core.text.layout.index

/**
 * 自检问题类别。
 */
enum class IssueCode {
    /** 包名不在调用方注入的代码目录名清单内（清单与代码不同步）。 */
    DIR_MISMATCH,

    /** 标记零兄弟依赖，却在 inputs 里声明了兄弟包名（自相矛盾）。 */
    SIBLING_DEP,

    /** 必需字段（pkg / purpose）为空或纯空白。 */
    EMPTY_FIELD,
}

/**
 * 一条自检问题。
 *
 * @property pkg 出问题的内核包名；pkg 本身为空时记占位 `<blank>`。
 * @property code 问题类别，供上层按类聚合。
 * @property message 人读说明，只描述事实，不做修复建议。
 */
data class Issue(
    val pkg: String,
    val code: IssueCode,
    val message: String,
)

/**
 * 自检结果只读快照。
 *
 * @property issues 全部问题；空列表即全通过。
 */
data class CheckResult(
    val issues: List<Issue>,
) {
    /** 全通过：没有任何问题。 */
    val ok: Boolean get() = issues.isEmpty()
}

/**
 * 登记表与代码是否同步的同步自检。
 *
 * 为什么目录名清单由调用方注入：本层在 core 纯 JVM 侧，不直接扫文件系统；调用方
 * （接线层）从代码目录读出真实目录名注入，自检只做结构比对，IO 边界留在本件之外。
 *
 * 自检口径：
 * - 目录一致：[KernelMeta.pkg] 必须出现在注入的目录名清单里；
 * - 兄弟依赖一致：[KernelMeta.siblingFree] 为 true 时 [KernelMeta.inputs] 不得含兄弟包名；
 * - 必需字段非空：pkg、purpose 去空白后不得为空；inputs/outputs/degrades 允许空列表。
 */
object CatalogCheck {

    fun check(catalog: KernelCatalog, dirNames: Collection<String>): CheckResult {
        val dirSet = dirNames.toSet()
        val issues = mutableListOf<Issue>()

        for (meta in catalog.all()) {
            val pkg = meta.pkg.trim()
            if (pkg.isEmpty()) {
                issues += Issue(
                    pkg = "<blank>",
                    code = IssueCode.EMPTY_FIELD,
                    message = "pkg 必需字段为空或纯空白",
                )
                continue // 包名缺失时，后续目录比对与依赖比对无意义，直接跳过
            }

            if (pkg !in dirSet) {
                issues += Issue(
                    pkg = pkg,
                    code = IssueCode.DIR_MISMATCH,
                    message = "包名 $pkg 不在代码目录名清单内（清单与代码可能不同步）",
                )
            }

            if (meta.purpose.isBlank()) {
                issues += Issue(
                    pkg = pkg,
                    code = IssueCode.EMPTY_FIELD,
                    message = "purpose 必需字段为空或纯空白",
                )
            }

            if (meta.siblingFree && meta.inputs.isNotEmpty()) {
                issues += Issue(
                    pkg = pkg,
                    code = IssueCode.SIBLING_DEP,
                    message = "siblingFree 为 true 却在 inputs 声明兄弟依赖：${meta.inputs.joinToString(", ")}",
                )
            }
        }

        return CheckResult(issues)
    }
}
