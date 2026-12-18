package io.legado.app.core.widget

/**
 * 一条静态快捷方式（QS Tile / 长按快捷方式共用同一份清单）。
 *
 * @param id 静态标识，与深链末段一致；外壳注册与解析都按它对齐。
 * @param label 展示名，取自规格三项：继续阅读/搜索/扫书封。
 * @param deepLink 仅本内核签发的静态深链；不指向动态别名。
 */
data class ShortcutEntry(
    val id: String,
    val label: String,
    val deepLink: String,
)

/**
 * 快捷方式白名单目录（WIDGET-HOME-01，v3 §6.6）。
 *
 * 三条反例红线（规格原文）：
 * - 只放「继续阅读/搜索/扫书封」三项，其余入口不进组件快捷方式；
 * - 拒绝动态 activity-alias 膨胀（QQ音乐 370 alias、豆包 88 alias 作反例）；
 * - 深链只解析静态清单内的映射，未知深链回占位说明，不崩、不落到外部页面。
 */
object ShortcutCatalog {

    const val CONTINUE_READING: String = "continue_reading"
    const val SEARCH: String = "search"
    const val SCAN_COVER: String = "scan_cover"

    /** 静态快捷方式计数上限：与白名单条数对齐，超出即拒绝。 */
    const val STATIC_SHORTCUT_LIMIT: Int = 3

    private const val SCHEME_PREFIX: String = "legado://shortcut/"

    /** 静态白名单，顺序固定，供 QS Tile 与长按快捷方式同序渲染。 */
    val ALLOWED: List<ShortcutEntry> = listOf(
        ShortcutEntry(CONTINUE_READING, "继续阅读", SCHEME_PREFIX + CONTINUE_READING),
        ShortcutEntry(SEARCH, "搜索", SCHEME_PREFIX + SEARCH),
        ShortcutEntry(SCAN_COVER, "扫书封", SCHEME_PREFIX + SCAN_COVER),
    )

    private val BY_ID: Map<String, ShortcutEntry> = ALLOWED.associateBy { it.id }

    /** 过滤结果：accepted=白名单内项（保持白名单顺序），rejected=被拒的未知/越权标识。 */
    data class FilterResult(
        val accepted: List<ShortcutEntry>,
        val rejected: List<String>,
    )

    /**
     * 按白名单过滤请求清单：未知、重复、越权标识全部进 [FilterResult.rejected] 并留诊断；
     * accepted 始终按 [ALLOWED] 固定顺序，不随请求顺序漂移。
     */
    fun filter(requested: List<String>): FilterResult {
        val seen = LinkedHashSet<String>()
        val rejected = mutableListOf<String>()
        for (raw in requested) {
            val id = raw.trim()
            val entry = BY_ID[id]
            when {
                entry == null -> rejected += id
                !seen.add(id) -> rejected += id // 重复项：只保留首次出现，重复件进诊断。
            }
        }
        val accepted = ALLOWED.filter { it.id in seen }
        return FilterResult(accepted = accepted, rejected = rejected)
    }

    /**
     * 解析静态深链：接受白名单 id 或 `legado://shortcut/<id>` 两种写法；
     * 未知/空/越界深链返回 null——外壳据此出占位说明，不得崩溃或落到外部页面。
     */
    fun resolve(deepLink: String?): ShortcutEntry? {
        val raw = deepLink?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val id = if (raw.startsWith(SCHEME_PREFIX)) raw.removePrefix(SCHEME_PREFIX) else raw
        return BY_ID[id]
    }

    /**
     * activity-alias 膨胀诊断：动态别名计数必须为 0，本组件只注册静态三项；
     * 任一动态别名计数都拒绝，并给出上限与原因，供外壳/CI 机械判红。
     */
    fun rejectDynamicAlias(aliasCount: Int): AliasDiagnosis = when {
        aliasCount < 0 -> AliasDiagnosis(
            accepted = false,
            reason = "别名计数非法（负数）：$aliasCount，按拒绝处理",
        )
        aliasCount == 0 -> AliasDiagnosis(
            accepted = true,
            reason = "仅静态快捷方式，activity-alias 计数 0，未膨胀",
        )
        else -> AliasDiagnosis(
            accepted = false,
            reason = "拒绝动态 activity-alias 膨胀：检测到 $aliasCount 个别名，" +
                "静态快捷方式上限 $STATIC_SHORTCUT_LIMIT 项，不得强开别名列表",
        )
    }

    /** 别名诊断结论：accepted=true 才允许外壳注册；reason 为可回显的诊断文案。 */
    data class AliasDiagnosis(
        val accepted: Boolean,
        val reason: String,
    )
}
