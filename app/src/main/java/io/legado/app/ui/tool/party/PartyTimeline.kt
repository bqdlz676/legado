package io.legado.app.ui.tool.party

/**
 * D19 四渡赤水时间线纯函数（不引 Android / Compose 类型，普通 JVM 单测可直调）。
 *
 * 职责：输入节点列表 → 去重 + 按渡次 / 日期有序 → 标出带反事实分支的节点。
 * 边界口径：空数据（null / 空表 / 全空白名）返回 [PartyTimelineResult.Empty] 态，绝不返回空列表冒充就绪；
 * 同年同名节点按锚点去重；反事实分支缺失的节点保留在时间线内，只是不进入分支节点表。
 */

/** 时间线装配结果：空态与就绪态显式区分，调用侧不得把空态当就绪渲染。 */
sealed interface PartyTimelineResult {

    /** 无数据 / 数据全空白：上卡走待核空态文案，不留白、不画示例轴线。 */
    data object Empty : PartyTimelineResult

    /**
     * 就绪态。
     *
     * @param nodes 去重有序后的全量节点（含未推演分支的节点）
     * @param branchNodes 其中已挂反事实分支结论的节点子集；顺序与 [nodes] 一致
     */
    data class Ready(
        val nodes: List<PartyCrossingNode>,
        val branchNodes: List<PartyCrossingNode>,
    ) : PartyTimelineResult
}

/**
 * 时间线装配主入口（纯函数）。
 *
 * 去重键：id 非空白时用 id；id 空白退化为 `名字｜日期串`，避免空 id 把不同节点误并。
 * 排序：先按 [PartyCrossingNode.order] 升序；次序相同按 [PartyCrossingNode.dateText] 字典序；
 * order 非法（≤0）排到末尾，不抛异常。
 */
fun organizePartyTimeline(nodes: List<PartyCrossingNode>?): PartyTimelineResult {
    val raw = nodes.orEmpty().filter { it.name.isNotBlank() }
    if (raw.isEmpty()) return PartyTimelineResult.Empty

    val seen = HashSet<String>()
    val deduped = ArrayList<PartyCrossingNode>(raw.size)
    for (node in raw) {
        val key = dedupeKey(node)
        if (seen.add(key)) deduped += node
    }

    val ordered = deduped.sortedWith(
        compareBy<PartyCrossingNode> { if (it.order > 0) it.order else Int.MAX_VALUE }
            .thenBy { it.dateText.orEmpty() },
    )

    val branchNodes = ordered.filter { it.hasCounterfactualBranch }
    return PartyTimelineResult.Ready(nodes = ordered, branchNodes = branchNodes)
}

/** 节点是否已挂反事实分支：文本非空白才算；null / 空白视同未推演。 */
fun hasCounterfactualBranch(node: PartyCrossingNode): Boolean = node.hasCounterfactualBranch

/**
 * 时间线两端日期文案（纯函数）：空白落 [PartySpecs.pendingYearText]，不显示示例年份；
 * 两端同日 / 同串只落一个文案。返回 `(左端, 右端)`。
 */
fun partyTimelineSpan(nodes: List<PartyCrossingNode>): Pair<String, String> {
    val ordered = nodes.filter { it.name.isNotBlank() }
    if (ordered.isEmpty()) return PartySpecs.pendingYearText to PartySpecs.pendingYearText
    val start = ordered.first().dateText?.trim().orEmpty().ifBlank { PartySpecs.pendingYearText }
    val end = ordered.last().dateText?.trim().orEmpty().ifBlank { PartySpecs.pendingYearText }
    return start to end
}

/** 去重键：优先 id；id 空白退化到名字 + 日期，防止空 id 误并。 */
private fun dedupeKey(node: PartyCrossingNode): String {
    val id = node.id.trim()
    if (id.isNotBlank()) return "id::$id"
    return "name::${node.name.trim()}::${node.dateText.orEmpty().trim()}"
}

/**
 * D19 · 百年双线时间轴（清单 D19 ①：底部金线 1921—2021，上行暖金 CPC 事件，
 * 下行铜色国际共运；左右滑切年，点事件半屏 Sheet 显示背景 + 来源标注）。
 *
 * 本层只做装载 / 分流 / 分组；按条目自带 `line` 位分流，缺省归 CPC。
 */
object PartyTimeline {

    const val YEAR_FLOOR = 1921
    const val YEAR_CEIL = 2021

    data class Bundle(
        val events: List<PartyEvent>,
        val rejected: Int,
    )

    fun parse(rawEvents: List<Any?>): Bundle {
        val events = mutableListOf<PartyEvent>()
        var rejected = 0
        rawEvents.forEach { raw ->
            val ev = PartyEvent.fromMap(raw as? Map<String, Any?> ?: return@forEach)
            if (ev == null) { rejected++; return@forEach }
            if (ev.year !in YEAR_FLOOR..YEAR_CEIL) { rejected++; return@forEach }
            events.add(ev)
        }
        return Bundle(events, rejected)
    }

    /** 按年份升序分组，供左右滑切年取本年条目。 */
    fun byYear(events: List<PartyEvent>): Map<Int, List<PartyEvent>> =
        events.groupBy { it.year }.toSortedMap()

    /** 单线分流：上行 CPC / 下行国际共运。 */
    fun byLine(events: List<PartyEvent>, line: EventLine): List<PartyEvent> =
        events.filter { it.line == line }
}
