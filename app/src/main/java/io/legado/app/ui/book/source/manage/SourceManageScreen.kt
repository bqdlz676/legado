package io.legado.app.ui.book.source.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.InkToastHost
import io.legado.app.ui2.emptystate.EmptyStateVariants
import io.legado.app.ui2.emptystate.EmptyVariant
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 书源管理页宿主动作（Activity 实现）。
 *
 * 只读壳口径：界面只展示「书源 · N 个可用」清单与左滑删除；新增 / 编辑 / 导入 / 导出 /
 * 分享 / 校验等手动表单不再进入可见 shell。下列回调为兼容旧半屏接线保留，可见层不触发。
 */
interface SourceManageActions {
    fun onBack()
    fun onAddSource()
    fun onAddJsSource()
    fun onImportLocal()
    fun onImportOnline(url: String?)
    fun onImportQr()
    fun onEdit(source: BookSourcePart)
    fun onDebug(source: BookSourcePart)
    fun onSearch(source: BookSourcePart)
    fun onLogin(source: BookSourcePart)
    fun onExport(selection: List<BookSourcePart>)
    fun onShare(selection: List<BookSourcePart>)
    fun onCheckSource(keyword: String)
    fun onShowCheckConfig()
    fun onHelp()
    fun onCopyText(text: String)
    fun onPassphraseShare(url: String)
    fun onStopCheck()
}

/**
 * 落文 · 书源只读清单页（零操作壳）。
 *
 * 展示口径对齐规格：顶部「书源 · N 个可用」；每行书源名称 + 可用状态点（金=可用 / 灰=不可用）；
 * 左滑删除；不展示规则代码，不出现手动新增 / 编辑表单。书源由 [SourcePackageBootstrap] 自动拉取、
 * 导入、启用，用户只做「看、删」两件事。
 *
 * 边界兜底：首屏加载、空库、失败重试均有明确文案；列表来自 DB Flow，回落即重订阅，不留空白态。
 */
@Composable
fun SourceManageScreen(
    state: SourceManageUiState,
    vm: SourceManageViewModel,
    actions: SourceManageActions,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    val availableCount = state.items.count { it.enabled }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase)),
    ) {
        Column(Modifier.fillMaxSize()) {
            HeaderBar(availableCount = availableCount, onBack = actions::onBack)

            Box(Modifier.weight(1f)) {
                when {
                    state.loading -> LoadingBody()
                    state.items.isEmpty() -> EmptyBody(state)
                    else -> SourceList(state, vm)
                }
            }
        }

        InkToastHost(
            toasts = state.toasts,
            modifier = Modifier.align(Alignment.BottomCenter),
            onDismiss = { vm.dismissToast(it.id) },
        )
    }
}

// ───────────────────────────── 顶栏 ─────────────────────────────

@Composable
private fun HeaderBar(availableCount: Int, onBack: () -> Unit) {
    val palette = LocalSkin.current.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderButton(label = "←", onClick = onBack)
            Spacer(Modifier.width(8.dp))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.book_source_manage_title),
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = 19.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.weight(1f),
            )
            androidx.compose.foundation.text.BasicText(
                text = "书源 · $availableCount 个可用",
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

@Composable
private fun HeaderButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 20.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

// ───────────────────────────── 列表 ─────────────────────────────

@Composable
private fun SourceList(state: SourceManageUiState, vm: SourceManageViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    ) {
        items(state.items, key = { it.bookSourceUrl }) { source ->
            SourceManageRow(
                source = source,
                onDelete = { vm.delete(listOf(source)) },
            )
        }
    }
}

@Composable
private fun LoadingBody() {
    val palette = LocalSkin.current.palette
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            InkLoadingDots()
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.loading),
                style = TextStyle(
                    color = Color(palette.textTertiary),
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
        }
    }
}

@Composable
private fun EmptyBody(state: SourceManageUiState) {
    when {
        state.error != null -> EmptyStateVariants(
            variant = EmptyVariant.Unavailable,
            description = state.error,
            actionLabel = "",
            onAction = null,
        )

        else -> EmptyStateVariants(
            variant = EmptyVariant.FirstRun,
            description = stringResource(R.string.source_empty_all),
            actionLabel = "",
            onAction = null,
        )
    }
}
