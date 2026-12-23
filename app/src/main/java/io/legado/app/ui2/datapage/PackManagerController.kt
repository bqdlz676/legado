package io.legado.app.ui2.datapage

import android.net.Uri
import io.legado.app.BuildConfig
import io.legado.app.core.data.health.HealthBootstrap
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.pack.DownloadOutcome
import io.legado.app.core.pack.InstallOutcome
import io.legado.app.core.pack.InstalledEntry
import io.legado.app.core.pack.PackInstaller
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackProgress
import io.legado.app.core.pack.PackSpec
import io.legado.app.core.pack.PackState
import io.legado.app.core.pack.PackTier
import io.legado.app.core.pack.PackVerifier
import io.legado.app.core.pack.RangeDownloader
import io.legado.app.core.pack.StorageGuard
import io.legado.app.help.data.DataAssets
import io.legado.app.help.data.FilePackDisk
import io.legado.app.help.data.resolveHealthRead
import io.legado.app.help.data.PackIntegrity
import io.legado.app.help.data.PackRow
import io.legado.app.help.data.PackRuntime
import splitties.init.appCtx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 数据馆包管理编排层（X70）：把 [DataAssets] 清单 / 已装索引 / 落盘口 / 下载器 / 安装器 / 校验器
 * 装配成页面可直接订阅的动作门面；页面只渲染本件产出的不可变快照与结论，不反向持有下载器状态。
 *
 * 数据口径（全部回源真实 API，不编造名称 / 体积 / 状态）：
 * - 名称 / 分类 / 体积 / 成员清单：[PackManifest.specs]（`assets/data_packs/manifest.json`）；
 * - 已装 / 选中：[PackRuntime.rows()] 现算索引；缺片优先首轮体检报告 Missing 桶，入口缺席回落 [DataAssets.missSnapshot] 运行期缺失快照；
 * - 来源：分发基址 [BASE_DOWNLOAD_URL] + `<packId>.zip`（与 [PackRuntime] 同一拼装口径），P0 随 APK 内置；
 * - 单片时间戳（X99）：已装片优先取索引记录落位时刻 `installedAt`，记录缺失 / 无效回落成员文件最新 mtime；
 *   未装片显「未安装」，不回落清单生成时间充数；
 * - 版本信息（X99）：清单根 `generatedAtUtc` 为包体生成时间，片记录 `minCoreVersion` / `sha256` 为真实字段，
 *   App 版本取 [BuildConfig.VERSION_NAME]；任一取不到显「—」，不编造版本号。
 *
 * 失败口径：每个动作都有显式返回值表达成功 / 失败 / 边界，不抛穿透、不把失败记成成功；
 * 边界分三类：断网（探测结论）、磁盘不足（空间预检）、包损坏（校验 / 安装失败），各自带可重试入口。
 */
object PackManagerController {

    /**
     * 分发基址。换分发地址只改这一处；文件名由调度侧按 `<packId>.zip` 拼在末尾，与 [PackRuntime] 同口径。
     */
    private const val BASE_DOWNLOAD_URL: String =
        "https://github.com/bqdlz676/legado/releases/download/data-packs-v1/"

    /** 下载临时件 / 正式目录相对前缀；与 core `PackLayout` 同一布局口径（core 布局常量为 internal，本层镜像）。 */
    private const val PACK_ROOT: String = "pack"

    /** 落盘口：根目录 filesDir，与 [DataAssets] 包目录同一物理分区。 */
    private val disk by lazy { FilePackDisk(appCtx.filesDir) }

    /** 网络传输缝实现；连接 / 读超时见 [HttpTransport]。 */
    private val transport by lazy { io.legado.app.help.data.HttpTransport() }

    /** 校验器：字节数 → sha256 → 成员存在性三道闸。 */
    private val verifier by lazy { PackVerifier(disk) }

    /** 原子落盘安装器：临时件校验 → 解包 staging → 成员核对 → rename 正式目录。 */
    private val installer by lazy {
        PackInstaller(disk, verifier, DataAssets.store, DegradationLog())
    }

    /** 断点续传下载器：构造次序 transport 在前、disk 在后（core 口径）。 */
    private val downloader by lazy { RangeDownloader(transport, disk) }

    private val _progress: MutableStateFlow<PackProgress?> = MutableStateFlow(null)

    /** 单片 / 批次进度快照流；core 每推进一步回填一份，UI 只订阅不改内部状态。 */
    val progress: StateFlow<PackProgress?> = _progress.asStateFlow()

    /**
     * 单包校验结论。
     *
     * - [InstalledOk]：索引有记录（或 P0 内置）且成员在场可读、成员摘要逐件比对一致；
     * - [Broken]：缺成员 / 成员不可读 / 摘要不符 / 摘要表缺项（[VerifyOutcome.brokenMembers] 列具体成员）；
     * - [NotInstalled]：未登记安装，也无残留临时件；
     * - [OrphanPart]：未装但磁盘上留有上次中断的 `.part` 临时件；
     * - [Unverified]：成员在场可读，但清单缺成员摘要表（旧清单），本轮未做成员摘要比对；
     *   与 Python `cmd_check` 的 WARN「未校验」同义，不显示为完好。
     */
    enum class VerifyKind { InstalledOk, Broken, NotInstalled, OrphanPart, Unverified }

    /**
     * 校验结论：[kind] 归类，[brokenMembers] 为缺失 / 不可读成员（非损坏态为空），[note] 人读说明。
     *
     * 摘要比对字段（X99）：[digestChecked] 表示本轮是否真做了摘要比对；[digestMismatch] 为摘要不符的
     * 片 / 成员标识；[expectedDigest] 为清单登记摘要，[actualDigest] 为实测 / 记录摘要（取不到 null）。
     * 未做摘要比对时 [digestChecked] = false，结论归 [VerifyKind.Unverified]，不把「在场可读」记成「摘要完好」。
     */
    data class VerifyOutcome(
        val kind: VerifyKind,
        val brokenMembers: List<String>,
        val note: String,
        val digestChecked: Boolean = false,
        val digestMismatch: List<String> = emptyList(),
        val expectedDigest: String = "",
        val actualDigest: String? = null,
    )

    /**
     * 列表行不可变快照。
     *
     * @param missing 体检报告 Missing 桶（兜底 [DataAssets.missSnapshot]）是否命中本片成员（缺片标记，用于待补提示）。
     * @param sourceUrl 分发地址；P0 内置为 null。
     * @param updatedAt 单片时间戳：已装为索引落位时刻（回落成员 mtime），未装显「未安装」。
     * @param digestShort 清单 `sha256` 前 8 位标识；清单无摘要显「—」。
     * @param minCore 清单 `minCoreVersion` 真实字段；空串显「—」。
     * @param builtAt 清单根 `generatedAtUtc` 包体生成时间；解析失败显「—」。
     */
    data class PackView(
        val packId: String,
        val tier: PackTier,
        val title: String,
        val category: String,
        val bytes: Long,
        val installed: Boolean,
        val chosen: Boolean,
        val missing: Boolean,
        val verify: VerifyKind,
        val brokenMembers: List<String>,
        val sourceLabel: String,
        val sourceUrl: String?,
        val updatedAt: String,
        val memberCount: Int,
        val digestShort: String,
        val minCore: String,
        val builtAt: String,
    )

    /** 动作结论：成功 / 失败 / 边界（断网 / 磁盘不足 / 损坏），边界带可重试入口所需的实测信息。 */
    sealed interface ActionResult {

        /** 动作成功；[message] 为人读结论，回显在横幅。 */
        data class Done(val message: String) : ActionResult

        /** 动作失败；[message] 带原因，横幅给重试触点。 */
        data class Failed(val message: String) : ActionResult

        /**
         * 边界拦截。
         * @param kind 边界归类：断网 / 磁盘不足 / 包损坏。
         * @param message 人读说明与下一步动作。
         * @param freeBytes 实测剩余字节（取不到 -1，仅磁盘边界填）。
         * @param needBytes 预检所需字节（仅磁盘边界填）。
         */
        data class Boundary(
            val kind: BoundaryKind,
            val message: String,
            val freeBytes: Long = -1L,
            val needBytes: Long = -1L,
        ) : ActionResult
    }

    /** 边界三类：与任务四件之「状态与边界」一一对应。 */
    enum class BoundaryKind { Offline, StorageFull, Corrupted }

    /** 装配当前清单快照；清单装配异常向上抛，由页面回落错误态，不在本件造一份假清单。 */
    suspend fun snapshot(): List<PackView> = withContext(Dispatchers.IO) {
        val manifest = DataAssets.manifest
        val builtAt = manifestGeneratedAt()
        // 基线行复用 PackRuntime.rows()：已装 / 选中 / 缺片口径与既有批次编排一致，本件只叠校验与来源信息。
        // 快照层只做成员在场轻核对；分块哈希深校验走 [verify] / [repairPack]，不在装配快照里吃整表 IO。
        // 成员在场 / mtime 读取走 IO 调度，主线程不碰磁盘。
        PackRuntime.rows().map { row: PackRow ->
            val spec = manifest.specOf(row.packId)
            val entry = DataAssets.store.entryOf(row.packId)
            val verify = verifySpec(row.tier, packId = row.packId, hasEntry = entry != null)
            val (sourceLabel, sourceUrl) = sourceOf(row.packId, row.tier)
            PackView(
                packId = row.packId,
                tier = row.tier,
                title = row.title,
                category = categoryOf(row.packId),
                bytes = row.bytes,
                installed = row.installed,
                chosen = row.chosen,
                missing = row.missing,
                verify = verify.kind,
                brokenMembers = verify.brokenMembers,
                sourceLabel = sourceLabel,
                sourceUrl = sourceUrl,
                updatedAt = installedAtLabel(row, entry, spec),
                memberCount = spec?.memberPaths?.size ?: 0,
                digestShort = spec?.sha256?.takeIf { it.isNotEmpty() }?.take(8) ?: "—",
                minCore = spec?.minCoreVersion?.takeIf { it.isNotEmpty() } ?: "—",
                builtAt = builtAt,
            )
        }
    }

    /** 页面级版本信息：App 版本号 + 清单包体生成时间；任一读不到显「—」。 */
    fun pageMeta(): Pair<String, String> {
        val appVersion = runCatching { BuildConfig.VERSION_NAME }.getOrNull()?.takeIf { it.isNotEmpty() } ?: "—"
        return appVersion to manifestGeneratedAt()
    }

    /**
     * 体检一句话摘要：首轮体检报告在场时回读 `HealthEntry` 摘要；入口缺席 / 未体检返 null，
     * 页面不造体检文案；读入口只取最近一轮报告快照，不触发新探测，异常兜底 null 不抛穿透。
     */
    fun healthSummaryLine(): String? = runCatching {
        resolveHealthRead(
            report = HealthBootstrap.entry()?.lastReport(),
            missSnapshot = DataAssets.missSnapshot(),
        ).summaryLine
    }.getOrNull()

    /**
     * 单片重校验（X99 深校验）：成员在场 → 逐件分块哈希可读 → 摘要比对。
     * 纯读盘，不下载不删件；摘要比对口径见 [verifyDeep]。
     */
    suspend fun verify(packId: String): VerifyOutcome = withContext(Dispatchers.IO) {
        val spec = DataAssets.manifest.specOf(packId)
            ?: return@withContext VerifyOutcome(VerifyKind.NotInstalled, emptyList(), "清单未登记 $packId")
        verifyDeep(spec)
    }

    /**
     * 单片下载：探测分发源 → 空间预检 → 断点续传下载 → 校验安装；进度回填 [progress]。
     * P0 内置片不进下载链，直接回成功结论。
     */
    suspend fun downloadPack(packId: String): ActionResult = withContext(Dispatchers.IO) {
        val spec = DataAssets.manifest.specOf(packId)
            ?: return@withContext ActionResult.Failed("清单未登记 $packId，无法校验摘要与成员")
        if (spec.tier == PackTier.P0) {
            return@withContext ActionResult.Done("内置基础包随 APK 装机，无需下载")
        }

        // 前置探测：基址不可达时不进既有下载链，按判定给用户能自救的下一步动作。
        val verdict = probeSource()
        if (verdict != SourceVerdict.Ok) {
            return@withContext ActionResult.Boundary(BoundaryKind.Offline, sourceHint(verdict))
        }
        when (val guard = StorageGuard(disk).ensure(spec.bytes)) {
            is StorageGuard.GuardResult.Denied ->
                return@withContext ActionResult.Boundary(
                    BoundaryKind.StorageFull, guard.reason, guard.free, guard.need,
                )
            StorageGuard.GuardResult.Ok -> Unit
        }

        val part = partPath(packId)
        // 清掉上一轮残留的半截 .part，避免把旧临时件当本次源包续传。
        disk.delete(part)
        _progress.value = PackProgress(packId, 0L, spec.bytes, PackState.Queued)

        val download = downloader.download(
            spec = spec,
            url = packUrl(spec),
            partPath = part,
            onProgress = { downloaded, total ->
                _progress.value = PackProgress(packId, downloaded, total, PackState.Downloading)
            },
            isCancelled = { false },
        )
        when (download) {
            is DownloadOutcome.Cancelled ->
                return@withContext ActionResult.Failed("下载已取消：$packId（断点保留，可续传）")
            is DownloadOutcome.Failed ->
                return@withContext ActionResult.Boundary(
                    BoundaryKind.Corrupted,
                    "下载失败：$packId（${download.reason}，共 ${download.attempts} 次尝试）",
                )
            is DownloadOutcome.Done -> Unit
        }

        _progress.value = PackProgress(packId, spec.bytes, spec.bytes, PackState.Verifying)
        when (val outcome = installer.install(spec)) {
            is InstallOutcome.Done -> {
                _progress.value = PackProgress(packId, spec.bytes, spec.bytes, PackState.Done)
                ActionResult.Done("数据包已安装：${spec.packId}")
            }
            is InstallOutcome.Failed -> {
                _progress.value = PackProgress(packId, spec.bytes, spec.bytes, PackState.Failed)
                ActionResult.Boundary(
                    BoundaryKind.Corrupted,
                    "安装失败：${outcome.packId}（${outcome.reason}），可重新下载或本地导入",
                )
            }
            is InstallOutcome.Cancelled ->
                ActionResult.Failed("安装已取消：${outcome.packId}（${outcome.reason}）")
        }
    }

    /**
     * 一键修复损坏片（X99）：先复校验，完好则不重下；损坏则走既有下载安装链，
     * 重装后再复校验，结论回显。链路探测 / 空间预检 / 摘要闸全部复用 [downloadPack]，不另造下载口。
     *
     * 结论口径：重装后仍损坏归 [BoundaryKind.Corrupted] 并带缺成员 / 摘要不符实测信息；
     * 断网 / 磁盘不足沿 [downloadPack] 原边界透出，不在此吞成成功。
     */
    suspend fun repairPack(packId: String): ActionResult = withContext(Dispatchers.IO) {
        val current = verify(packId)
        if (current.kind == VerifyKind.InstalledOk) {
            return@withContext ActionResult.Done("${packId} 复核完好，无需重下")
        }

        val download = downloadPack(packId)
        if (download !is ActionResult.Done) return@withContext download

        // 重装落位后旧成员摘要缓存整包作废：新片字节可能全换，快照键虽也会变，这里显式摘除兜底。
        PackIntegrity.MemberDigestCache.evict(packId)
        val after = verify(packId)
        when (after.kind) {
            VerifyKind.InstalledOk ->
                ActionResult.Done("已重装并复核完好：$packId")
            VerifyKind.Broken ->
                ActionResult.Boundary(
                    BoundaryKind.Corrupted,
                    "重装后仍损坏：$packId（${after.note}；缺 / 不可读 ${after.brokenMembers.size} 个成员）",
                )
            VerifyKind.NotInstalled ->
                ActionResult.Failed("重装后未登记：$packId（${after.note}）")
            VerifyKind.OrphanPart ->
                ActionResult.Failed("重装后残留临时件：$packId（${after.note}）")
            // 重装后仍落未校验：成员在场可读，仅清单缺摘要表；不算损坏，如实透出未校验结论。
            VerifyKind.Unverified ->
                ActionResult.Done("已重装：$packId 成员在场；清单缺成员摘要表，未做摘要比对")
        }
    }

    /**
     * 一键补齐全部缺失：探测 → 整批空间预检 → 选中所有未装片 → 走既有批次编排。
     * 档位 / 网络 / 预算 / 依赖闸由 core Planner 收口；推迟片原因汇进结论文案。
     */
    suspend fun fillAll(): ActionResult = withContext(Dispatchers.IO) {
        val pending = DataAssets.manifest.specs.filter {
            it.tier != PackTier.P0 && !DataAssets.store.isInstalled(it.packId)
        }
        if (pending.isEmpty()) return@withContext ActionResult.Done("没有需要补齐的数据包")

        val verdict = probeSource()
        if (verdict != SourceVerdict.Ok) {
            return@withContext ActionResult.Boundary(BoundaryKind.Offline, sourceHint(verdict))
        }
        val pendingBytes = pending.sumOf { it.bytes }
        when (val guard = StorageGuard(disk).ensure(pendingBytes)) {
            is StorageGuard.GuardResult.Denied ->
                return@withContext ActionResult.Boundary(
                    BoundaryKind.StorageFull, guard.reason, guard.free, guard.need,
                )
            StorageGuard.GuardResult.Ok -> Unit
        }

        // 选中全部未装片；选择集持久化，用户事后可在各行撤选。
        pending.forEach { PackRuntime.setChosen(it.packId, true) }
        val conclusion = PackRuntime.runOnce()
        val failure = PackRuntime.lastError
        ActionResult.Done(
            if (failure.isNullOrBlank()) conclusion else "$conclusion；$failure",
        )
    }

    /**
     * 一键重校验全部：逐片走 [verify] 深校验（成员在场 → 分块哈希可读 → 摘要比对），
     * 汇总完好 / 损坏 / 未装 / 残留临时件计数与损坏片名单；摘要不符片单独点名。
     */
    suspend fun reverifyAll(): ActionResult = withContext(Dispatchers.IO) {
        var ok = 0
        var broken = 0
        var missing = 0
        var orphan = 0
        var unverified = 0
        val brokenIds = ArrayList<String>()
        val digestBadIds = ArrayList<String>()
        for (spec in DataAssets.manifest.specs) {
            val outcome = verify(spec.packId)
            when (outcome.kind) {
                VerifyKind.InstalledOk -> ok++
                VerifyKind.Broken -> {
                    broken++
                    brokenIds.add(spec.packId)
                    if (outcome.digestChecked && outcome.digestMismatch.isNotEmpty()) {
                        digestBadIds.add(spec.packId)
                    }
                }
                VerifyKind.NotInstalled -> missing++
                VerifyKind.OrphanPart -> orphan++
                // 旧清单未校验片：既不计完好，也不计损坏，单列计数透出（对齐 Python WARN 归集）。
                VerifyKind.Unverified -> unverified++
            }
        }
        val message = buildString {
            append("重校验完成：完好 $ok")
            if (broken > 0) {
                append("，损坏 $broken（${brokenIds.joinToString("、")}")
                if (digestBadIds.isNotEmpty()) append("；摘要不符：${digestBadIds.joinToString("、")}")
                append("）")
            }
            if (unverified > 0) append("，未校验 $unverified")
            if (missing > 0) append("，未装 $missing")
            if (orphan > 0) append("，残留临时件 $orphan")
        }
        ActionResult.Done(message)
    }

    /** 移除一片：摘索引、删正式目录与残留临时件 / 暂存目录；未登记返失败结论。 */
    suspend fun remove(packId: String): ActionResult = withContext(Dispatchers.IO) {
        val hit = PackRuntime.uninstall(packId)
        if (hit) {
            // 卸载同时摘成员摘要缓存：残留缓存条目无索引记录可对照，避免下次复校吃旧值。
            PackIntegrity.MemberDigestCache.evict(packId)
        }
        if (hit) {
            ActionResult.Done("已移除：$packId")
        } else {
            ActionResult.Failed("该片未登记或已移除：$packId")
        }
    }

    /** 本地 zip 导入：委托既有导入链路（拷 .part → 校验摘要与成员 → 原子落位）。 */
    suspend fun importLocal(packId: String, uri: Uri): ActionResult = withContext(Dispatchers.IO) {
        runCatching { PackRuntime.importLocal(packId, uri) }
            .fold(
                onSuccess = { ActionResult.Done(it) },
                onFailure = { ActionResult.Failed(it.message ?: "导入失败：$packId") },
            )
    }

    // ── 内部口径 ──────────────────────────────────────────────────────────────

    /**
     * 单片轻核对（快照层用）：与深校验同一套成员在场口径，不在顶部把任一档位直归完好。
     * 不读成员字节、不算哈希，避免装配快照吃整表 IO。
     *
     * 档位口径：P0 内置成员在 APK assets，经资产源判在场；其余档位无索引记录即残留临时件 / 未装。
     * 成员在场但清单缺成员摘要表时归 [VerifyKind.Unverified]，不显完好（与深校验同口径）。
     */
    private fun verifySpec(tier: PackTier, packId: String, hasEntry: Boolean): VerifyOutcome {
        if (!hasEntry && tier != PackTier.P0) {
            return if (disk.exists(partPath(packId))) {
                VerifyOutcome(VerifyKind.OrphanPart, emptyList(), "残留下载临时件，可继续下载")
            } else {
                VerifyOutcome(VerifyKind.NotInstalled, emptyList(), "未安装")
            }
        }
        val spec = DataAssets.manifest.specOf(packId)
        val broken = spec?.memberPaths.orEmpty().filterNot { memberAccessible(packId, it) }
        if (broken.isNotEmpty()) {
            return VerifyOutcome(VerifyKind.Broken, broken, "缺 ${broken.size} 个成员")
        }
        return if (spec?.memberDigests.isNullOrEmpty()) {
            VerifyOutcome(VerifyKind.Unverified, emptyList(), "成员在场可读；清单缺成员摘要表，未做摘要比对")
        } else {
            VerifyOutcome(VerifyKind.InstalledOk, emptyList(), "成员齐全")
        }
    }

    /**
     * 单片深校验（X99 / X105 / X116）：在轻核对之上逐件分块哈希读盘，再做摘要比对。
     *
     * 比对口径（回源真实字段，不伪造对照值）：
     * - 缺成员 / 成员不可读 → [VerifyKind.Broken]，点名具体成员；
     * - 索引记录摘要 ↔ 清单摘要：记录被改或片体被更新会现形（仅 P1+ 有落盘记录，P0 跳过此闸）；
     * - 成员级摘要（X105）：清单 `memberDigests` 非空时逐件重算成员字节哈希与登记值比对，
     *   不一致点名到 `片:成员`；全部一致归 [VerifyKind.InstalledOk] 且 [VerifyOutcome.digestChecked]=true；
     * - 旧清单不带成员摘要表时，成员在场可读但本轮未做摘要比对，归 [VerifyKind.Unverified]，
     *   [VerifyOutcome.digestChecked] 如实标 false，文案不写「摘要完好」；
     * - P0 内置片与 P1+ 走同一套在场 / 可读 / 摘要链，不在顶部直归完好（对齐 Python `cmd_check`）。
     */
    private fun verifyDeep(spec: PackSpec): VerifyOutcome {
        // P0 内置片不进已装索引；其余档位无索引记录即残留临时件 / 未装。
        val entry = DataAssets.store.entryOf(spec.packId)
        if (entry == null && spec.tier != PackTier.P0) {
            return if (disk.exists(partPath(spec.packId))) {
                VerifyOutcome(VerifyKind.OrphanPart, emptyList(), "残留下载临时件，可继续下载")
            } else {
                VerifyOutcome(VerifyKind.NotInstalled, emptyList(), "未安装")
            }
        }

        val members = spec.memberPaths
        val missing = members.filterNot { memberAccessible(spec.packId, it) }
        if (missing.isNotEmpty()) {
            return VerifyOutcome(VerifyKind.Broken, missing, "缺 ${missing.size} 个成员")
        }

        // 逐件分块哈希：读不出流 / 中途读失败计入不可读成员；哈希值本身留作后续比对口。
        val unreadable = ArrayList<String>()
        for (member in members) {
            if (memberDigestStream(spec.tier, spec.packId, member) == null) {
                unreadable.add(member)
            }
        }
        if (unreadable.isNotEmpty()) {
            return VerifyOutcome(VerifyKind.Broken, unreadable, "${unreadable.size} 个成员不可读")
        }

        // 归档摘要闸：仅对有落盘记录的 P1+ 比对；P0 无索引记录，跳过此闸。
        if (entry != null) {
            val recorded = entry.sha256
            if (recorded.isNotEmpty() && !recorded.equals(spec.sha256, ignoreCase = true)) {
                return VerifyOutcome(
                    VerifyKind.Broken,
                    emptyList(),
                    "索引摘要与清单不符",
                    digestChecked = true,
                    digestMismatch = listOf(spec.packId),
                    expectedDigest = spec.sha256,
                    actualDigest = recorded,
                )
            }
        }

        val memberDigests = spec.memberDigests
        if (memberDigests.isEmpty()) {
            // 旧清单口径：成员在场可读，但没有成员摘要表可对照；显「未校验」，不归完好（对齐 Python WARN）。
            return VerifyOutcome(
                VerifyKind.Unverified,
                emptyList(),
                "成员在场可读；清单缺成员摘要表，未做摘要比对",
                digestChecked = false,
            )
        }

        // 摘要表部分缺项：在册成员在摘要表里没有登记值，属清单 / 打包缺陷，按硬不符收口，不静默默认通过。
        val digestMissing = members.filter { !memberDigests.containsKey(it) }
        if (digestMissing.isNotEmpty()) {
            return VerifyOutcome(
                VerifyKind.Broken,
                digestMissing,
                "清单摘要表缺成员：${digestMissing.joinToString("、")}",
                digestChecked = true,
                digestMismatch = digestMissing.map { "${spec.packId}:$it" },
            )
        }

        // 成员级摘要逐件比对：实测摘要先走读侧缓存，未命中再读盘重算；对照值永远取清单登记值。
        val snapshot = digestSnapshot(spec, entry)
        val mismatches = ArrayList<String>()
        var firstActual: String? = null
        for (member in members) {
            val expected = memberDigests[member]!!
            val actual = PackIntegrity.MemberDigestCache.cached(disk, spec.packId, snapshot, member)
                ?: memberDigestStream(spec.tier, spec.packId, member)?.also {
                    PackIntegrity.MemberDigestCache.store(disk, spec.packId, snapshot, member, it)
                }
            if (actual == null) continue // 读不出流已在上方不可读段收口，这里不重复点名
            if (!actual.equals(expected, ignoreCase = true)) {
                mismatches.add(member)
                if (firstActual == null) firstActual = actual
            }
        }
        // 本片成员摘要批量回写旁路文件；写失败不影响本轮结论（缓存下次复校再重建）。
        PackIntegrity.MemberDigestCache.persist(disk)
        if (mismatches.isNotEmpty()) {
            return VerifyOutcome(
                VerifyKind.Broken,
                mismatches,
                "成员摘要不符：${mismatches.joinToString("、")}",
                digestChecked = true,
                digestMismatch = mismatches.map { "${spec.packId}:$it" },
                expectedDigest = memberDigests[mismatches.first()].orEmpty(),
                actualDigest = firstActual,
            )
        }
        return VerifyOutcome(
            VerifyKind.InstalledOk,
            emptyList(),
            "成员在场可读；成员摘要逐件比对一致",
            digestChecked = true,
        )
    }

    /**
     * 单片时间戳（X99）：已装优先索引记录 `installedAt`，记录缺失 / 时刻无效回落成员文件最新 mtime；
     * 未装显「未安装」，不回落清单生成时间；P0 内置显「内置」。
     */
    private fun installedAtLabel(row: PackRow, entry: InstalledEntry?, spec: PackSpec?): String {
        if (row.tier == PackTier.P0) return "内置"
        if (!row.installed) return "未安装"
        val recorded = entry?.installedAt?.toLongOrNull()
        if (recorded != null && recorded > 0L) return formatEpoch(recorded)
        val members = spec?.memberPaths.orEmpty()
        val mtime = PackIntegrity.newestMemberMtime(appCtx.filesDir, row.packId, members)
        if (mtime > 0L) return formatEpoch(mtime)
        return "—"
    }

    /** 来源归类：P0 内置；其余挂分发源 Release 台账，地址按 packId 拼 zip。 */
    private fun sourceOf(packId: String, tier: PackTier): Pair<String, String?> {
        if (tier == PackTier.P0) return "APK 内置" to null
        return "分发源 data-packs-v1" to "$BASE_DOWNLOAD_URL$packId.zip"
    }

    /** 分发源探测结论：与 core 探测判定同族，本层自包含装配，不引外部探测件。 */
    private enum class SourceVerdict { Ok, NotPublished, Timeout, NetworkError, Stale }

    /** HEAD 探一次基址并收口判定；异常 / 断连归 NetworkError，耗时突破预算归 Timeout。 */
    private fun probeSource(): SourceVerdict {
        val start = System.currentTimeMillis()
        val code = runCatching { headStatus(BASE_DOWNLOAD_URL) }.getOrNull()
            ?: return SourceVerdict.NetworkError
        val elapsed = System.currentTimeMillis() - start
        if (elapsed > PROBE_TIMEOUT_MS) return SourceVerdict.Timeout
        return when (code) {
            in 200..299 -> SourceVerdict.Ok
            404, 403 -> SourceVerdict.NotPublished
            410 -> SourceVerdict.Stale
            in 500..599 -> SourceVerdict.NetworkError
            else -> SourceVerdict.NetworkError
        }
    }

    /** HEAD 取状态码，不取响应体；finally 断连避免句柄泄漏。 */
    private fun headStatus(url: String): Int {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = PROBE_CONNECT_TIMEOUT_MS
            readTimeout = PROBE_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "HEAD"
        }
        return try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    /** 探测结论 → 人读提示：每类都带下一步动作，不留「未知错误」空白口径。 */
    private fun sourceHint(v: SourceVerdict): String = when (v) {
        SourceVerdict.Ok -> "分发源可达，可以继续下载。"
        SourceVerdict.NotPublished -> "数据包分发源尚未发布，请用本地 zip 导入。"
        SourceVerdict.Timeout -> "连接分发源超时，当前网络可能较慢；请检查网络后重试，仍不可用时改用本地 zip 导入。"
        SourceVerdict.NetworkError -> "分发源暂时不可用（服务端异常）；请稍后重试，仍不可用时改用本地 zip 导入。"
        SourceVerdict.Stale -> "该数据包已从分发源永久下线；请更新 App 后重试，或使用本地 zip 导入。"
    }

    /** 片地址：根地址 + `<packId>.zip`；换分发地址只改 [BASE_DOWNLOAD_URL]。 */
    private fun packUrl(spec: PackSpec): String = "$BASE_DOWNLOAD_URL${spec.packId}.zip"

    /** `.part` 临时件相对路径；与 core `PackLayout.part(packId)` 同口径。 */
    private fun partPath(packId: String): String = "$PACK_ROOT/$packId.part"

    /** 正式目录下成员落位相对路径；与 core `PackLayout.memberFile` 同口径。 */
    private fun memberPath(packId: String, member: String): String = "$PACK_ROOT/$packId/$member"

    /** 成员在场口径：磁盘正式目录优先，回落内置资产源（P0 成员在 APK assets）。 */
    private fun memberAccessible(packId: String, member: String): Boolean =
        disk.exists(memberPath(packId, member)) || DataAssets.exists(member)

    /** 成员实测摘要：P0 走资产源流，P1+ 走磁盘接缝流；两路哈希口径见 [PackIntegrity.digestOf]。 */
    private fun memberDigestStream(tier: PackTier, packId: String, member: String): String? =
        when (tier) {
            PackTier.P0 -> PackIntegrity.digestOf { DataAssets.open(member) }
            else -> PackIntegrity.memberDigest(disk, packId, member)
        }

    /** 成员摘要缓存快照键：索引记录 + 清单版本 + 摘要表指纹，任一段变化整包缓存作废。 */
    private fun digestSnapshot(spec: PackSpec, entry: InstalledEntry?): String =
        PackIntegrity.MemberDigestCache.snapshotKey(
            entry?.sha256.orEmpty(),
            entry?.installedAt.orEmpty(),
            manifestGeneratedAt(),
            spec.memberDigests,
        )

    /** packId → 分类短名：用于行内分类徽标；认不出归「数据」。 */
    private fun categoryOf(packId: String): String {
        val id = packId.lowercase()
        return when {
            id.contains("books") -> "古籍"
            id.contains("map") || id.contains("geo") -> "地图"
            id.contains("people") -> "人物"
            id.contains("entity") -> "人物实体"
            id.contains("en-dict") || id.contains("dict") || id.contains("lexicon") -> "词典"
            id.contains("poetry") -> "诗词"
            id.contains("reading") -> "阅读语料"
            id.contains("height") -> "地形高程"
            id.contains("root-data") -> "基础语料"
            id.contains("core") -> "内核基础"
            id.contains("builtin") -> "内置基础"
            else -> "数据"
        }
    }

    /** 已装落位时刻格式化：epoch 毫秒 → `yyyy-MM-dd HH:mm`；取不到给「—」。 */
    private fun formatEpoch(epochMs: String): String =
        epochMs.toLongOrNull()?.let { formatEpoch(it) } ?: "—"

    /** 已装落位时刻格式化（Long 口径）：≤ 0 视为取不到，给「—」。 */
    private fun formatEpoch(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
    }

    /** 清单根节点 `generatedAtUtc`：只读资产清单文本做正则抽取；缺件 / 解析失败显「—」，不编时间。 */
    private fun manifestGeneratedAt(): String {
        val text = runCatching {
            DataAssets.open(PackManifest.MANIFEST_PATH)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return "—"
        val match = Regex("\"generatedAtUtc\"\\s*:\\s*\"([^\"]+)\"").find(text)
        return match?.groupValues?.get(1) ?: "—"
    }

    /** 探测超时上限 2500ms：轻量探测只问状态码，弱网下不至于秒断，也不长期挂住槽位。 */
    private const val PROBE_TIMEOUT_MS: Long = 2_500L

    /** HEAD 建连超时 1500ms：小于探测总预算，避免单轮挂死下载槽位。 */
    private const val PROBE_CONNECT_TIMEOUT_MS: Int = 1_500

    /** HEAD 读超时 1500ms：只取状态码不读响应体，与建连超时对齐。 */
    private const val PROBE_READ_TIMEOUT_MS: Int = 1_500
}
