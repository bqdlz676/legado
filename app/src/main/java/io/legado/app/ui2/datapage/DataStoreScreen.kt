package io.legado.app.ui2.datapage

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.pack.PackProgress
import io.legado.app.help.data.PackRow
import io.legado.app.help.data.PackRuntime
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import kotlinx.coroutines.launch

/**
 * 数据馆整页骨架：顶栏 + 汇总条 + 缺数据提示 + 包列表 + 底部操作，四态齐全。
 *
 * 状态口径：首启拉一次 [PackRuntime.rows]；下载 / 导入 / 卸载后回读刷新。
 * 进度订阅 [PackRuntime.progress]，按 packId 对齐到对应行；失败结论优先展示本次操作
 * 返回文案，其次回落 [PackRuntime.lastError]。所有颜色取自 `LocalSkin.current.palette`。
 */
@Composable
fun DataStoreScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 定向进入的目标片（阅读页缺语料提示跳来）；null 表示普通进入，不滚动。 */
    focusPackId: String? = null,
) {
    val spec = LocalSkin.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<DataStoreState>(DataStoreState.Loading) }
    var notice by remember { mutableStateOf<String?>(null) }
    val progress by PackRuntime.progress.collectAsState()

    // 待导入的包：文件选择器回调回来时按这个 packId 交安装器校验摘要与成员。
    var pendingImportPackId by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val packId = pendingImportPackId
        pendingImportPackId = null
        if (uri == null || packId == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching { PackRuntime.importLocal(packId, uri) }
            notice = result.getOrElse { it.message ?: "导入失败" }
            refresh()
        }
    }

    /** 回读清单：清单装配异常落到错误态，不抛穿透、不留空白。 */
    fun refresh() {
        val rows = runCatching { PackRuntime.rows() }.getOrElse {
            state = DataStoreState.Error(it.message ?: "读取数据包清单失败")
            return
        }
        state = if (rows.isEmpty()) DataStoreState.Empty else DataStoreState.Ready(rows)
    }

    LaunchedEffect(Unit) { refresh() }

    /** 打开 zip 选择器：选定后按当前行交本地导入链路。 */
    fun launchImport(row: PackRow) {
        pendingImportPackId = row.packId
        picker.launch(ZIP_MIME_TYPES)
    }

    Column(
        modifier
            .background(Color(spec.palette.paperBase))
            .fillMaxSize(),
    ) {
        DataStoreTopBar(title = "数据馆", onBack = onBack)
        when (val current = state) {
            DataStoreState.Loading -> DataStoreSkeleton()
            is DataStoreState.Ready -> ReadyContent(
                rows = current.rows,
                progress = progress,
                notice = notice,
                onToggleChosen = { row ->
                    PackRuntime.setChosen(row.packId, !row.chosen)
                    refresh()
                },
                onUninstall = { row ->
                    PackRuntime.uninstall(row.packId)
                    refresh()
                },
                onImport = ::launchImport,
                onRefresh = ::refresh,
                onDownloadSelected = {
                    scope.launch {
                        notice = PackRuntime.runOnce()
                        refresh()
                    }
                },
            )
            DataStoreState.Empty -> EmptyBody(onRetry = ::refresh)
            is DataStoreState.Error -> ErrorBody(msg = current.msg, onRetry = ::refresh)
        }
    }
}

/** 就绪态主体：汇总条 + 缺数据说明 + 结论横幅 + 包列表 + 底部操作条。 */
@Composable
private fun ReadyContent(
    rows: List<PackRow>,
    progress: PackProgress?,
    notice: String?,
    onToggleChosen: (PackRow) -> Unit,
    onUninstall: (PackRow) -> Unit,
    onImport: (PackRow) -> Unit,
    onRefresh: () -> Unit,
    onDownloadSelected: () -> Unit,
) {
    val missingCount = rows.count { it.missing }
    val installedCount = rows.count { it.installed }
    val totalBytes = rows.sumOf { it.bytes.coerceAtLeast(0L) }
    val banner = notice ?: PackRuntime.lastError

    Column(Modifier.fillMaxSize()) {
        SummaryBar(
            installed = installedCount,
            total = rows.size,
            missing = missingCount,
            bytes = totalBytes,
        )

        if (missingCount > 0) {
            MissingNotice(count = missingCount)
        }
        if (!banner.isNullOrBlank()) {
            NoticeBanner(msg = banner)
        }

        // 定向进入：等列表有数据后滚到目标片一次。只认「进入时的目标片」与「列表就绪」两个键，
        // 不依赖用户滚动，避免每次重组把用户手指滑到的位置拽回去。
        val listState = rememberLazyListState()
        LaunchedEffect(focusPackId, state) {
            val ready = state as? DataStoreState.Ready ?: return@LaunchedEffect
            val target = focusPackId ?: return@LaunchedEffect
            val index = ready.rows.indexOfFirst { it.packId == target }
            if (index >= 0) listState.scrollToItem(index)
        }

        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            items(rows, key = { it.packId }) { row ->
                DataPackCard(
                    row = row,
                    progress = progress,
                    onToggleChosen = { onToggleChosen(row) },
                    onUninstall = { onUninstall(row) },
                    onImport = { onImport(row) },
                )
            }
        }

        BottomBar(onRefresh = onRefresh, onDownloadSelected = onDownloadSelected)
    }
}

/** 汇总条：已装 / 缺数据 / 总体积三张磨砂小卡，横排等宽。 */
@Composable
private fun SummaryBar(installed: Int, total: Int, missing: Int, bytes: Long) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SummaryCard("已装", "$installed / $total", Modifier.weight(1f))
        SummaryCard("缺数据", missing.toString(), Modifier.weight(1f))
        SummaryCard("体积", humanReadableBytes(bytes), Modifier.weight(1f))
    }
}

/** 单张汇总小卡：磨砂底 + 大字数值 + 小字标签，口径同统计页汇总卡。 */
@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier) {
    val spec = LocalSkin.current
    Column(
        modifier
            .frostedGlass(spec)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp * spec.type.scale),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 20.sp * spec.type.scale,
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
    }
}

/** 缺数据顶部说明：解释缺件来源——本地资产读取时命中的成员片未安装。 */
@Composable
private fun MissingNotice(count: Int) {
    val spec = LocalSkin.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        BasicText(
            text = "部分功能当前缺少数据：这些功能需要先安装对应的数据包（共 $count 包待补）。",
            style = TextStyle(color = Color(spec.palette.warn), fontSize = 12.sp),
        )
    }
}

/** 操作结论横幅：下载 / 导入 / 卸载的返回文案；无结论时不占位。 */
@Composable
private fun NoticeBanner(msg: String) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(Color(spec.palette.surfaceOverlay), RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        BasicText(
            text = msg,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
        )
    }
}

/** 底部操作条：重新载入回读清单，下载所选跑一批安装链路。 */
@Composable
private fun BottomBar(onRefresh: () -> Unit, onDownloadSelected: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BottomButton("重新载入", plain = true, onClick = onRefresh)
        BottomButton("下载所选", plain = false, onClick = onDownloadSelected)
    }
}

/** 底部按钮：强调底为下载所选，凹陷底为重新载入；文字随底色翻转。 */
@Composable
private fun BottomButton(label: String, plain: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val background = if (plain) {
        Color(spec.palette.paperSunken)
    } else {
        Color(spec.palette.accent)
    }
    val foreground = if (plain) {
        Color(spec.palette.textSecondary)
    } else {
        Color(spec.palette.textPrimary)
    }
    Box(
        Modifier
            .background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = foreground, fontSize = 14.sp))
    }
}

/** 顶栏：毛玻璃底衬 + 返回箭头 + 页标题；箭头为线稿自绘，不引外部图标库。 */
@Composable
private fun DataStoreTopBar(title: String, onBack: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .frostedGlass(cornerRadius = 0.dp)
            .background(Color(spec.palette.surfaceOverlay))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackButton(onBack = onBack)
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontWeight = FontWeight(spec.type.displayWeight),
                fontSize = 18.sp * spec.type.scale,
            ),
        )
    }
}

/** 返回箭头：线稿画一个朝左的尖角；语义描述供无障碍读取。 */
@Composable
private fun BackButton(onBack: () -> Unit) {
    val spec = LocalSkin.current
    val stroke = Color(spec.palette.strokeStrong)
    Box(
        Modifier
            .size(28.dp)
            .semantics { contentDescription = "返回" }
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val arm = size.height * 0.32f
            drawLine(
                color = stroke,
                start = Offset(center.x + arm, center.y - arm),
                end = Offset(center.x - arm, center.y),
                strokeWidth = 1.2.dp.toPx(),
            )
            drawLine(
                color = stroke,
                start = Offset(center.x - arm, center.y),
                end = Offset(center.x + arm, center.y + arm),
                strokeWidth = 1.2.dp.toPx(),
            )
        }
    }
}

/** 加载骨架：三张占位卡呼吸起伏；reduced 动效时静止不闪，不画真实条目。 */
@Composable
private fun DataStoreSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced
    val transition = rememberInfiniteTransition(label = "data-store-skeleton")
    val animatedAlpha by transition.animateFloat(
        initialValue = SKELETON_ALPHA_LOW,
        targetValue = SKELETON_ALPHA_HIGH,
        animationSpec = infiniteRepeatable(
            animation = tween(spec.motion.durationMedium.coerceAtLeast(1)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    val pulseAlpha = if (reduced) SKELETON_ALPHA_STATIC else animatedAlpha

    Column(
        modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(CARD_COUNT) {
            Column(
                Modifier.frostedGlass(spec).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .width(120.dp)
                        .height(16.dp)
                        .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(12.dp)
                        .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
                )
            }
        }
    }
}

/** 空态：清单里没有数据包；仍给「重新载入」触点，不只画插画不出路。 */
@Composable
private fun EmptyBody(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "清单里还没有数据包",
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = "联网更新清单后，可在这里安装所需数据；也可以导入本地 zip。",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )
        Spacer(Modifier.height(16.dp))
        RetryButton("重新载入", onRetry)
    }
}

/** 失败态：回显 [msg] 原文；空串兜底「读取数据包清单失败」，底部给重试。 */
@Composable
private fun ErrorBody(msg: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val title = msg.ifBlank { "读取数据包清单失败" }
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = "读取失败",
            style = TextStyle(
                color = Color(spec.palette.warn),
                fontWeight = FontWeight(spec.type.displayWeight),
                fontSize = 15.sp,
            ),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = title,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )
        Spacer(Modifier.height(16.dp))
        RetryButton("重试", onRetry)
    }
}

/** 通用重试按钮：强调底 + 主文字，空态与失败态共用。 */
@Composable
private fun RetryButton(label: String, onRetry: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.accent))
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .clickable(onClick = onRetry),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp))
    }
}

/** zip 选择器接受的 MIME：压缩包 / 二进制流兜底 / 全类型兜底，避免机型文件管理器过滤掉包体。 */
private val ZIP_MIME_TYPES = arrayOf("application/zip", "application/octet-stream", "*/*")

private const val CARD_COUNT = 3
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
