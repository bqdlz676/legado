// 落文 · 器谱页：把 assembly 目录表内的 host 状态机在运行时逐域呈现，点击单行反射装配并回显结果。
// 本页只做读取与自检呈现：目录条目来自 HostRuntime 静态列表，类只在点击单行 / 全表自检时才反射加载，
// 启动路径与列表滚动路径都不做全表 Class.forName（口径同 HostRuntime 懒加载约束）。
package io.legado.app.ui.codex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
// RoundedCornerShape 属 foundation.shape 包，不是 layout；缺这行就是 230/397/399 三处
// Unresolved reference 'RoundedCornerShape' 的唯一原因（T15 漏了这条 import）。
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.assembly.HostEntry
import io.legado.app.assembly.HostMetricsStore
import io.legado.app.assembly.HostPreheat
import io.legado.app.assembly.HostRuntime
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.settings.GroupHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 器谱（host 状态机目录）二级页面。
 *
 * 〔口径〕
 *  - 汇总三数（目录总数 / 已加载 / 可实例化）走 HostRuntime.smokeAll，与 HostSelfCheck
 *    同一装配路径；全表反射在 Dispatchers.IO 跑，主线程只持状态与渲染，扫描期间显进度。
 *  - 列表按 [HostEntry.domain] 分组，[LazyColumn] 懒渲染，2236 条不一次性 compose 全量节点。
 *  - 单行点击在 IO 线程调 [HostRuntime.instantiate]，结果落到下半屏详情面板；失败带 stage/reason
 *    可读文案，不留白、不外抛。
 *  - 颜色 / 圆角 / 描边全部取既有 token，不自造色值；不引图片资源。
 *
 * @param onBack 返回上一级（设置槽）回调
 * @param modifier 外层修饰
 */
@Composable
fun InkCodexScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // 预热实测口径：这三个数来自落盘的指标文件，不是本次页面内存里的自检结果，
    // 所以离开再进来仍能看到「这台机器真的跑过多少条」。
    val context = LocalContext.current
    var warmExecuted by remember { mutableStateOf(-1) }
    var warmFailed by remember { mutableStateOf(0) }
    var warmTotal by remember { mutableStateOf(0) }
    // 失败明细：取自落加快照，最多展示 20 条；空表时整段不渲染，不占版面。
    var warmFailures by remember { mutableStateOf<List<HostMetricsStore.FailureRecord>>(emptyList()) }
    // 每域真实执行条数：来自落盘快照的 domains 表，用来一眼看出哪个域一次都没跑。
    var domainExecuted by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    // 目录条目：HostRuntime.entries() 只返回静态列表引用，不触发类加载；可在主线程读引用。
    var entries by remember { mutableStateOf<List<HostEntry>>(emptyList()) }
    // 自检汇总：三数口径对齐 HostSelfCheck.Snapshot（catalogTotal / reflectVisible / instantiable）。
    var catalogTotal by remember { mutableStateOf(0) }
    var reflectVisible by remember { mutableStateOf(0) }
    var instantiable by remember { mutableStateOf(0) }
    var scanning by remember { mutableStateOf(true) }
    var scanned by remember { mutableStateOf(0) }
    var scanTotal by remember { mutableStateOf(0) }
    var stoppedEarly by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }

    // 详情面板：选中条目 + 装配结果；结果为 null 表示尚未返回。
    var detailEntry by remember { mutableStateOf<HostEntry?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailOk by remember { mutableStateOf<HostRuntime.HostInstantiation.Ok?>(null) }
    var detailFailed by remember { mutableStateOf<HostRuntime.HostInstantiation.Failed?>(null) }

    LaunchedEffect(retryTick) {
        scanError = null
        scanning = true
        withContext(Dispatchers.IO) {
            runCatching {
                val all = HostRuntime.entries()
                entries = all
                val report = HostRuntime.smokeAll(
                    onProgress = { done, total, _, _ ->
                        scanned = done
                        scanTotal = total
                    },
                )
                catalogTotal = report.total
                reflectVisible = report.reflectVisible
                instantiable = report.instantiated
                stoppedEarly = report.stoppedEarly
                // 预热指标：本进程刚跑过就直接用内存结果；否则读落盘快照。
                // 两者都没有时保持 -1，界面上按「尚未预热」显示，不留空白。
                val warmed = HostPreheat.lastReport
                if (warmed != null) {
                    warmTotal = warmed.total
                    warmExecuted = warmed.executed
                    warmFailed = warmed.failed
                    // 预热报告只带前 200 条失败，直接复用。
                    warmFailures = warmed.failures.take(20).map {
                        HostMetricsStore.FailureRecord(it.pkg, it.stage ?: "", it.reason ?: "")
                    }
                    // 内存报告不带按域聚合，域执行数只能读落盘快照。
                    domainExecuted = HostMetricsStore(HostMetricsStore.fileFor(context.filesDir)).load().domains
                } else {
                    val snap = HostMetricsStore(HostMetricsStore.fileFor(context.filesDir)).load()
                    warmTotal = snap.total
                    warmExecuted = snap.executed
                    warmFailed = snap.failed
                    warmFailures = snap.failures.take(20)
                    domainExecuted = snap.domains
                }
            }.onFailure { t ->
                scanError = t.message?.ifBlank { null } ?: "自检中断，未取得汇总结果"
            }
        }
        scanning = false
    }

    fun openDetail(entry: HostEntry) {
        detailEntry = entry
        detailLoading = true
        detailOk = null
        detailFailed = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { HostRuntime.instantiate(entry.pkg) }.getOrNull()
            }
            detailLoading = false
            when (result) {
                is HostRuntime.HostInstantiation.Ok -> detailOk = result
                is HostRuntime.HostInstantiation.Failed -> detailFailed = result
                null -> detailFailed = HostRuntime.HostInstantiation.Failed(
                    pkg = entry.pkg,
                    stage = "unknown",
                    reason = "实例化调用未返回结果，可能被运行时中断",
                )
            }
        }
    }

    fun closeDetail() {
        detailEntry = null
        detailLoading = false
        detailOk = null
        detailFailed = null
    }

    // 返回优先级：详情面板在场先关面板；面板关闭后才回上一级设置槽。
    BackHandler(enabled = detailEntry != null) { closeDetail() }
    BackHandler(enabled = detailEntry == null) { onBack() }

    val groups = remember(entries) {
        entries
            .groupBy { it.domain.ifBlank { "未分类" } }
            .map { (domain, list) -> domain to list }
            .sortedByDescending { it.second.size }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CodexTitleBar(onBack = onBack)
            // 失败明细：只列前 20 条，逐条给包名 / 阶段 / 原因原文；零失败时不渲染。
            if (!scanning && warmFailures.isNotEmpty()) {
                CodexFailureList(failures = warmFailures)
            }
            CodexSummaryRow(
                scanning = scanning,
                scanned = scanned,
                scanTotal = scanTotal,
                catalogTotal = catalogTotal,
                reflectVisible = reflectVisible,
                instantiable = instantiable,
                stoppedEarly = stoppedEarly,
                warmTotal = warmTotal,
                warmExecuted = warmExecuted,
                warmFailed = warmFailed,
            )

            when {
                scanError != null -> InkEmptyState(
                    message = scanError ?: "自检中断",
                    state = ComponentVisualState.OFFLINE,
                    compact = true,
                    actionLabel = "重试",
                    onAction = { retryTick++ },
                )

                entries.isEmpty() && !scanning -> InkEmptyState(
                    message = "目录为空，暂无可装配的状态机",
                    state = ComponentVisualState.EMPTY,
                    compact = true,
                )

                groups.isEmpty() && scanning -> Unit

                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    groups.forEach { (domain, list) ->
                        item(key = "domain-$domain") {
                            GroupHeader(
                                // 列表条数是目录登记数，执行数是本机真跑过的条数；两者不等就说明还没跑满。
                                text = "$domain · ${list.size} 条 · 已执行 ${domainExecuted[domain] ?: 0}" +
                                    if ((domainExecuted[domain] ?: 0) == 0) "（本机未执行）" else "",
                            )
                        }
                        itemsIndexed(list, key = { _, entry -> entry.pkg }) { _, entry ->
                            CodexRow(
                                entry = entry,
                                onClick = { openDetail(entry) },
                            )
                        }
                    }
                }
            }
        }

        detailEntry?.let { entry ->
            CodexDetailPanel(
                entry = entry,
                loading = detailLoading,
                ok = detailOk,
                failed = detailFailed,
                onDismiss = { closeDetail() },
            )
        }
    }
}

/** 顶部标题栏：自绘返回箭头 + 「器谱」标题；色值取 token，不引 Material 顶栏。 */
@Composable
private fun CodexTitleBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp, 20.dp)) {
                val stroke = ComponentTokens.textSecondary
                drawLine(
                    color = stroke,
                    start = Offset(size.width * 0.62f, size.height * 0.18f),
                    end = Offset(size.width * 0.28f, size.height * 0.5f),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = stroke,
                    start = Offset(size.width * 0.28f, size.height * 0.5f),
                    end = Offset(size.width * 0.62f, size.height * 0.82f),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        BasicText(
            text = "器谱",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            ),
        )
    }
}

/** 失败明细：包名 / 阶段 / 原因原文三列压成两行文本，最多 20 条，超出提示截断。 */
@Composable
private fun CodexFailureList(failures: List<HostMetricsStore.FailureRecord>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        BasicText(
            text = "失败明细（前 ${failures.size} 条）",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        failures.forEach { record ->
            Spacer(Modifier.height(2.dp))
            // 三个阶段与原因必须原样显示：概括过的错误下次还得重查一遍。
            BasicText(
                text = "${record.pkg} ｜ ${record.stage} ｜ ${record.reason}",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/** 汇总行：扫描期显进度，完成后显三数；中断附部分汇总提示。 */
@Composable
private fun CodexSummaryRow(
    scanning: Boolean,
    scanned: Int,
    scanTotal: Int,
    catalogTotal: Int,
    reflectVisible: Int,
    instantiable: Int,
    stoppedEarly: Boolean,
    warmTotal: Int,
    warmExecuted: Int,
    warmFailed: Int,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        val summary = when {
            scanning -> "自检中 $scanned / $scanTotal"
            else -> "目录 $catalogTotal · 已加载 $reflectVisible · 可实例化 $instantiable"
        }
        BasicText(
            text = summary,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        if (scanning) {
            Spacer(Modifier.height(8.dp))
            val progress = if (scanTotal > 0) scanned.toFloat() / scanTotal else 0f
            CodexProgressLine(progress = progress.coerceIn(0f, 1f))
        }
        if (!scanning && stoppedEarly) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "自检被提前中断，以上为部分汇总",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        // 预热实测行：这是「状态机真被执行过」的唯一证据，没有记录时明说尚未预热，
        // 不显示 0/0 让人误以为跑过但全失败了。
        if (!scanning) {
            Spacer(Modifier.height(4.dp))
            val warmText = if (warmExecuted < 0) {
                "尚未预热：本次进程还没执行过状态机，可回上一级重启应用触发"
            } else {
                "预热实测 已执行 $warmExecuted / $warmTotal · 失败 $warmFailed"
            }
            BasicText(
                text = warmText,
                style = TextStyle(
                    color = if (warmFailed > 0) ComponentTokens.textSecondary else ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/** 横向进度线：云灰轨道 + 暖金已完成段；纯 Canvas 自绘，不引 Material 进度条。 */
@Composable
private fun CodexProgressLine(progress: Float) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = size.height,
        )
        if (progress > 0f) {
            drawLine(
                color = ComponentTokens.brandGold,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width * progress, size.height / 2f),
                strokeWidth = size.height,
            )
        }
    }
}

/** 分组内单行：左 displayName，右包名末段；点击进入详情面板。 */
@Composable
private fun CodexRow(
    entry: HostEntry,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = entry.displayName.ifBlank { entry.pkg.substringAfterLast('.') },
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Spacer(Modifier.weight(1f))
        BasicText(
            text = entry.pkg.substringAfterLast('.'),
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(1.dp)
            .background(ComponentTokens.colorDivider),
    )
}

/** 下半屏详情面板：半透明遮罩 + 磨砂纸面 + 暖金描边圆角；回显单次装配结果。 */
@Composable
private fun CodexDetailPanel(
    entry: HostEntry,
    loading: Boolean,
    ok: HostRuntime.HostInstantiation.Ok?,
    failed: HostRuntime.HostInstantiation.Failed?,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay)
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(1.dp, ComponentTokens.brandGold.copy(alpha = 0.55f), RoundedCornerShape(ComponentTokens.cardRadius))
                .clickable { /* 面板内点击不穿透遮罩 */ }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = entry.displayName.ifBlank { entry.pkg.substringAfterLast('.') },
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = entry.pkg,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )

            when {
                loading -> DetailLine(label = "装配结果", value = "装配自检中…")

                ok != null -> {
                    DetailLine(label = "形态", value = hostKindLabel(ok.hostKind))
                    DetailLine(
                        label = "Host 类",
                        value = ok.entry.hostFqcn ?: "目录未解析到 Host 类名",
                    )
                    DetailLine(
                        label = "Stats",
                        value = when {
                            ok.statsInstance != null -> "Stats 已装配"
                            !ok.statsWarning.isNullOrBlank() -> ok.statsWarning
                            else -> "Stats 未装配"
                        },
                    )
                    if (ok.entry.dependsOnAndroid) {
                        DetailLine(label = "依赖", value = "源码引用了 Android / androidx 类")
                    }
                }

                failed != null -> {
                    DetailLine(label = "失败环节", value = stageLabel(failed.stage))
                    DetailLine(label = "原因", value = failed.reason.ifBlank { "未给出具体原因" })
                }

                else -> DetailLine(label = "装配结果", value = "暂无结果")
            }
        }
    }
}

/** 详情面板内一行：左标签石青，右值墨色。 */
@Composable
private fun DetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** Host 形态枚举 → 可读文案；未知形态回落原名，不崩。 */
private fun hostKindLabel(kind: HostRuntime.HostKind): String = when (kind) {
    HostRuntime.HostKind.OBJECT -> "object 单例"
    HostRuntime.HostKind.CLASS_NO_ARG -> "无参类实例"
    HostRuntime.HostKind.UNKNOWN -> "形态未识别"
}

/** 失败 stage 代号 → 可读环节名；未知名原样回显。 */
private fun stageLabel(stage: String): String = when (stage) {
    "descriptor" -> "目录登记"
    "missing-fqcn" -> "类名缺失"
    "host-class" -> "Host 类加载"
    "host-ctor" -> "Host 构造"
    "unknown" -> "调用中断"
    else -> stage
}
