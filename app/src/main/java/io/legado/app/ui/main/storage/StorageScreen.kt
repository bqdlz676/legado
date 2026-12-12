package io.legado.app.ui.main.storage

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import io.legado.app.ui2.skin.modifier.inkStroke
import kotlinx.coroutines.launch

/**
 * 存储与缓存管理页（X77）。
 *
 * 四件落点：
 * 1. 真实统计：六类各走真实目录遍历求和字节，汇总总计与磁盘剩余；
 * 2. 单项清理：每类独立清理，二次确认后执行，回显真实释放字节；
 * 3. 清空全部：六类顺序清理，进度文案可见；
 * 4. 边界：目录不存在 / 遍历异常 / 清理失败各自成行呈现，不留白、不崩页。
 *
 * 颜色全部取自 `LocalSkin.current.palette`，不硬编码；统计与清理口径收口在
 * [StoragePaths] / [StorageStats] / [StorageCleaner]，本件只做编排与渲染。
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

    /** 回读快照：整表装配异常落到错误态，不抛穿透。 */
    fun refresh() {
        val snap = runCatching { StorageStats.snapshot() }.getOrElse {
            state = StorageUiState.Error(it.message ?: "读取存储信息失败")
            return
        }
        state = StorageUiState.Ready(snap)
    }

    LaunchedEffect(Unit) { refresh() }

    /** 单类清理：进行中闸口防连点；结论回写行内态，随后回读快照刷新数字。 */
    fun runClean(bucket: StorageBucket) {
        if (allCleaning) return
        jobs = jobs + (bucket to BucketJob(running = true))
        notice = null
        scope.launch {
            val outcome = runCatching { StorageCleaner.clean(bucket) }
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
                val outcome = runCatching { StorageCleaner.clean(bucket) }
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

    Column(modifier.background(Color(LocalSkin.current.palette.paperBase)).fillMaxSize()) {
        StorageTopBar(title = "存储与缓存", onBack = onBack)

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
            Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            items(snapshot.buckets, key = { it.bucket.name }) { stat ->
                BucketRow(
                    stat = stat,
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

/** 汇总条：缓存总计 / 磁盘剩余 / 文件件数，三张磨砂小卡横排等宽。 */
@Composable
private fun SummaryRow(totalBytes: Long, freeBytes: Long, fileCount: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    val spec = LocalSkin.current
    Column(
        modifier.frostedGlass().padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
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

/** 单类行：标题 + 口径副文案 + 实测体积 + 清理键；边界态各自成行呈现。 */
@Composable
private fun BucketRow(
    stat: BucketStat,
    job: BucketJob,
    busy: Boolean,
    onClean: () -> Unit,
) {
    val spec = LocalSkin.current
    val sizeText = when {
        !stat.exists -> "—"
        else -> humanReadableBytes(stat.bytes)
    }
    val boundaryLine = when {
        job.result != null -> job.result!!
        !stat.exists -> "目录尚未创建"
        stat.error != null -> "读取失败：${stat.error}"
        stat.paths.isNotEmpty() -> stat.paths.joinToString(" · ")
        else -> "无落盘目录"
    }
    val boundaryColor = when {
        job.failed -> Color(spec.palette.warn)
        job.result != null -> Color(spec.palette.success)
        !stat.exists || stat.error != null -> Color(spec.palette.textTertiary)
        else -> Color(spec.palette.textSecondary)
    }
    val cleanEnabled = !busy && !job.running && stat.exists && stat.bytes > 0L

    Column(
        Modifier.frostedGlass().inkStroke().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    text = stat.bucket.title,
                    style = TextStyle(
                        color = Color(spec.palette.textPrimary),
                        fontSize = 15.sp * spec.type.scale,
                        fontWeight = FontWeight(spec.type.displayWeight),
                    ),
                )
                BasicText(
                    text = stat.bucket.blurb,
                    style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
                )
            }
            BasicText(
                text = sizeText,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 15.sp * spec.type.scale,
                    fontWeight = FontWeight(spec.type.displayWeight),
                ),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = boundaryLine,
                modifier = Modifier.weight(1f),
                style = TextStyle(color = boundaryColor, fontSize = 12.sp),
            )
            CleanButton(
                label = if (job.running) "清理中…" else "清理",
                enabled = cleanEnabled,
                onClick = onClean,
            )
        }
    }
}

/** 清理按钮：朱砂底告警动作；忙碌 / 无缓存 / 目录缺失时禁用防误触。 */
@Composable
private fun CleanButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val background = if (enabled) Color(spec.palette.warn) else Color(spec.palette.paperSunken)
    val foreground = if (enabled) Color(spec.palette.paperBase) else Color(spec.palette.textTertiary)
    Box(
        Modifier
            .background(background, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = foreground, fontSize = 13.sp))
    }
}

/** 结论横幅：清理结果 / 进度 / 边界提示；无结论不占位。 */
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
        BasicText(msg, style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp))
    }
}

/** 底部操作条：重新载入快照；清空全部缓存为强调告警动作。 */
@Composable
private fun BottomBar(busy: Boolean, onRefresh: () -> Unit, onCleanAll: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BottomButton("重新载入", plain = true, enabled = !busy, onClick = onRefresh)
        BottomButton("清空全部缓存", plain = false, enabled = !busy, onClick = onCleanAll)
    }
}

@Composable
private fun BottomButton(label: String, plain: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val background = if (plain) Color(spec.palette.paperSunken) else Color(spec.palette.accent)
    val foreground = if (plain) Color(spec.palette.textSecondary) else Color(spec.palette.textPrimary)
    Box(
        Modifier
            .background(background, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = foreground, fontSize = 14.sp))
    }
}

/** 顶栏：毛玻璃底衬 + 返回箭头 + 页标题；箭头线稿自绘，不引外部图标库。 */
@Composable
private fun StorageTopBar(title: String, onBack: () -> Unit) {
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
        androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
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

/** 整表失败态：说明 + 独立重试触点，不吞错误、不留空白。 */
@Composable
private fun BoundaryState(title: String, message: String, onRetry: () -> Unit) {
    val spec = LocalSkin.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 16.sp * spec.type.scale,
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
        BasicText(
            text = message,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
        )
        Box(
            Modifier
                .padding(top = 16.dp)
                .background(Color(spec.palette.accent), RoundedCornerShape(10.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            BasicText("重试", style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp))
        }
    }
}

/** 二次确认弹层：遮罩 + 磨砂卡片；第一步口径警示，第二步不可撤销再确认。 */
@Composable
private fun ConfirmDialog(
    step: Int,
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(spec.palette.scrim))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .frostedGlass()
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 16.sp * spec.type.scale,
                    fontWeight = FontWeight(spec.type.displayWeight),
                ),
            )
            BasicText(
                text = message,
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
            )
            if (step == 2) {
                BasicText(
                    text = "再次确认：删除后不可恢复。",
                    style = TextStyle(color = Color(spec.palette.warn), fontSize = 13.sp),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomButton("取消", plain = true, enabled = true, onClick = onDismiss)
                BottomButton(if (step == 1) "继续" else "确认清理", plain = false, enabled = true, onClick = onConfirm)
            }
        }
    }
}

/** 加载骨架：三张占位卡呼吸起伏；reduced 动效时静止不闪。 */
@Composable
private fun StorageSkeleton() {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced
    val transition = rememberInfiniteTransition(label = "storage-skeleton")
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
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(CARD_COUNT) {
            Column(Modifier.frostedGlass().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
