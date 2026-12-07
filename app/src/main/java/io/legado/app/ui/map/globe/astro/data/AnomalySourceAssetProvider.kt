package io.legado.app.ui.map.globe.astro.data

import android.content.res.AssetManager
import io.legado.app.core.anomaly.AnomalySourceIndex
import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceProvider
import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceRow
import io.legado.app.core.data.parse.AnomalySourceTable

/**
 * 生产侧异象史源表 Provider：`assets/anomaly/sources.tsv` → [AnomalySourceRow] 清单。
 *
 * 〔职责边界〕读盘 / UTF-8 解码收口在本接线门面；TSV 拆解 / 坏行留痕归 core
 * [AnomalySourceTable]；类型登记、锚点齐全度、冲突归 [AnomalySourceIndex]。本件不重算
 * 词表匹配、不排帧、不换算坐标。
 *
 * 〔失败口径〕assets 句柄为 null / 缺件 / 解码或解析异常一律回落空表；索引件回退纯内置
 * 兜底段，不抛穿透、不每帧重试、不造空白史源卡。只吃应用级 [AssetManager]，不存
 * Activity / Context 引用。
 */
class AnomalySourceAssetProvider(
    private val assets: AssetManager?,
) : AnomalySourceProvider {

    override fun loadExternalRows(): List<AnomalySourceRow> {
        val manager = assets ?: return emptyList()
        return try {
            val text = manager.open(ASSET_PATH).bufferedReader().use { it.readText() }
            AnomalySourceTable.fromText(text).rows
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {

        /** 契约登记资产路径（相对 assets 根）；与 `DataAssetRegistry` ANOMALY 域契约逐字对齐。 */
        const val ASSET_PATH: String = "anomaly/sources.tsv"

        /**
         * 装配便捷入口：把生产 Provider 挂到史源索引。供给 null / 取数异常由索引件
         * [AnomalySourceIndex.attachProvider] 兜底为空表，回退纯内置段。
         */
        fun attach(assets: AssetManager?) {
            AnomalySourceIndex.attachProvider(AnomalySourceAssetProvider(assets))
        }
    }
}
