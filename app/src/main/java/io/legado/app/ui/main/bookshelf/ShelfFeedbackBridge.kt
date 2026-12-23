package io.legado.app.ui.main.bookshelf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.legado.app.core.feedback.NegativeReason
import io.legado.app.help.feedback.NegativeFeedbackStore

/**
 * NAV-NEG-01 书架长按负反馈 · 展示层到本地册的桥接件。
 *
 * 分工划界：
 *  - 动作半屏 [ShelfCardActionSheet] 只陈列动作与回传条目，不直连 SP；登记 / 撤销 / 生效判定
 *    经本桥落 [NegativeFeedbackStore]（内核裁决 + Gson/SP 序列化），不联网、不写公开书评。
 *  - 书键取 [ShelfBookUi.id]（bookUrl 或书名作者归一值）；空键回落不入库，册坏值由存储件兜底。
 *  - 三枚回调恒非空；半屏层再按自身可空入参决定「不再推荐」行与撤销入口是否进场。
 *
 * 二阶影响：同一本书换原因由内核覆盖，撤销条目留档不物理删除；推荐流降权消费仍归
 * [NegativeFeedbackStore.filterSuppressed]，本桥只负责长按入口的登记 / 撤销 / 生效查询。
 */
data class ShelfFeedbackCallbacks(
    /** 选定原因后登记负反馈；条目 + 原因回传。 */
    val onFeedback: (ShelfBookUi, NegativeReason) -> Unit,
    /** 撤销已生效负反馈；条目留档。 */
    val onUndo: (ShelfBookUi) -> Unit,
    /** 查询条目是否已有生效中的负反馈；供原因半屏决定撤销入口。 */
    val isSuppressed: (ShelfBookUi) -> Boolean,
)

/**
 * 组合态持有负反馈桥；Context 随组合帧读取，回调内复用存储件内存态缓存，不另建第二份册。
 */
@Composable
fun rememberShelfFeedbackBridge(): ShelfFeedbackCallbacks {
    val context = LocalContext.current
    return remember(context) {
        ShelfFeedbackCallbacks(
            onFeedback = { book, reason ->
                val key = book.id.trim()
                if (key.isNotEmpty()) {
                    NegativeFeedbackStore.record(context, key, reason, System.currentTimeMillis())
                }
            },
            onUndo = { book ->
                val key = book.id.trim()
                if (key.isNotEmpty()) {
                    NegativeFeedbackStore.revoke(context, key, System.currentTimeMillis())
                }
            },
            isSuppressed = { book ->
                val key = book.id.trim()
                key.isNotEmpty() && NegativeFeedbackStore.isSuppressed(context, key)
            },
        )
    }
}
