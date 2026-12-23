package io.legado.app.ui.main.storage

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 存储与缓存管理页（X77 · R90 视觉重做）。
 *
 * 四件落点（口径与 main 基线一致，本次只换视觉层）：
 * 1. 真实统计：六类各走真实目录遍历求和字节，汇总总计与磁盘剩余；
 * 2. 单项清理：每类独立清理，二次确认后执行，回显真实释放字节；
 * 3. 清空全部：六类顺序清理，进度文案可见；
 * 4. 边界：目录不存在 / 遍历异常 / 清理失败各自成行呈现，不留白、不崩页。
 *
 * 视觉口径：颜色只取 [ComponentTokens]，不内联 hex、不引 MaterialTheme / ripple；
 * 占用条暖金 + 墨色分层，不做彩虹色；按压微缩走 [InkMotion.pressSpring]，
 * 可点区域 `indication = null`。统计与清理口径收口在 [StoragePaths] / [StorageStats] /
 * [StorageCleaner]，本件只做编排与渲染。
 */
@Composable
fun StorageScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<StorageUiState>(StorageUiState.Loading) }
    var jobs by remember { mutableStateOf<Map<StorageBucket, BucketJob>>(emptyMap()) }
    var allCleaning by remember { mutableStateOf(false) }
    var allProgress by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<ConfirmRequest?>(null) }

    // 快照遍历闸口：同一时刻只跑一次，清理回调 / 手动重载并发进来先记待补跑，忙完自动补一次，避免刷新被静默丢掉。
    var snapshotBusy by remember { mutableStateOf(false) }
    var snapshotPending by remember { mutableStateOf(false) }

    /** 回读快照：目录遍历挪 IO 线程算完再回主线程落态；异常落错误态可读重试，不留空白。 */
    fun refresh() {
        if (snapshotBusy) {
            // 忙时记下补跑意愿，本次遍历结束后自动重跑一次，不丢弃清理后的最新统计。
            snapshotPending = true
            return
        }
        snapshotBusy = true
        scope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    catchingNonCancellation { StorageStats.snapshot() }
                }
                outcome
                    .onSuccess { state = StorageUiState.Ready(it) }
                    .onFailure { state = StorageUiState.Error(it.message ?: "读取存储信息失败") }
            } finally {
                // 取消 / 异常都在 finally 复位闸口，避免协程被取消后 busy 永久卡死。
                snapshotBusy = false
                // 作用域已取消（离场 / 切人）时不再补跑：新协程不会执行，busy 反而被永久卡死。
                if (snapshotPending && scope.isActive) {
                    snapshotPending = false
                    refresh()
                }
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    /** 单类清理：进行中闸口防连点；结论回写行内态，随后回读快照刷新数字。 */
    fun runClean(bucket: StorageBucket) {
        if (allCleaning) return
        jobs = jobs + (bucket to BucketJob(running = true))
        notice = null
        scope.launch {
            val outcome = catchingNonCancellation { StorageCleaner.clean(bucket) }
                .getOrElse { CleanOutcome.Failed(it.message ?: it.javaClass.simpleName) }
            val (result, failed) = when (outcome) {
                is CleanOutcome.Done -> {
                    val base = if (outcome.freedBytes > 0L) {
                        "已释放 ${humanReadableBytes(outcome.freedBytes)}"
                    } else {
                        "已是空的"
                    }
                    val suffix = outcome.note?.let { "；$it" }.orEmpty()
                    (base + suffix) to false
                }
                is CleanOutcome.Failed -> "清理失败：${outcome.reason}" to true
            }
            jobs = jobs + (bucket to BucketJob(running = false, result = result, failed = failed))
            refresh()
        }
    }

    /** 清空全部：六类顺序清理，逐类进度上屏；失败计数收口到结论横幅。 */
    fun runCleanAll() {
        if (allCleaning) return
        allCleaning = true
        notice = null
        scope.launch {
            var freed = 0L
            var failures = 0
            StorageBucket.entries.forEach { bucket ->
                allProgress = "正在清理 ${bucket.title}…"
                val outcome = catchingNonCancellation { StorageCleaner.clean(bucket) }
                    .getOrElse { CleanOutcome.Failed(it.message ?: it.javaClass.simpleName) }
                when (outcome) {
                    is CleanOutcome.Done -> freed += outcome.freedBytes
                    is CleanOutcome.Failed -> failures++
                }
            }
            allProgress = null
            allCleaning = false
            notice = when {
                failures > 0 -> "部分清理失败：$failures 类未清完，可逐项重试"
                freed > 0L -> "已释放 ${humanReadableBytes(freed)}"
                else -> "缓存已是空的"
            }
            refresh()
        }
    }

    /** 二次确认：第一步警示口径，第二步不可撤销再确认；两步都过才执行。 */
    fun onConfirmConfirm() {
        val req = confirm ?: return
        if (req.step == 1) {
            confirm = req.copy(step = 2)
            return
        }
        val target = req.target
        confirm = null
        when (target) {
            is ConfirmTarget.One -> runClean(target.bucket)
            ConfirmTarget.All -> runCleanAll()
        }
    }

    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 / R83 同口径），不另造补间体系。
    val enter = rememberSpringEnter(visible = true)

    Column(
        modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        StorageTopBar(title = "存储与缓存", onBack = onBack)
        InkDivider(variant = InkDividerVariant.CLOUD_LINE)

        when (val current = state) {
            StorageUiState.Loading -> StorageSkeleton()

            is StorageUiState.Error -> BoundaryState(
                title = "读取存储信息失败",
                message = current.msg,
                onRetry = ::refresh,
            )

            is StorageUiState.Ready -> ReadyContent(
                snapshot = current.snapshot,
                jobs = jobs,
                allCleaning = allCleaning,
                allProgress = allProgress,
                notice = notice,
                onRequestClean = { bucket ->
                    confirm = ConfirmRequest(ConfirmTarget.One(bucket))
                },
                onRequestCleanAll = { confirm = ConfirmRequest(ConfirmTarget.All) },
                onRefresh = ::refresh,
            )
        }
    }

    confirm?.let { req ->
        val snapshot = (state as? StorageUiState.Ready)?.snapshot
        val (title, message) = confirmCopy(req.target, snapshot)
        ConfirmDialog(
            step = req.step,
            title = title,
            message = message,
            onDismiss = { confirm = null },
            onConfirm = ::onConfirmConfirm,
        )
    }
}

/** 就绪主体：汇总条 + 结论横幅 + 六类清单 + 底部操作条。 */
@Composable
private fun ReadyContent(
    snapshot: StorageSnapshot,
    jobs: Map<StorageBucket, BucketJob>,
    allCleaning: Boolean,
    allProgress: String?,
    notice: String?,
    onRequestClean: (StorageBucket) -> Unit,
    onRequestCleanAll: () -> Unit,
    onRefresh: () -> Unit,
) {
    val totalFiles = snapshot.buckets.sumOf { it.fileCount }
    val banner = allProgress ?: notice

    Column(Modifier.fillMaxSize()) {
        SummaryRow(
            totalBytes = snapshot.totalBytes,
            freeBytes = snapshot.freeBytes,
            fileCount = totalFiles,
        )

        if (!banner.isNullOrBlank()) {
            NoticeBanner(msg = banner)
        } else if (snapshot.totalBytes == 0L) {
            NoticeBanner(msg = "暂无缓存：目录尚未生成，或已全部清空。")
        }

        LazyColumn(
            Modifier.weight(1f).padding(horizontal = ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            contentPadding = PaddingValues(vertical = ComponentTokens.spaceSm),
        ) {
            items(snapshot.buckets, key = { it.bucket.name }) { stat ->
                BucketRow(
                    stat = stat,
                    totalBytes = snapshot.totalBytes,
                    job = jobs[stat.bucket] ?: BucketJob(),
                    busy = allCleaning,
                    onClean = { onRequestClean(stat.bucket) },
                )
            }
        }

        BottomBar(
            busy = allCleaning,
            onRefresh = onRefresh,
            onCleanAll = onRequestCleanAll,
        )
    }
}

/** 汇总条：缓存总计 / 磁盘剩余 / 文件件数，三张绢帛小卡横排等宽。 */
@Composable
private fun SummaryRow(totalBytes: Long, freeBytes: Long, fileCount: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        SummaryCard("缓存总计", humanReadableBytes(totalBytes), Modifier.weight(1f))
        SummaryCard(
            "磁盘剩余",
            if (freeBytes >= 0L) humanReadableBytes(freeBytes) else "不可读取",
            Modifier.weight(1f),
        )
        SummaryCard("文件件数", fileCount.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 20.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

/** 单类行：标题 + 口径副文案 + 占用条 + 实测体积 + 清理键；边界态各自成行呈现。 */
@Composable
private fun BucketRow(
    stat: BucketStat,
    totalBytes: Long,
    job: BucketJob,
    busy: Boolean,
    onClean: () -> Unit,
) {
    val sizeText = when {
        !stat.exists -> "—"
        else -> humanReadableBytes(stat.bytes)
    }
    val jobResult = job.result
    val boundaryLine = when {
        jobResult != null -> jobResult
        !stat.exists -> "目录尚未创建"
        stat.error != null -> "读取失败：${stat.error}"
        stat.paths.isNotEmpty() -> stat.paths.joinToString(" · ")
        else -> "无落盘目录"
    }
    val boundaryColor = when {
        job.failed -> ComponentTokens.textAccent
        job.result != null -> ComponentTokens.brandGoldDeep
        !stat.exists || stat.error != null -> ComponentTokens.textTertiary
        else -> ComponentTokens.textSecondary
    }
    val cleanEnabled = !busy && !job.running && stat.exists && stat.bytes > 0L
    // 占用占比：以本类字节 / 六类总字节为口径；总数为 0 或本类为空时不留空条、不画 NaN。
    val ratio = if (stat.exists && stat.bytes > 0L && totalBytes > 0L) {
        stat.bytes.toFloat() / totalBytes.toFloat()
    } else {
        0f
    }

    Column(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                BasicText(
                    text = stat.bucket.title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                BasicText(
                    text = stat.bucket.blurb,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            BasicText(
                text = sizeText,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        OccupancyBar(ratio = ratio)

        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = boundaryLine,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = boundaryColor,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            CleanButton(
                label = if (job.running) "清理中…" else "清理",
                enabled = cleanEnabled,
                onClick = onClean,
            )
        }
    }
}

/** 分类占用条：墨色发丝轨道 + 暖金填充；无数据时只留轨道，不铺空金。 */
@Composable
private fun OccupancyBar(ratio: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(ComponentTokens.colorDivider),
    ) {
        if (ratio > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(ratio.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}

/** 清理按钮：暖金底深墨字；忙碌 / 无缓存 / 目录缺失时禁用防误触。 */
@Composable
private fun CleanButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "storageCleanPress",
    )
    val background = if (enabled) ComponentTokens.brandGold else ComponentTokens.bgSurface
    val foreground = if (enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary
    Box(
        Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(background)
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceMd, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(color = foreground, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
        )
    }
}

/** 结论横幅：清理结果 / 进度 / 边界提示；无结论不占位。 */
@Composable
private fun NoticeBanner(msg: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
    ) {
        BasicText(
            msg,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 底部操作条：重新载入快照；清空全部缓存为强调动作。 */
@Composable
private fun BottomBar(busy: Boolean, onRefresh: () -> Unit, onCleanAll: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(ComponentTokens.spaceMd),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BottomButton("重新载入", plain = true, enabled = !busy, onClick = onRefresh, Modifier.weight(1f))
        BottomButton(
            "清空全部缓存",
            plain = false,
            enabled = !busy,
            onClick = onCleanAll,
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun BottomButton(
    label: String,
    plain: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "storageBottomPress",
    )
    val background = if (plain) ComponentTokens.bgSurface else ComponentTokens.textPrimary
    val foreground = if (plain) ComponentTokens.textSecondary else ComponentTokens.bgPage
    Box(
        modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(background)
            .then(
                if (plain) {
                    Modifier.border(
                        1.dp,
                        ComponentTokens.colorDivider,
                        RoundedCornerShape(ComponentTokens.buttonRadius),
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceMd, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(color = foreground, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
        )
    }
}

/** 顶栏：纸底 + 返回字形 + 页标题；字形沿用 kit 自绘先例，不引外部图标库。 */
@Composable
private fun StorageTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BackButton(onBack = onBack)
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "storageBackPress",
    )
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .semantics { contentDescription = "返回" }
            .clickable(interactionSource = interaction, indication = null, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "←",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 20.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 整表失败态：说明 + 独立重试触点，不吞错误、不留空白。 */
@Composable
private fun BoundaryState(title: String, message: String, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(ComponentTokens.spaceLg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = message,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .padding(top = ComponentTokens.spaceMd)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .background(ComponentTokens.textPrimary)
                .clickable(interactionSource = interaction, indication = null, onClick = onRetry)
                .padding(horizontal = ComponentTokens.spaceLg, vertical = 10.dp),
        ) {
            BasicText(
                "重试",
                style = TextStyle(color = ComponentTokens.bgPage, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/** 二次确认弹层：茶玻遮罩 + 绢帛卡片；第一步口径警示，第二步不可撤销再确认。 */
@Composable
private fun ConfirmDialog(
    step: Int,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(ComponentTokens.spaceLg)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.cardRadius))
                .padding(ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = message,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            if (step == 2) {
                BasicText(
                    text = "再次确认：删除后不可恢复。",
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomButton("取消", plain = true, enabled = true, onClick = onDismiss, Modifier.weight(1f))
                BottomButton(
                    if (step == 1) "继续" else "确认清理",
                    plain = false,
                    enabled = true,
                    onClick = onConfirm,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

/** 加载骨架：三张占位卡呼吸起伏；reduced 动效时静止不闪。 */
@Composable
private fun StorageSkeleton() {
    val reduced = LocalSkin.current.motion.reduced
    val transition = rememberInfiniteTransition(label = "storage-skeleton")
    val animatedAlpha by transition.animateFloat(
        initialValue = SKELETON_ALPHA_LOW,
        targetValue = SKELETON_ALPHA_HIGH,
        animationSpec = infiniteRepeatable(
            animation = tween(ComponentPalette.DURATION_PAGE),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    val pulseAlpha = if (reduced) SKELETON_ALPHA_STATIC else animatedAlpha

    Column(
        Modifier
            .fillMaxWidth()
            .padding(ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        repeat(CARD_COUNT) {
            Column(
                Modifier
                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                    .background(ComponentTokens.bgSurface)
                    .padding(ComponentTokens.spaceMd),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                Box(
                    Modifier
                        .width(120.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ComponentTokens.skeletonShade.copy(alpha = pulseAlpha)),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ComponentTokens.skeletonShade.copy(alpha = pulseAlpha)),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.6f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ComponentTokens.skeletonShade.copy(alpha = pulseAlpha)),
                )
            }
        }
    }
}

/** 确认弹窗文案装配：标题 + 口径说明 + 实测体积。 */
private fun confirmCopy(target: ConfirmTarget, snapshot: StorageSnapshot?): Pair<String, String> {
    return when (target) {
        is ConfirmTarget.One -> {
            val stat = snapshot?.buckets?.firstOrNull { it.bucket == target.bucket }
            val size = stat?.let { humanReadableBytes(it.bytes) } ?: "—"
            target.bucket.title to "将清理「${target.bucket.title}」（约 $size）。\n${target.bucket.cleanNote}"
        }
        ConfirmTarget.All -> {
            val size = snapshot?.let { humanReadableBytes(it.totalBytes) } ?: "—"
            "清空全部缓存" to "将清理全部六类缓存（约 $size）。\n各类口径与单项清理一致，已装数据包与书源条目保留。"
        }
    }
}

/**
 * 与 [runCatching] 同口径收口异常，但取消异常（[CancellationException]）原样重抛：
 * 作用域离场 / 切人时协程取消必须穿透，不能被包成 Result.failure 落进错误态或误报清理结论。
 */
private inline fun <T> catchingNonCancellation(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

/** 字节数人类可读（B / KB / MB / GB）；非正数给「—」。 */
internal fun humanReadableBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toFloat()
    var unit = 0
    while (value >= 1024f && unit < units.lastIndex) {
        value /= 1024f
        unit++
    }
    val text = String.format("%.2f", value).trimEnd('0').trimEnd('.')
    return "$text ${units[unit]}"
}

private const val CARD_COUNT = 3
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
