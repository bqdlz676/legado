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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.legado.app.core.pack.PackProgress
import io.legado.app.core.pack.PackTier
import io.legado.app.help.data.PackRuntime
import io.legado.app.ui.main.DataPackStatusBridge
import io.legado.app.ui2.emptystate.EmptyStateVariants
import io.legado.app.ui2.emptystate.EmptyVariant
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 数据馆整页骨架：顶栏 + 汇总条 + 边界横幅 + 分组包列表 + 底部一键操作，四态齐全。
 *
 * 状态口径：首启拉一次 [PackManagerController.snapshot]；下载 / 导入 / 移除 / 重校验后回读刷新。
 * 进度订阅控制器单片流与 [PackRuntime.progress] 批次流，按 packId 对齐到对应行；失败 / 边界结论
 * 优先展示本次操作返回文案，其次回落 [PackRuntime.lastError]。所有颜色取自 `LocalSkin.current.palette`。
 */
@Suppress("DEPRECATION") // 迁移到 lifecycle-runtime-compose 需新增依赖，本槽不扩依赖，暂留旧入口并收窄抑制范围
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
    var boundary by remember { mutableStateOf<PackManagerController.ActionResult.Boundary?>(null) }
    var busy by remember { mutableStateOf(false) }
    // 页面级版本信息（X99）：App 版本号 + 清单包体生成时间；装配时读一次，行内版本字段由快照带出。
    val pageMeta = remember { PackManagerController.pageMeta() }
    // 体检摘要：首轮报告在场回读 HealthEntry 一句话结论；入口缺席为 null，不占槽位、不造文案。
    // 用可变态承接：页内重新体检 / 页面 Resume 回读最新一轮报告后就地刷新，不再停留在进页快照。
    var healthLine by remember { mutableStateOf(PackManagerController.healthSummaryLine()) }
    val controllerProgress by PackManagerController.progress.collectAsState()
    val runtimeProgress by PackRuntime.progress.collectAsState()
    // 单片进度优先；批次（一键补齐）回落既有运行时流。
    val progress = controllerProgress ?: runtimeProgress

    // 待导入的包：文件选择器回调回来时按这个 packId 交安装器校验摘要与成员。
    var pendingImportPackId by remember { mutableStateOf<String?>(null) }

    /** 回读清单：清单装配异常落到错误态，不抛穿透、不留空白；快照装配走 IO，状态回主线程回填。 */
    fun refresh() {
        scope.launch {
            val rows = withContext(Dispatchers.IO) {
                runCatching { PackManagerController.snapshot() }
            }.getOrElse {
                state = DataStoreState.Error(it.message ?: "读取数据包清单失败")
                return@launch
            }
            state = if (rows.isEmpty()) DataStoreState.Empty else DataStoreState.Ready(rows)
        }
    }

    /** 动作结论收口：成功清边界；失败 / 边界挂横幅并保留可重试入口。 */
    fun handle(result: PackManagerController.ActionResult) {
        when (result) {
            is PackManagerController.ActionResult.Done -> {
                notice = result.message
                boundary = null
            }
            is PackManagerController.ActionResult.Failed -> {
                notice = result.message
                boundary = PackManagerController.ActionResult.Boundary(
                    PackManagerController.BoundaryKind.Corrupted, result.message,
                )
            }
            is PackManagerController.ActionResult.Boundary -> {
                notice = result.message
                boundary = result
            }
        }
    }

    /** 重新体检：IO 跑一轮全域对账；忙碌期防连点；收口后回读摘要与清单快照，不沿用上一轮旧结论。 */
    fun runReinspect() {
        if (busy) return
        scope.launch {
            busy = true
            val outcome = runCatching { DataPackStatusBridge.reinspect() }
            busy = false
            val summary = outcome.getOrNull()
            notice = when {
                outcome.isFailure -> "体检异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                summary == null -> "体检入口尚未装配，稍后再试"
                else -> summary
            }
            healthLine = PackManagerController.healthSummaryLine()
            refresh()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val packId = pendingImportPackId
        pendingImportPackId = null
        if (uri == null || packId == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            handle(runCatching { PackManagerController.importLocal(packId, uri) }
                .getOrElse { PackManagerController.ActionResult.Failed(it.message ?: "导入失败") })
            busy = false
            refresh()
        }
    }

    LaunchedEffect(Unit) { refresh() }

    // 跨页回读：他页重跑体检后本页 Resume 时重新拉取最近一轮报告摘要与清单；
    // Composition 释放随 onDispose 摘观察者，不留泄漏引用。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                healthLine = PackManagerController.healthSummaryLine()
                refresh()
            }
        }
        // LocalLifecycleOwner.current 可空；取不到 owner 时不订阅，避免空引用崩溃。
        if (lifecycleOwner != null) lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            if (lifecycleOwner != null) lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    /** 打开 zip 选择器：选定后按当前行交本地导入链路。 */
    fun launchImport(row: PackManagerController.PackView) {
        pendingImportPackId = row.packId
        picker.launch(ZIP_MIME_TYPES)
    }

    Column(
        modifier
            .background(Color(spec.palette.paperBase))
            .fillMaxSize(),
    ) {
        DataStoreTopBar(title = "数据馆", onBack = onBack)
        DataStoreMetaBar(appVersion = pageMeta.first, builtAt = pageMeta.second, healthLine = healthLine)
        when (val current = state) {
            DataStoreState.Loading -> DataStoreSkeleton()
            is DataStoreState.Ready -> ReadyContent(
                rows = current.rows,
                progress = progress,
                notice = notice,
                boundary = boundary,
                busy = busy,
                focusPackId = focusPackId,
                onDownload = { row ->
                    scope.launch {
                        busy = true
                        handle(PackManagerController.downloadPack(row.packId))
                        busy = false
                        refresh()
                    }
                },
                onReverify = { row ->
                    scope.launch {
                        busy = true
                        val outcome = withContext(Dispatchers.IO) {
                            PackManagerController.verify(row.packId)
                        }
                        val msg = "${row.title}：${outcome.note}"
                        notice = msg
                        boundary = if (outcome.kind == PackManagerController.VerifyKind.Broken) {
                            PackManagerController.ActionResult.Boundary(
                                PackManagerController.BoundaryKind.Corrupted, msg,
                            )
                        } else null
                        busy = false
                        refresh()
                    }
                },
                onRemove = { row ->
                    scope.launch {
                        busy = true
                        handle(withContext(Dispatchers.IO) {
                            PackManagerController.remove(row.packId)
                        })
                        busy = false
                        refresh()
                    }
                },
                onRepair = { row ->
                    scope.launch {
                        busy = true
                        handle(PackManagerController.repairPack(row.packId))
                        busy = false
                        refresh()
                    }
                },
                onImport = ::launchImport,
                onToggleChosen = { row ->
                    scope.launch {
                        // 偏好落盘与编排推送挪 IO；内存选中态由 setChosen 即时回写，避免点击闪烁。
                        withContext(Dispatchers.IO) {
                            PackRuntime.setChosen(row.packId, !row.chosen)
                        }
                        refresh()
                    }
                },
                onRefresh = ::refresh,
                onReinspect = ::runReinspect,
                onFillAll = {
                    scope.launch {
                        busy = true
                        handle(PackManagerController.fillAll())
                        busy = false
                        refresh()
                    }
                },
                onReverifyAll = {
                    scope.launch {
                        busy = true
                        handle(PackManagerController.reverifyAll())
                        busy = false
                        refresh()
                    }
                },
                onRetryBoundary = {
                    scope.launch {
                        busy = true
                        // 边界重试：按当前横幅归类重跑对应动作——断网 / 磁盘不足重走补齐，损坏重走全量重校验。
                        val retry = when (boundary?.kind) {
                            PackManagerController.BoundaryKind.Corrupted -> PackManagerController.reverifyAll()
                            else -> PackManagerController.fillAll()
                        }
                        handle(retry)
                        busy = false
                        refresh()
                    }
                },
            )
            DataStoreState.Empty -> EmptyStateVariants(
                variant = EmptyVariant.FirstRun,
                title = "暂无数据包",
                description = "清单里还没有可安装的数据包；检查网络后重新载入，或从本地 zip 导入。",
                onAction = ::refresh,
            )
            is DataStoreState.Error -> EmptyStateVariants(
                variant = EmptyVariant.Unavailable,
                description = current.msg.ifBlank { "读取数据包清单失败" },
                onAction = ::refresh,
            )
        }
    }
}

/** 就绪态主体：汇总条 + 边界横幅 + 分组包列表 + 底部一键操作条。 */
@Composable
private fun ReadyContent(
    rows: List<PackManagerController.PackView>,
    progress: PackProgress?,
    notice: String?,
    boundary: PackManagerController.ActionResult.Boundary?,
    busy: Boolean,
    /** 定向进入的目标片；只用于首次滚动定位，不参与其它渲染。 */
    focusPackId: String? = null,
    onDownload: (PackManagerController.PackView) -> Unit,
    onReverify: (PackManagerController.PackView) -> Unit,
    onRemove: (PackManagerController.PackView) -> Unit,
    onImport: (PackManagerController.PackView) -> Unit,
    onToggleChosen: (PackManagerController.PackView) -> Unit,
    onRepair: (PackManagerController.PackView) -> Unit,
    onRefresh: () -> Unit,
    onReinspect: () -> Unit,
    onFillAll: () -> Unit,
    onReverifyAll: () -> Unit,
    onRetryBoundary: () -> Unit,
) {
    val missingCount = rows.count { it.missing }
    val installedCount = rows.count { it.installed }
    val brokenCount = rows.count { it.verify == PackManagerController.VerifyKind.Broken }
    val totalBytes = rows.sumOf { it.bytes.coerceAtLeast(0L) }
    val banner = notice ?: PackRuntime.lastError

    Column(Modifier.fillMaxSize()) {
        SummaryBar(
            installed = installedCount,
            total = rows.size,
            missing = missingCount,
            broken = brokenCount,
            bytes = totalBytes,
        )

        if (boundary != null) {
            BoundaryBanner(boundary = boundary, onRetry = onRetryBoundary)
        } else if (!banner.isNullOrBlank()) {
            NoticeBanner(msg = banner)
        }

        // 定向进入：列表就绪后滚到目标片一次。只认「进入时的目标片」一个键，
        // 刷新不重复触发，避免把用户手指滑到的位置拽回去。
        val listState = rememberLazyListState()
        LaunchedEffect(focusPackId) {
            val target = focusPackId ?: return@LaunchedEffect
            val index = rows.indexOfFirst { it.packId == target }
            if (index >= 0) listState.scrollToItem(index)
        }

        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            PackTier.entries.forEach { tier ->
                val grouped = rows.filter { it.tier == tier }
                if (grouped.isEmpty()) return@forEach
                item(key = "header-${tier.name}") {
                    TierHeader(tier = tier, count = grouped.size)
                }
                items(grouped, key = { it.packId }) { row ->
                    DataPackCard(
                        row = row,
                        progress = progress,
                        onDownload = { onDownload(row) },
                        onReverify = { onReverify(row) },
                        onRemove = { onRemove(row) },
                        onImport = { onImport(row) },
                        onToggleChosen = { onToggleChosen(row) },
                        onRepair = { onRepair(row) },
                    )
                }
            }
        }

        BottomBar(
            busy = busy,
            onRefresh = onRefresh,
            onReinspect = onReinspect,
            onFillAll = onFillAll,
            onReverifyAll = onReverifyAll,
        )
    }
}

/** 页面级版本条（X99）：App 版本号 + 清单包体生成时间；取不到的字段显「—」。 */
@Composable
private fun DataStoreMetaBar(
    appVersion: String,
    builtAt: String,
    healthLine: String? = null,
) {
    val spec = LocalSkin.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "App $appVersion · 清单生成 $builtAt",
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 11.sp),
        )
        // 体检摘要只在首轮报告在场时落一行；null / 空串不渲染，自隐藏子件不吞列表槽位。
        if (!healthLine.isNullOrBlank()) {
            BasicText(
                text = healthLine,
                style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 11.sp),
            )
        }
    }
}

/** 汇总条：已装 / 缺片 / 损坏 / 总体积四张磨砂小卡，横排等宽。 */
@Composable
private fun SummaryBar(installed: Int, total: Int, missing: Int, broken: Int, bytes: Long) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SummaryCard("已装", "$installed / $total", Modifier.weight(1f))
        SummaryCard("缺片", missing.toString(), Modifier.weight(1f))
        SummaryCard("损坏", broken.toString(), Modifier.weight(1f))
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

/** 档位分组头：档位中文名 + 片数；与 core 四档分层口径一致。 */
@Composable
private fun TierHeader(tier: PackTier, count: Int) {
    val spec = LocalSkin.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "${tierLabel(tier)}档",
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontWeight = FontWeight(spec.type.displayWeight),
                fontSize = 14.sp * spec.type.scale,
            ),
        )
        BasicText(
            text = "$count 片",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )
    }
}

/** 档位中文短名：P0 内置 / P1 首启 / P2 闲时 / P3 按需。 */
private fun tierLabel(tier: PackTier): String = when (tier) {
    PackTier.P0 -> "内置"
    PackTier.P1 -> "首启"
    PackTier.P2 -> "闲时"
    PackTier.P3 -> "按需"
}

/**
 * 边界横幅：断网 / 磁盘不足 / 损坏三类显式提示，附独立重试键；不吞错误、不留空白。
 * 颜色按归类取状态色：断网 / 磁盘不足取提示色，损坏取朱砂。
 */
@Composable
private fun BoundaryBanner(
    boundary: PackManagerController.ActionResult.Boundary,
    onRetry: () -> Unit,
) {
    val spec = LocalSkin.current
    val accentColor = when (boundary.kind) {
        PackManagerController.BoundaryKind.Offline -> spec.palette.info
        PackManagerController.BoundaryKind.StorageFull -> spec.palette.warn
        PackManagerController.BoundaryKind.Corrupted -> spec.palette.warn
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(Color(accentColor).copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = boundary.message,
            modifier = Modifier.weight(1f),
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
        )
        Box(
            Modifier
                .background(Color(accentColor), RoundedCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "重试",
                style = TextStyle(color = Color(spec.palette.paperBase), fontSize = 12.sp),
            )
        }
    }
}

/** 操作结论横幅：下载 / 导入 / 移除的返回文案；无结论时不占位。 */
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

/** 底部操作条：重新载入清单，重新体检，一键补齐缺失，一键重校验全部。 */
@Composable
private fun BottomBar(
    busy: Boolean,
    onRefresh: () -> Unit,
    onReinspect: () -> Unit,
    onFillAll: () -> Unit,
    onReverifyAll: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BottomButton("重新载入", plain = true, enabled = !busy, onClick = onRefresh, modifier = Modifier.weight(1f))
        BottomButton("重新体检", plain = true, enabled = !busy, onClick = onReinspect, modifier = Modifier.weight(1f))
        BottomButton("补齐缺失", plain = false, enabled = !busy, onClick = onFillAll, modifier = Modifier.weight(1f))
        BottomButton("重校验全部", plain = true, enabled = !busy, onClick = onReverifyAll, modifier = Modifier.weight(1f))
    }
}

/** 底部按钮：强调底为补齐缺失，凹陷底为重载 / 体检 / 重校验；忙碌期禁用防连点。 */
@Composable
private fun BottomButton(
    label: String,
    plain: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
        modifier
            .background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clickable(enabled = enabled, onClick = onClick),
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

/** zip 选择器接受的 MIME：压缩包 / 二进制流兜底 / 全类型兜底，避免机型文件管理器过滤掉包体。 */
private val ZIP_MIME_TYPES = arrayOf("application/zip", "application/octet-stream", "*/*")

private const val CARD_COUNT = 3
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
