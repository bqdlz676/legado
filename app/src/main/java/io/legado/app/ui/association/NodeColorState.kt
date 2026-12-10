package io.legado.app.ui.association

/**
 * WB94 · 人物关系图节点分组着色与图例状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图节点按分组键着色后，状态在「未请求 → 已着色 / 全未分组 / 入口拒绝」之间
 * 有四条出口。若用一个可变配色映射加可空错误串，边界会藏进可空字段；本件把每条出口钉成
 * sealed 分支，已着色态携带图例与复用次数，全未分组态携带默认档与节点数，拒绝态携带原因码
 * 与留痕身份，消费方按态穷尽分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义节点/归属/图例模型、四态、事件、拒绝原因码与集中阈值；分组键字典序分配、
 * 超档循环复用、图例计数与稳定排序见 [NodeColorAssigner]。色值 Long 换算、画布描色与图例
 * 绘制归视觉层另单，本件只出色档键快照，不持有任何 ARGB 值。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/**
 * 待着色节点：身份 [id] + 分组键 [groupKey]。
 *
 * [groupKey] 传入后由分配器 trim 归一；trim 后为空白的节点归入默认档，不建立独立图例分组。
 * [id] 必须非空且不重复，重复身份在入口被拒，不静默挂成同色重影。
 */
data class ColorNode(
    /** 节点身份；接入层去重与排序规则不在本件内。 */
    val id: String,
    /** 分组键原文；归一化口径归分配器。 */
    val groupKey: String,
)

/**
 * 单节点着色归属（不可变快照）：节点 [id]、归一后分组键 [groupKey] 与命中色档键 [slotKey]。
 *
 * [slotKey] 恒为调色板内在册键；视觉层按键回查冻结色 token，本件不内联任何色值。
 */
data class ColorAssignment(
    val id: String,
    val groupKey: String,
    val slotKey: String,
)

/**
 * 图例条目：分组键 [groupKey]、色档键 [slotKey] 与组内节点数 [nodeCount]。
 *
 * 同一分组键的节点合并为一条；条目按分组键字典序稳定输出，不依赖输入顺序与 hash 序。
 * 归默认档的节点分组键记为 [NodeColorLimits.DEFAULT_GROUP_KEY]（空串），排序列首。
 */
data class LegendEntry(
    val groupKey: String,
    val slotKey: String,
    val nodeCount: Int,
)

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 着色入口拒绝原因码：与 [NodeColorState.Rejected] 分支一一对应，供上层按码提示，
 * 不靠匹配字符串猜状态。
 */
enum class ColorRejectReason {

    /** 节点 id 重复，身份消歧失败；重复 id 集合随拒绝态留痕。 */
    DUPLICATE_NODE_ID,

    /** 调色板为空（档数 0），或默认档键不在调色板内，无可用归属档。 */
    EMPTY_PALETTE,

    /** 显式重着色事件携带的分组键 trim 后为空白，无法归属在册分组。 */
    BLANK_GROUP_KEY,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 分组着色集中阈值：调色板档数、默认档键与默认分组标记只在此处出现一次，改口径只改本对象，
 * 分配器与测试都回源这里。
 *
 * 色档键口径（W21 锚规格）：六档全部取冻结 12 色 token 的在册前景色键，键名与
 * `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt` 常量一一对应，
 * 禁在本件自造色值或派生新色；本件只持有键名串，Long ARGB 由视觉层回查。
 */
object NodeColorLimits {

    /**
     * 调色板档数兜底值：规格未给关系图分组着色的档数条目。
     *
     * 兜底理由：`docs/路线-D15-现代小说人物关系.md:143` 只定节点暖金 / 铜边 / 朱砂敌对的
     * 单点视觉口径，未列分组配色档数；`docs/契约-设计token.json` 冻结 12 色 token 中可作
     * 节点分组前景色的在册色共六枚（暖金、朱砂、石青、古铜、茶褐、灰褐），故档数取 6，
     * 与下档清单一一对应；超档分组循环复用，复用次数随已着色态回报，不静默截断。
     */
    const val PALETTE_SLOT_COUNT: Int = 6

    /**
     * 默认档键：未分组（分组键空白）节点统一归此档。
     *
     * 取在册灰褐 token 键 `text_tertiary`（ComponentPalette.kt:34，辅助 / 占位灰褐）；
     * 中性灰褐与在册五枚前景色区分，不抢分组色视觉。默认档键必须在 [DEFAULT_PALETTE_SLOTS]
     * 内，否则入口按 [ColorRejectReason.EMPTY_PALETTE] 拒绝。
     */
    const val DEFAULT_SLOT_KEY: String = "text_tertiary"

    /**
     * 默认分组标记：归默认档节点在图例中的分组键占位（空串）。
     *
     * 非空分组键不允许等于本标记；空串在字典序中排最前，图例顺序由此确定。
     */
    const val DEFAULT_GROUP_KEY: String = ""

    /**
     * 固定调色板档键有序清单：次序即首见分配次序，写死不依赖 hash 序。
     *
     * 键名回源（ComponentPalette.kt 行号）：
     * 1. `brand_gold` 暖金 BRAND_GOLD:40；2. `text_accent` 朱砂 TEXT_ACCENT:37；
     * 3. `stone_blue` 石青 STONE_BLUE:59；4. `brand_copper` 古铜 BRAND_COPPER:43；
     * 5. `text_secondary` 茶褐 TEXT_SECONDARY:31；6. `text_tertiary` 灰褐 TEXT_TERTIARY:34。
     */
    val DEFAULT_PALETTE_SLOTS: List<String> = listOf(
        "brand_gold",
        "text_accent",
        "stone_blue",
        "brand_copper",
        "text_secondary",
        "text_tertiary",
    )
}

// ─────────────────────────── 四态 ───────────────────────────

/**
 * 分组着色状态机四态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 任何着色结果都携带归属快照或拒绝留痕；改分组 / 换调色板不丢上一次合法结果，拒绝态同样
 * 保留被拒节点的身份线索，便于上层提示与重试。
 */
sealed class NodeColorState {

    /** 尚未发起着色请求；重置后回到本态，不携带任何归属快照。 */
    object Idle : NodeColorState()

    /**
     * 已着色：至少一个非空分组，分组已分配色档，图例与复用次数随态携带。
     *
     * @property assignments 全部节点归属快照；次序与输入一致，供上层按 id 回查。
     * @property legend 图例条目；按分组键字典序稳定排列，每条带组内节点数。
     * @property reuseCount 超档复用次数：分组数超调色板档数时，循环复用既有档位的分组条数
     * （= max(0, 非空分组数 − 档数)）；未超档恒为 0，复用不静默。
     */
    data class Colored(
        val assignments: List<ColorAssignment>,
        val legend: List<LegendEntry>,
        val reuseCount: Int,
    ) : NodeColorState()

    /**
     * 全未分组：全部节点分组键 trim 后为空白，统一归入默认档；不产生多分组图例。
     *
     * @property assignments 全部节点归属快照；色档键恒为 [defaultSlotKey]。
     * @property defaultSlotKey 实际命中的默认档键。
     * @property nodeCount 归默认档的节点条数（恒 = assignments.size）。
     */
    data class Ungrouped(
        val assignments: List<ColorAssignment>,
        val defaultSlotKey: String,
        val nodeCount: Int,
    ) : NodeColorState()

    /**
     * 入口拒绝：输入校验未通过，不改写任何已生效归属；原因码 [reason] 与说明 [detail] 留痕。
     *
     * @param reason 拒绝原因码，与 [ColorRejectReason] 一一对应。
     * @param detail 人读说明，供日志 / 提示；不含节点展示字段。
     * @param duplicateIds 重复节点 id 留痕；仅 [ColorRejectReason.DUPLICATE_NODE_ID] 非空。
     */
    data class Rejected(
        val reason: ColorRejectReason,
        val detail: String,
        val duplicateIds: Set<String> = emptySet(),
    ) : NodeColorState()
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 着色事件：宿主向状态机提交的输入；归约规则见 [NodeColorAssigner]。
 */
sealed class NodeColorEvent {

    /**
     * 整批着色请求：对 [nodes] 全量分配色档；空白分组键归一到默认档，重复 id / 空调色板
     * 等非法输入落拒绝态。
     */
    data class ColorNodes(val nodes: List<ColorNode>) : NodeColorEvent()

    /**
     * 单节点显式重着色：把 [nodeId] 改挂到 [groupKey] 分组；分组键空白按
     * [ColorRejectReason.BLANK_GROUP_KEY] 拒绝，不归默认档（显式录入口径，防空标签静默挂色）。
     */
    data class RecolorNode(val nodeId: String, val groupKey: String) : NodeColorEvent()

    /** 重置：清空归属快照与图例，回到 [NodeColorState.Idle]。 */
    object Reset : NodeColorEvent()
}
