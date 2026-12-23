package io.legado.app.core.bookthumb.trim

/**
 * 书签缩略·裁切门面：裁首尾空白与标点，成对引号保留，全裁空回退原句。
 *
 * 为什么归 core：「哪些首尾字符该去、引号该不该留」是纯文本规则判定；本件不读
 * 时钟、不读网络、不写库表，可在纯 JVM 下单测。纯度闸：不 import android /
 * androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟。
 *
 * 〔口径冻结〕
 * - 原文为空：落 [TrimResult.EmptySource]，不出空串成品。
 * - 空白先裁、标点后裁；成对开 / 闭引号整体保留，内侧标点照常裁。
 * - 不配对的孤立引号按标点裁掉并在状态上留痕；全裁空时成品回退原句，标记 fallback。
 * - 本件无时间口径：不注入 nowMs，也不读系统钟；同输入两次结论逐位一致。
 */
object BookthumbTrim {

    /**
     * 裁切主入口：原文 + 隐式规则表，出封闭结论。
     *
     * 分支顺序：空原文闸 → 裁切流程；纯函数，不就地改动入参。
     *
     * @param text 待裁切原文；空串走 [TrimResult.EmptySource]。
     */
    fun trim(text: String): TrimResult {
        // 空集是合法输入：直接落封闭空态，避免下游拿到空成品再判 NPE。
        if (text.isEmpty()) {
            return TrimResult.EmptySource("原文为空：无字符可裁切。")
        }
        val outcome = TrimProcessor.process(text)
        return TrimResult.Trimmed(outcome)
    }
}
