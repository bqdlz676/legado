package io.legado.app.core.settingsdeepen.reset

/**
 * 批量重置请求：口径 + 分类 + 白名单 + 显式目标键（纯 JVM 不可变）。
 *
 * 为什么白名单与显式目标键分开：白名单是「这些键永远不重置」的保护清单，显式目标键是
 * 「这次只动这些键」的收窄清单；两者语义相反，混进一个集合会让保护键被误当成目标键。
 *
 * @param scope 重置口径；[ResetScope.CATEGORY] 时 [category] 必填非空白。
 * @param category 分类标识；ALL 口径下忽略，不参与匹配。
 * @param whitelist 保护键清单；命中即保留现值，不进重置集合。
 * @param explicitKeys 显式目标键；非空时收窄到这些键，空则按口径全量 / 分类选。
 */
data class ResetRequest(
    val scope: ResetScope,
    val category: String?,
    val whitelist: Set<String>,
    val explicitKeys: Set<String>,
) {
    init {
        // CATEGORY 缺分类名是接线错误，构造期拒绝；ALL 下分类允许为 null，不强行要求。
        if (scope == ResetScope.CATEGORY) {
            require(!category.isNullOrBlank()) { "CATEGORY 口径必须给非空白分类名" }
        }
    }

    /** 键是否在保护白名单内；白名单入参拷贝后不可被外部回写改动。 */
    fun isWhitelisted(key: String): Boolean = key in whitelist

    /** 是否走显式目标键收窄；空集合按口径选择。 */
    fun hasExplicitTargets(): Boolean = explicitKeys.isNotEmpty()

    companion object {
        /** 全量重置的便捷构造：无白名单、无显式收窄。 */
        fun all(whitelist: Set<String> = emptySet()): ResetRequest =
            ResetRequest(ResetScope.ALL, category = null, whitelist = whitelist, explicitKeys = emptySet())

        /** 按分类重置的便捷构造。 */
        fun category(category: String, whitelist: Set<String> = emptySet()): ResetRequest =
            ResetRequest(ResetScope.CATEGORY, category = category, whitelist = whitelist, explicitKeys = emptySet())
    }
}
