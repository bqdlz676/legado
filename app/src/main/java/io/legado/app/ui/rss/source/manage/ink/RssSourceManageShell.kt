package io.legado.app.ui.rss.source.manage.ink

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssOfflineBanner
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.formatUpdateTime
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssDivider
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 订阅源管理 Compose 新壳。
 *
 * 书卷式条目：书脊 + 源名 + 分组 / 更新时间；右侧动作点进入编辑，启用态以暖金小点标注。
 * 顶部动作槽：新增 / 导入（本地 / 在线 / 二维码）/ 分组管理 / 导入默认源 / 刷新。批量多选、
 * 导出分享等进阶动作沿用宿主旧控制器，本轮壳内未复制其选择态（见交付报告）。
 *
 * 接线：列表与动作回调交宿主 ViewModel / DAO；壳内不复制源数据状态。行内动作承接旧
 * `RssSourceAdapter.CallBack`：置顶 / 置底 / 上移 / 下移（相对排序）/ 启停 / 编辑 / 删除；
 * 刷新回流当前过滤条件；多选计数徽标在新壳无对应选择态元素（见交付报告）。
 */
@Composable
fun RssSourceManageShell(
    sources: List<RssSource>,
    loading: Boolean,
    errorMessage: String?,
    offline: Boolean,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onGroupManage: () -> Unit,
    onImportDefault: () -> Unit,
    onEdit: (RssSource) -> Unit,
    onToggleEnable: (RssSource) -> Unit,
    onTop: (RssSource) -> Unit,
    onBottom: (RssSource) -> Unit,
    onMove: (RssSource, Boolean) -> Unit,
    onDelete: (RssSource) -> Unit,
    onReload: () -> Unit,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(rssPaper),
    ) {
        ManageTopBar(
            query = query,
            onQueryChange = { query = it; onQueryChange(it) },
            onAdd = onAdd,
            onImportLocal = onImportLocal,
            onImportOnline = onImportOnline,
            onImportQr = onImportQr,
            onGroupManage = onGroupManage,
            onImportDefault = onImportDefault,
            onReload = onReload,
        )
        if (sources.isNotEmpty()) {
            // 本地源流已有条目：离线 / 错误只出顶部轻提示条，源列表照常渲染滚动。
            if (offline) RssOfflineBanner(onRetry = onRetry)
            errorMessage?.let { RssErrorBanner(message = it, onRetry = onRetry) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                verticalArrangement = Arrangement.spacedBy(rssGap),
            ) {
                items(sources, key = { it.sourceUrl }) { source ->
                    ManageRow(
                        source = source,
                        onEdit = { onEdit(source) },
                        onToggleEnable = { onToggleEnable(source) },
                        onTop = { onTop(source) },
                        onBottom = { onBottom(source) },
                        onMove = { up -> onMove(source, up) },
                        onDelete = { onDelete(source) },
                    )
                }
            }
        } else {
            when {
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                !loading -> RssEmptyState(
                    title = "暂无订阅源",
                    subtitle = "新增订阅源，或从规则 / 默认源导入",
                    actionLabel = "新增",
                    onAction = onAdd,
                    modifier = Modifier.fillMaxSize(),
                )
                // 加载中且列表为空：铺与正式条目同构的骨架行占位，避免提前弹出空态、也不留空容器。
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                    verticalArrangement = Arrangement.spacedBy(rssGap),
                ) {
                    items(5) { ManageRowSkeleton() }
                }
            }
        }
    }
}

/** 管理页顶栏：搜索框 + 一行动作键。 */
@Composable
private fun ManageTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onGroupManage: () -> Unit,
    onImportDefault: () -> Unit,
    onReload: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(rssSurface).padding(rssGap)) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssInk),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(rssCardRadius))
                .background(rssPaper)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索订阅源",
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssTertiary),
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ManageAction("新增", onAdd)
            ManageAction("本地导入", onImportLocal)
            ManageAction("在线导入", onImportOnline)
            ManageAction("扫码", onImportQr)
            ManageAction("分组", onGroupManage)
            ManageAction("默认源", onImportDefault)
            ManageAction("刷新", onReload)
        }
    }
}

/** 顶栏动作键：绢帛描边圆角，暖金字。 */
@Composable
private fun ManageAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(rssPaper)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssGold),
        )
    }
}

/** 管理条目：书脊 + 源名 + 元信息；主行动作编辑 / 启停 / 删除，次行承接置顶 / 置底 / 上移 / 下移。 */
@Composable
private fun ManageRow(
    source: RssSource,
    onEdit: () -> Unit,
    onToggleEnable: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onMove: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = source.sourceName.ifBlank { source.sourceUrl },
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
                )
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = formatUpdateTime(source.lastUpdateTime),
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
                )
            }
            if (source.enabled) RssGoldDotCompat()
            Spacer(Modifier.width(8.dp))
            ManageAction("编辑", onEdit)
            ManageAction(if (source.enabled) "停用" else "启用", onToggleEnable)
            ManageAction("删除", onDelete)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            ManageAction("置顶", onTop)
            ManageAction("置底", onBottom)
            ManageAction("上移", { onMove(true) })
            ManageAction("下移", { onMove(false) })
        }
    }
}

/** 骨架占位行：加载态与正式 [ManageRow] 同构（书脊 + 标题条 + 元信息条），墨色 8% 透分隔色画条。 */
@Composable
private fun ManageRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Box(
                Modifier
                    .fillMaxWidth(0.6f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(rssDivider),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .width(80.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(rssDivider),
            )
        }
    }
}

/** 暖金小点复用：避免跨包引用 kit 内私有组件，这里按同口径画一颗。 */
@Composable
private fun RssGoldDotCompat() {
    Box(Modifier.width(7.dp).height(7.dp).clip(RoundedCornerShape(50)).background(rssGold))
}
