package io.legado.app.core.text.layout.tapzone

/**
 * 触点意图：左区翻前一页、右区翻后一页、中区唤出菜单；未识别归无动作。
 *
 * 〔为什么 NONE 单列〕点击落区但不触发翻页/菜单的场景（如点在书口留白）需要
 * 与「未命中任何区」在统计口径上分开，上层手势层只认 PREV / NEXT / MENU。
 */
enum class TapIntent {
    PREV,
    NEXT,
    MENU,
    NONE,
    ;

    companion object {
        /**
         * 标签归一：大小写与前后空格不敏感；未识别归 [NONE] 并标 assumed。
         *
         * 〔为什么未知不抛错〕来源标签可能是配置缺项、旧书库脏数据或远端下发值；
         * 内核不允许因脏标签崩页，归 NONE 兜底并留 assumed 痕迹交回放对账。
         */
        fun fromLabel(label: String): Pair<TapIntent, Boolean> = when (label.trim().lowercase()) {
            "prev", "previous", "before" -> PREV to false
            "next", "after" -> NEXT to false
            "menu" -> MENU to false
            "none" -> NONE to false
            else -> NONE to true
        }
    }
}

/**
 * 触点矩形：闭区间 [left, right] × [top, bottom]，单位像素。
 *
 * 〔为什么退化区不参与命中〕right <= left 或 bottom <= top 时面积为零或负，
 * 几何上点不中；硬留进候选会让最近邻兜底把无效区错认成热区，故先剔除再仲裁。
 *
 * @param invalid 几何退化（宽或高非正）或意图标签未识别；退化区不参与命中。
 * @param assumed 意图由未知标签兜底为 NONE，回放时需上报配置缺口。
 */
data class Zone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val intent: TapIntent,
    val invalid: Boolean = right <= left || bottom <= top,
    val assumed: Boolean = false,
) {

    /** 水平跨度；退化区宽度非正，统计平均时不取负值。 */
    val width: Float get() = right - left

    /** 垂直跨度；退化区高度非正。 */
    val height: Float get() = bottom - top

    /** 退化区一律不含点；闭区间含四条边，同边归属由命中仲裁按声明顺序决胜。 */
    fun contains(x: Float, y: Float): Boolean =
        !invalid && x >= left && x <= right && y >= top && y <= bottom

    companion object {
        /**
         * 标签构造：未知意图归 [TapIntent.NONE] 标 assumed；几何退化标 invalid。
         */
        fun fromLabel(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            label: String,
        ): Zone {
            val (intent, assumed) = TapIntent.fromLabel(label)
            val geomInvalid = right <= left || bottom <= top
            return Zone(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                intent = intent,
                invalid = geomInvalid || assumed,
                assumed = assumed,
            )
        }
    }
}
