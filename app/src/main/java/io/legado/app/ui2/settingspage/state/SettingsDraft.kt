package io.legado.app.ui2.settingspage.state

import kotlin.math.roundToInt

/**
 * 设置草稿：在只读 [origin] 之上维护一份可撤销的本地改动副本。
 *
 * 语义边界：
 *  - 所有变更先落草稿，不回写原始分组；保存动作由上层显式触发。
 *  - 未知 id、形态不符、越界选择一律拒绝并返回 false，不抛异常、不留脏值。
 *  - 滑杆先夹到 min..max，再按 step 取整；step ≤ 0 视为连续模式。
 *  - [changed] 按 [origin] 的分组 / 条目顺序输出，只列与原值不同的条目。
 */
class SettingsDraft(private val origin: List<SettingGroup>) {

    /** 平铺后的条目快照，顺序即 [changed] 的输出顺序。 */
    private val items: List<SettingItem> = origin.flatMap { it.items }

    private val byId: Map<String, SettingItem> = items.associateBy { it.id }

    /** 原始值快照，用于脏判断与 [revert] 对照。 */
    private val originValue: Map<String, Any> = items.associate { it.id to initialOf(it) }

    /** 待保存改动：id -> 当前草稿值；无条目即未改动。 */
    private val edits: MutableMap<String, Any> = mutableMapOf()

    private fun initialOf(item: SettingItem): Any = when (val k = item.kind) {
        is SettingKind.Toggle -> k.on
        is SettingKind.Slider -> k.value
        is SettingKind.Choice -> k.selected
        is SettingKind.Plain -> k.value
    }

    /** 翻转开关；条目不存在或不是 Toggle 返回 false。 */
    fun toggle(id: String): Boolean {
        val item = byId[id] ?: return false
        val kind = item.kind as? SettingKind.Toggle ?: return false
        val next = !kind.on
        edits[id] = next
        return true
    }

    /**
     * 写入滑杆值：先夹到 [min]..[max]，再按 [step] 四舍五入取整并二次夹回区间。
     * 条目不存在或不是 Slider 返回 false。
     */
    fun setSlider(id: String, v: Float): Boolean {
        val item = byId[id] ?: return false
        val kind = item.kind as? SettingKind.Slider ?: return false
        val clamped = v.coerceIn(kind.min, kind.max)
        val stepped = if (kind.step > 0f) {
            val scaled = (clamped / kind.step).roundToInt() * kind.step
            scaled.toFloat().coerceIn(kind.min, kind.max)
        } else {
            clamped
        }
        edits[id] = stepped
        return true
    }

    /** 选择选项下标；[idx] 落在 0..options.lastIndex 之外返回 false。 */
    fun choose(id: String, idx: Int): Boolean {
        val item = byId[id] ?: return false
        val kind = item.kind as? SettingKind.Choice ?: return false
        if (idx !in kind.options.indices) return false
        edits[id] = idx
        return true
    }

    /** 是否存在与原值不同的待保存改动；缺席编辑（未触碰的条目）视为未改，不参与比较。 */
    fun isDirty(): Boolean = items.any { item ->
        val edit = edits[item.id]
        edit != null && originValue[item.id] != edit
    }

    /** 撤销全部草稿改动，回到原始分组状态。 */
    fun revert() {
        edits.clear()
    }

    /**
     * 待保存改动清单：id -> 新值人读文本，顺序与 [origin] 平铺顺序一致。
     * Toggle 出「开 / 关」，Choice 出选项文案，Slider 出步进后的数值文本，
     * Plain 永不出现（只读条目不进草稿）。
     */
    fun changed(): List<Pair<String, String>> = items.mapNotNull { item ->
        val current = edits[item.id] ?: return@mapNotNull null
        val original = originValue[item.id]
        if (current == original) return@mapNotNull null
        item.id to describe(item, current)
    }

    private fun describe(item: SettingItem, value: Any): String = when (val k = item.kind) {
        is SettingKind.Toggle -> if (value as Boolean) "开" else "关"
        is SettingKind.Slider -> formatSlider(value as Float)
        is SettingKind.Choice -> k.options.getOrElse(value as Int) { k.selected.toString() }
        is SettingKind.Plain -> k.value
    }

    private fun formatSlider(v: Float): String {
        // 步进值通常是 .5 / .25 这类短小数；两位小数去掉尾随零，避免出现 0.2500。
        val text = String.format("%.2f", v)
        return text.trimEnd('0').trimEnd('.')
    }
}
