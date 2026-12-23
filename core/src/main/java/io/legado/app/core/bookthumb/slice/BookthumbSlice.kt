package io.legado.app.core.bookthumb.slice

/**
 * 书签缩略·切片门面：按阅读进度百分比取中心窗口，贴章首尾，越界钳到全文。
 *
 * 为什么归 core：「进度落在哪段、窗口往哪边贴」是由全文 + 百分比推出的纯规则判定；
 * 本件不读时钟、不读网络、不写库表，可在纯 JVM 下单测。接线层只拿窗口子串去渲染
 * 缩略预览。纯度闸：不 import android / androidx / java.io / java.time /
 * coroutines / 日志 / 随机 / 系统钟。
 *
 * 〔口径冻结〕
 * - 空全文：落 [SliceResult.EmptySource]，不切零长度窗口。
 * - 窗口字符数 ≤ 0：落 [SliceResult.InvalidWindow]，不静默取默认窗口兜底。
 * - 百分比 <0 钳到 0、>100 钳到 100，并在锚点上留痕是否被钳位。
 * - 锚点居中开窗；右端越界先左移贴尾，左端越界再右移贴首；窗口宽于全文时整段返回。
 * - 本件无时间口径：不注入 nowMs，也不读系统钟；同输入两次结论逐位一致。
 */
object BookthumbSlice {

    /**
     * 切片主入口：全文 + 进度百分比 + 窗口字符数，出封闭结论。
     *
     * 分支顺序：空全文闸 → 窗口参数闸 → 锚点定位 → 窗口规划；纯函数，不就地改动入参。
     *
     * @param text 章节全文；空串走 [SliceResult.EmptySource]。
     * @param progressPercent 阅读进度百分比；越界值钳到 [0, 100]。
     * @param windowChars 预览窗口字符数；≤0 走 [SliceResult.InvalidWindow]。
     */
    fun slice(text: String, progressPercent: Double, windowChars: Int): SliceResult {
        // 空集是合法输入：直接落封闭空态，避免下游拿到空子串再判 NPE。
        if (text.isEmpty()) {
            return SliceResult.EmptySource("全文为空：无字符可切窗口。")
        }
        // 窗口长度必须为正：≤0 无法构成区间，不按 1 字符静默兜底。
        if (windowChars <= 0) {
            return SliceResult.InvalidWindow("窗口字符数非正：$windowChars")
        }

        val anchor = AnchorLocator.locate(text.length, progressPercent)
        val window = WindowPlanner.plan(text, anchor, windowChars)
        return SliceResult.Decided(anchor = anchor, window = window)
    }
}
