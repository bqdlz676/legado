package io.legado.app.model.unresolved

import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.lexicon.unresolved.TerminalState
import io.legado.app.core.lexicon.unresolved.UnresolvedEntry
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader
import io.legado.app.model.Debug
import io.legado.app.utils.NetworkUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Instant

/**
 * 「未解」断点自愈执行编排（用法③后台静默重试）。
 *
 * 职责口径（方案 §5.2 / §5.4，清单 C2）：
 * - 仅取 B 档 [TerminalState.UNREACHABLE] 条目入队；C/D 档与候选留痕态不进队列；
 * - 触发闸：联网 + 闲时 / 充电 + 条目冷却期已过（按 `lastAttemptUtc` / `retryPolicy`）；
 * - 探测分桶对齐脚本五桶；回执落应用私有流水（条目 id、源、分桶、时间戳、证据件名）；
 * - 命中仅置内存候选标记，**不回写主表 / 台账 / manifest**；入库由流水线复核后 `--promote` 重建；
 * - 本轮骨架：探测走 [DryRunSelfHealProbe]，不发起任何真实外部请求；真实探测入口待后续接入。
 */
object UnresolvedSelfHealRunner {

    /** 本轮批量上限：对齐脚本 `--limit 200` 默认值，小步快跑。 */
    const val MAX_BATCH = 200

    /** 本轮命中候选的台账 id 集合（内存态；不落库、不入词条索引）。 */
    @Volatile
    private var candidateIds: Set<String> = emptySet()

    /** 最近一批次汇总；供台账视图 / 状态区展示本轮计数与分桶。 */
    @Volatile
    var lastSummary: SelfHealBatchSummary = SelfHealBatchSummary()
        private set

    /** 当前内存候选快照（只读副本）。 */
    fun candidateIds(): Set<String> = candidateIds.toSet()

    /**
     * 跑一轮自愈。
     *
     * @param claimedIds 悬赏出站箱 pending 认领集合；为空则由 [RewardClaimGate] 解析私有出站箱；
     * 认领中条目暂停自愈避免双写
     * @param probe 探测端口；默认骨架假实现，后续接真实网络探测时替换
     */
    suspend fun run(
        context: Context,
        claimedIds: Set<String>? = null,
        probe: UnresolvedSelfHealProbe = DryRunSelfHealProbe,
        now: Long = System.currentTimeMillis(),
    ): SelfHealBatchSummary {
        val claimed = claimedIds ?: RewardClaimGate.claimedLedgerIds(context)
        // 调度闸：复用既有自动任务开关（在 Scheduler / Service 侧已复核），此处再做设备条件收口。
        if (!DeviceGate.networkAvailable()) {
            return SelfHealBatchSummary(ran = false, gateReason = "离线：本轮不排队空跑")
        }
        if (!DeviceGate.idleOrCharging(context)) {
            return SelfHealBatchSummary(ran = false, gateReason = "非闲时 / 非充电：本轮跳过批量探测")
        }

        val reader = loadReader(context)
        if (reader == null) {
            return SelfHealBatchSummary(ran = false, gateReason = "台账读取器缺件：降级跳过，不抛穿透")
        }

        val all = runCatching { reader.snapshot() }.getOrElse { emptyList() }
        var fused = 0
        var claimedPaused = 0
        var cooldown = 0
        var skippedStatus = 0
        var skippedPolicy = 0
        val eligible = mutableListOf<UnresolvedEntry>()

        for (entry in all) {
            currentCoroutineContext().ensureActive()
            // 仅 B 档不可达条目进自愈队列；其余终态交标注层 / 悬赏通道处置。
            if (reader.terminalState(entry.subject) != TerminalState.UNREACHABLE) continue
            when (UnresolvedSelfHealPolicy.admit(entry, claimed, now)) {
                SelfHealAdmission.Eligible -> eligible += entry
                SelfHealAdmission.ClaimedPaused -> claimedPaused++
                SelfHealAdmission.FusedManual -> fused++
                SelfHealAdmission.SkippedStatus -> skippedStatus++
                SelfHealAdmission.SkippedPolicy -> skippedPolicy++
                SelfHealAdmission.Cooldown -> cooldown++
            }
        }

        val receipts = mutableListOf<SelfHealReceipt>()
        val bucketCounts = mutableMapOf<String, Int>()
        var candidates = 0

        for (entry in eligible.take(MAX_BATCH)) {
            currentCoroutineContext().ensureActive()
            val outcome = probe.probe(entry)
            val receipt = SelfHealReceipt(
                ledgerId = entry.id,
                domain = entry.domain,
                sourceName = outcome.sources.firstOrNull()?.name.orEmpty(),
                sourceUrl = outcome.sources.firstOrNull()?.url.orEmpty(),
                bucket = outcome.bucket?.label ?: SelfHealReceipt.SKELETON_SKIPPED_LABEL,
                probedAtUtc = Instant.now().toString(),
                evidenceName = outcome.evidenceName.ifBlank { evidencePieceName(entry.id) },
                policy = entry.retryPolicy,
                attemptsAtProbe = entry.attempts,
                note = outcome.note,
            )
            receipts += receipt
            bucketCounts[receipt.bucket] = (bucketCounts[receipt.bucket] ?: 0) + 1
            if (outcome.bucket == SelfHealBucket.SOLVED_CANDIDATE) {
                candidateIds = candidateIds + entry.id
                candidates++
            }
        }

        runCatching { UnresolvedSelfHealReceiptStore(context).append(receipts) }
            .onFailure { logReceiptFailure(it) }

        val summary = SelfHealBatchSummary(
            ran = true,
            gateReason = null,
            processed = eligible.size,
            eligible = eligible.size,
            candidates = candidates,
            fused = fused,
            claimedPaused = claimedPaused,
            cooldown = cooldown,
            skippedStatus = skippedStatus,
            skippedPolicy = skippedPolicy,
            bucketCounts = bucketCounts.toMap(),
            receipts = receipts.toList(),
        )
        lastSummary = summary
        Debug.log(SOURCE_TAG, "自愈批次完成：eligible=${summary.eligible} candidates=$candidates")
        return summary
    }

    /** 台账读取器装配：与悬赏列表同一 `MapAssetSource` 接缝；缺件 / 解析失败回落 null。 */
    private fun loadReader(context: Context): UnresolvedLedgerReader? = runCatching {
        val source = MapAssetSource { path ->
            runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull()
        }
        UnresolvedLedgerReader.from(source)
    }.getOrNull()

    /**
     * 候选证据件名（对齐脚本 `evidence_path`）：条目 id 里非 `\w.-` 字符归一为 `_`，
     * 落 `_evidence/` 候选区；App 侧只记件名，本体由流水线落盘。
     */
    internal fun evidencePieceName(entryId: String): String {
        val safe = Regex("[^\\w.-]+").replace(entryId, "_")
        return "_evidence/$safe.txt"
    }

    private fun logReceiptFailure(error: Throwable) {
        Debug.log(SOURCE_TAG, "自愈回执落盘失败：${error.localizedMessage ?: error.toString()}")
    }

    /** 设备条件闸：联网 + 闲时 / 充电；异常按不满足兜底，不在后台链路崩断。 */
    internal object DeviceGate {

        fun networkAvailable(): Boolean = runCatching { NetworkUtils.isAvailable() }
            .getOrDefault(false)

        fun idleOrCharging(context: Context): Boolean = runCatching {
            val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            battery.isCharging || power.isDeviceIdleMode
        }.getOrDefault(false)
    }

    private const val SOURCE_TAG = "unresolved-self-heal"
}

/**
 * 一批次自愈汇总：供任务流水格式化与台账状态区展示；纯数据，不持宿主引用。
 */
data class SelfHealBatchSummary(
    val ran: Boolean = false,
    val gateReason: String? = null,
    val processed: Int = 0,
    val eligible: Int = 0,
    val candidates: Int = 0,
    val fused: Int = 0,
    val claimedPaused: Int = 0,
    val cooldown: Int = 0,
    val skippedStatus: Int = 0,
    val skippedPolicy: Int = 0,
    val bucketCounts: Map<String, Int> = emptyMap(),
    val receipts: List<SelfHealReceipt> = emptyList(),
)
