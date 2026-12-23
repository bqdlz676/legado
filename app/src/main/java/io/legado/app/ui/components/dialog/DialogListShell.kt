package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 通用列表弹窗壳（旧 `dialog_recycler_view` 容器重写）。
 *
 * 旧 XML 壳 = 标题栏 + 搜索框 + FastScrollRecyclerView + 加载 / 空态 + 底部按钮行；新架构把这套
 * 镀铬收口到本壳，条目槽由各域弹窗经 [rows] 注入。列表承载用 `LazyColumn`，不再挂旧
 * FastScrollRecyclerView；加载 / 空数据 / 离线三态由 [InkEmptyState] 与文案兜底。
 *
 * 〔去留论证〕旧 `dialog_recycler_view` 是 ViewBinding 时代的复合壳，本身无可独立视觉；
 * 新架构里各域列表弹窗（如关联域 `AssociationImportSheet`）已直接用 LazyColumn + 行控件组合，
 * 本壳只复用镀铬与三态，不复活旧滚动控件。
 *
 * 形参纪律：搜索词 / 三态文案由宿主灌入；条目槽为组合 lambda；不接 Context / ViewModel / DAO。
 *
 * @param title 标题
 * @param searchQuery 搜索关键字
 * @param onSearchQueryChange 搜索关键字变更
 * @param loading 加载中
 * @param isEmpty 条目为空
 * @param emptyMessage 空数据文案
 * @param error 离线 / 错误摘要；非空走离线兜底
 * @param onRetry 离线重试入口；null 时纯提示
 * @param onDismiss 关闭弹窗
 * @param footer 底部按钮行槽
 * @param rows 条目槽（LazyListScope）
 */
@Composable
fun DialogListShell(
    title: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    loading: Boolean,
    isEmpty: Boolean,
    emptyMessage: String,
    error: String?,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
    // LazyListScope 内容是非 @Composable 的 DSL 作用域；rows 只编排 item/items，组合 lambda 由条目槽自承。
    rows: LazyListScope.() -> Unit,
) {
    DialogPanel(modifier = modifier) {
        DialogHeader(title = title, onClose = onDismiss)

        DialogTextField(
            hint = stringResource(R.string.search),
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Box(
            Modifier
                .fillMaxWidth()
                // H-14：列表区设最小 + 最大高度，条目多时 LazyColumn 内部滚动，弹窗不被撑破。
                .heightIn(min = 140.dp, max = 320.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> BasicText(
                    stringResource(R.string.loading),
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                )

                !error.isNullOrBlank() -> InkEmptyState(
                    message = error,
                    offline = true,
                    state = ComponentVisualState.OFFLINE,
                    actionLabel = if (onRetry != null) stringResource(R.string.retry) else null,
                    onAction = onRetry ?: {},
                    modifier = Modifier.fillMaxWidth(),
                )

                isEmpty -> InkEmptyState(
                    message = emptyMessage,
                    state = ComponentVisualState.EMPTY,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows()
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            footer()
        }
    }
}
