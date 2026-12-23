package io.legado.app.core.bookthumb.slice

/**
 * 窗口规划器：以锚点为中心取定长窗口，贴章首 / 贴章尾，越界钳到全文。
 *
 * 为什么独立成件：窗口平移与边界钳位是纯区间变换，与锚点定位解耦；本件可单独
 * 断言「居中窗口、贴首、贴尾、宽于全文」四类区间，定位件改坏不会波及区间规则。
 */
internal object WindowPlanner {

    /**
     * 排窗口区间并切子串。
     *
     * 平移顺序固定：先处理右端越界（整体左移贴尾），再处理左端越界（整体右移贴首）；
     * 顺序写死是为了同输入两次落在同一区间，避免平移先后不同导致区间漂移。
     * 窗口宽于全文时两端同时贴边，最终区间再统一钳到 [0, 全文长度]，不出现负下标。
     *
     * @param text 全文；非空（空态由门面件先行拦截）。
     * @param anchor 定位锚点。
     * @param windowChars 窗口字符数；>0（非法值由门面件先行拦截）。
     */
    fun plan(text: String, anchor: SliceAnchor, windowChars: Int): SliceWindow {
        val len = text.length
        val half = windowChars / 2

        // 以锚点为中心：左半窗给 half 个字符，右半窗取余下槽位，中心两侧不必严格等分。
        var start = anchor.charIndex - half
        var end = start + windowChars

        // 右端越界：窗口整体左移，右端贴章尾；左端随之进入合法区间。
        if (end > len) {
            val overflow = end - len
            start -= overflow
            end = len
        }
        // 左端越界：窗口整体右移，左端贴章首；右端若仍有余量随之右移。
        if (start < 0) {
            val underflow = -start
            end += underflow
            start = 0
        }

        // 最终钳位：双保险，保证区间恒在全文内，短文本退化为整段全文。
        start = start.coerceIn(0, len)
        end = end.coerceIn(start, len)

        return SliceWindow(
            text = text.substring(start, end),
            start = start,
            end = end,
            headSnapped = start == 0,
            tailSnapped = end == len,
        )
    }
}
