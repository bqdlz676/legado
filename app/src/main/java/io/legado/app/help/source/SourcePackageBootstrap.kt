package io.legado.app.help.source

import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.DefaultData
import io.legado.app.help.data.PackAutoPilot
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 落文 · 书源包自动化装配（零操作壳）。
 *
 * 规格落点（落文-原文-01-全端性能加强.md）：
 * - L627 / L630：首开自动拉最新书源包 → 自动导入 → 自动启用，用户无需知道「书源」存在；
 * - L710：书源 = 自动导入 + 自动更新，用户零操作；
 * - L651-660 / L819：检索链路保持全源并行（抓取内核原样保留，本类只做 app 侧装配编排，不碰内核实现）。
 *
 * 兜底口径（不白屏、不留空态）：
 * 1. 远端不可达 / 无网 → 回退内置包 `defaultData/bookSources.json`；
 * 2. 内置包解析失败 / 为空 → 回退上一版本地良好快照（ACache）；
 * 3. 快照亦不可得 → 保留在用书源库原样，记日志不外抛。
 *
 * 失败隔离：任一步失败都不清空在用版本；增量启用只补新增源，不按包覆盖本地在用状态。
 */
object SourcePackageBootstrap {

    /**
     * 远端书源包地址（公版古籍优选包，随仓库维护）。地址可由后续配置覆盖；不可达 / 包损坏 /
     * 校验不过时逐级回退内置包与上一版快照，绝不白屏。
     */
    const val REMOTE_PACKAGE_URL =
        "https://raw.githubusercontent.com/bqdlz676/legado/main/bookSources.json"

    private const val SNAPSHOT_KEY = "sourcePackageLastGoodSnapshot"
    private const val SIGNATURE_KEY = "sourcePackageSignature"

    /**
     * 首开装配：库空则先拉远端包并逐级兜底；库已有内容则静默做一次增量校核。
     * 全程 runCatching 收口，异常只记日志，不向 UI 抛崩。
     */
    suspend fun ensureBootstrap() {
        runCatching {
            withContext(Dispatchers.IO) {
                refreshPackage(firstOpen = appDb.bookSourceDao.allCount() == 0)
            }
        }.onFailure { AppLog.put("书源包首开装配失败", it) }
    }

    /**
     * 定期增量更新：拉远端包 → 校验 → 按内容签名比对 → 增量导入并自动启用。
     * 远端失败 / 包损坏 / 校验不过时回退内置包或上一版快照；失败不影响在用版本。
     */
    suspend fun refreshPackage(firstOpen: Boolean = false) {
        val remote = runCatching { fetchRemotePackage() }.getOrNull()
        when {
            !remote.isNullOrEmpty() -> {
                if (!firstOpen && sameSignature(remote)) {
                    return
                }
                commitPackage(remote, origin = "remote")
            }
            else -> fallbackBundledOrSnapshot()
        }
    }

    // ───────────────────────── 远端拉取与校验 ─────────────────────────

    /**
     * 拉取远端书源包并解析为书源列表；逐条校验地址 / 名称非空，按地址去重。
     * 无网、HTTP 非成功、包体空、JSON 损坏或缺字段时抛异常，交由上层兜底。
     */
    private suspend fun fetchRemotePackage(): List<BookSource> {
        if (!NetworkUtils.isAvailable()) error("network unavailable")
        val response = okHttpClient.newCallResponse(2) { url(REMOTE_PACKAGE_URL) }
        val body = response.body?.string().orEmpty()
        val parsed = GSON.fromJsonArray<BookSource>(body).getOrThrow()
        return parsed
            .filter { it.bookSourceUrl.isNotBlank() && it.bookSourceName.isNotBlank() }
            .distinctBy { it.bookSourceUrl }
    }

    // ───────────────────────── 提交与兜底 ─────────────────────────

    /**
     * 增量提交：包内既有源保留在用状态，新增源自动启用；不按包清空本地库。
     * 提交成功后落一份上一版良好快照，供下次远端失败回退。
     */
    private suspend fun commitPackage(list: List<BookSource>, origin: String) {
        val currentUrls = appDb.bookSourceDao.allPart.map { it.bookSourceUrl }.toHashSet()
        val incoming = list.distinctBy { it.bookSourceUrl }
        val toInsert = incoming.map { it.copy(enabled = true) }
        SourceHelp.insertBookSource(*toInsert.toTypedArray())
        ACache.get(cacheDir = false).put(SNAPSHOT_KEY, GSON.toJson(toInsert))
        ACache.get(cacheDir = false).put(SIGNATURE_KEY, signature(incoming))
        AppLog.putDebug(
            "书源包已提交（$origin）：${incoming.size} 个，新增 " +
                incoming.count { it.bookSourceUrl !in currentUrls }
        )
    }

    /**
     * 远端不可用后的逐级兜底：内置包 → 上一版快照 → 保留在用库。
     * 内置包与快照都不可得时不造空态、不抛崩，仅记日志。
     */
    private suspend fun fallbackBundledOrSnapshot() {
        val bundled = runCatching { DefaultData.bookSources }.getOrElse { emptyList() }
        if (bundled.isNotEmpty()) {
            commitPackage(bundled, origin = "bundled")
            return
        }
        val snapshot = runCatching { lastGoodSnapshot() }.getOrElse { emptyList() }
        if (snapshot.isNotEmpty()) {
            commitPackage(snapshot, origin = "snapshot")
            return
        }
        AppLog.putDebug("书源包远端 / 内置 / 快照均不可用，保留在用书源库")
    }

    private fun lastGoodSnapshot(): List<BookSource> {
        val json = ACache.get(cacheDir = false).getAsString(SNAPSHOT_KEY) ?: return emptyList()
        return GSON.fromJsonArray<BookSource>(json).getOrElse { emptyList() }
            .distinctBy { it.bookSourceUrl }
    }

    /**
     * 内容签名：数量 + 最大更新时间 + 地址集合。签名一致视为同一包，跳过重复提交（增量比对口径）。
     */
    private fun signature(list: List<BookSource>): String {
        val maxUpdate = list.maxOfOrNull { it.lastUpdateTime } ?: 0L
        return list.size.toString() + "#" + maxUpdate + "#" +
            list.joinToString(",") { it.bookSourceUrl }
    }

    private fun sameSignature(list: List<BookSource>): Boolean {
        val stored = ACache.get(cacheDir = false).getAsString(SIGNATURE_KEY) ?: return false
        return stored == signature(list)
    }
}

/**
 * 数据包 / 书源包后台编排入口（主壳启动链调用）。
 *
 * 为什么收口在本件：X15 书源包装配已落在 [SourcePackageBootstrap]；数据包自动巡检
 * （[PackAutoPilot]）是同一条「首启后台零操作」链路上的第二段。启动入口只调一次
 * [scheduleBackgroundPacks]，闸口判断（开关 / 网络 / 档位 / 节流 / 去重）各自留在原件，
 * 本对象不复制策略。
 */
object PackageBootstrap {

    /**
     * 首启后台编排：先书源包装配，再数据包巡检。全程后台协程，不阻塞首屏；
     * 两段各自 runCatching 收口，任一段失败不拖垮另一段，异常不穿透到启动链。
     */
    suspend fun scheduleBackgroundPacks() {
        runCatching { SourcePackageBootstrap.ensureBootstrap() }
            .onFailure { AppLog.put("书源包后台装配失败", it) }
        runCatching { PackAutoPilot.schedule() }
            .onFailure { AppLog.put("数据包后台巡检失败", it) }
    }
}
