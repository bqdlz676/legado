package io.legado.app.ui.map.globe.astro.data

import android.content.res.AssetManager
import io.legado.app.constant.AppLog

/**
 * 内置层 L0 星表解析器（与目录模型 [StarCatalog] 拆分）：只负责把 CSV 行解析成扁平原始数组，
 * 不持有金字塔增量层状态；目录模型保留 L0 访问器与金字塔并入链路。
 *
 * 空态口径：内置表缺失 / 损坏 / 零行时不抛、不返 null，收敛为 `isPlaceholder = true` 的空目录；
 * 失败原因与计数写进 `importReport` 并经 [AppLog] 落一条日志，不静默吞坏行。
 */
internal object StarCatalogParser {

    private const val ASSET_PATH = "astro/stars.csv"

    /**
     * 从 `assets/astro/stars.csv` 加载内置星表。
     *
     * 任何失败（assets 缺失、文件读不出、列不全、零行）都收敛为占位态星表，绝不向上抛；
     * 失败原因与计数写进 `importReport` 并落 AppLog 留痕，不静默。
     */
    fun fromAssets(assets: AssetManager?): StarCatalog {
        if (assets == null) return placeholder("assets=null：目录句柄缺失，回落占位态")
        val rows: List<Array<String>> = try {
            assets.open(ASSET_PATH).bufferedReader().useLines { lines ->
                val out = ArrayList<Array<String>>()
                var headerSkipped = false
                for (line in lines) {
                    if (!headerSkipped) { headerSkipped = true; continue }
                    if (line.isBlank()) continue
                    out.add(line.split(',').toTypedArray())
                }
                out
            }
        } catch (e: Exception) {
            val report = "assets 读取异常：${e.javaClass.simpleName}，回落占位态"
            runCatching { AppLog.put("星表导入留痕 · $report") }
            return placeholder(report)
        }

        if (rows.isEmpty()) return placeholder("rows=0：内置表为空，回落占位态")
        val catalog = parseRows(rows)
        runCatching { AppLog.put("星表导入留痕 · ${catalog.importReport}") }
        return catalog
    }

    /**
     * 纯解析入口（不碰 AssetManager，便于 JVM 单测构造夹具行）。
     * 坏行跳过并计数，不整表回退；有效行为 0 时收敛占位态。
     */
    internal fun parseRows(rows: List<Array<String>>): StarCatalog {
        val n = rows.size
        val ra = DoubleArray(n)
        val dec = DoubleArray(n)
        val mag = FloatArray(n)
        val ids = LongArray(n)
        val cons = arrayOfNulls<String>(n)
        val bv = DoubleArray(n)
        val idToIndex = HashMap<Long, Int>(n)

        var badCoord = 0
        var nanMag = 0
        var dupId = 0
        var k = 0
        val seen = HashSet<Long>()

        for (f in rows) {
            // 列序与生成脚本一致：id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,
            // hip,hd,colorBv,spectralType,distanceLy,constellation
            if (f.size < 13) { badCoord++; continue }
            val id = f[0].toLongOrNull() ?: run { badCoord++; continue }
            val raD = f[2].toDoubleOrNull() ?: run { badCoord++; continue }
            val decD = f[3].toDoubleOrNull() ?: run { badCoord++; continue }
            val mV = f[4].toFloatOrNull()
            if (raD < 0.0 || raD >= 360.0 || decD < -90.0 || decD > 90.0) { badCoord++; continue }
            if (mV == null || !mV.isFinite()) { nanMag++; continue }
            if (!seen.add(id)) { dupId++; continue }

            ids[k] = id
            ra[k] = raD
            dec[k] = decD
            mag[k] = mV
            cons[k] = f[12]
            bv[k] = f[9].toDoubleOrNull() ?: Double.NaN
            idToIndex[id] = k
            k++
        }

        val anomalies = badCoord + nanMag + dupId
        val report = "rows=$n badCoord=$badCoord nanMag=$nanMag dupId=$dupId"
        if (k == 0) return placeholder("$report · 有效行 0，回落占位态")

        @Suppress("UNCHECKED_CAST")
        return StarCatalog(
            size = k,
            isPlaceholder = false,
            raDeg = ra.copyOf(k),
            decDeg = dec.copyOf(k),
            magVt = mag.copyOf(k),
            ids = ids.copyOf(k),
            constellations = cons.copyOf(k) as Array<String>,
            colorBv = bv.copyOf(k),
            importReport = report,
            importAnomalies = anomalies,
            idToIndex = idToIndex,
        )
    }

    internal fun placeholder(report: String): StarCatalog = StarCatalog(
        size = 0,
        isPlaceholder = true,
        raDeg = DoubleArray(0),
        decDeg = DoubleArray(0),
        magVt = FloatArray(0),
        ids = LongArray(0),
        constellations = emptyArray(),
        colorBv = DoubleArray(0),
        importReport = report,
        importAnomalies = 0,
        idToIndex = emptyMap()
    )
}
