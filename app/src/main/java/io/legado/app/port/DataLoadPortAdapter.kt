package io.legado.app.port

import io.legado.app.core.port.DataLoadPort
import io.legado.app.core.port.DataRow
import io.legado.app.core.port.DataRowKind

/**
 * [DataLoadPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调平台 assets / 文件句柄）：
 *  - 既有资产供给缝（按路径开字节流）：
 *    `core/src/main/java/io/legado/app/core/data/source/AssetSource.kt:15`
 *    `interface AssetSource {`
 *  - 既有按域供文本缝：
 *    `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt:534`
 *    `fun load(domain: DataDomain, assetName: String): String?`
 *  - 地名表既有直读：
 *    `app/src/main/java/io/legado/app/help/PlaceDict.kt:91`
 *    `context.applicationContext.assets.open("place.txt")`
 *  - 典故表既有直读：
 *    `app/src/main/java/io/legado/app/help/AllusionDict.kt:50`
 *    `context.applicationContext.assets.open("allusion.txt")`
 *  - 历法表既有注册表工厂：
 *    `core/src/main/java/io/legado/app/core/data/parse/CalendarTables.kt:198`
 *    `fun fromRegistry(): CalendarTables? {`
 *  - 度量 / 货币表既有注册表工厂：
 *    `core/src/main/java/io/legado/app/core/data/parse/MeasureCurrencyTables.kt:114`
 *    `fun fromRegistry(): MeasureCurrencyTables? {`
 *
 * TODO(R3 接线)：把 [load] 桥到既有资产供给与表解析件；缺件 / 坏行收敛为空序列，不外抛。
 * 在核实可调用的既有 API 之前，本类不臆造解析件方法名；当前实现用内存登记表收束，
 * 测试 / 装配经 [register] 注入行。core 侧消费方只依赖 [DataLoadPort] 接口（R4）。
 */
class DataLoadPortAdapter : DataLoadPort {

    private val registry = LinkedHashMap<DataRowKind, MutableList<DataRow>>()

    /** 装配 / 测试注入某类别行序列；生产接线后由解析件回填，调用方不直接调本访问器。 */
    internal fun register(kind: DataRowKind, rows: List<DataRow>) {
        registry.getOrPut(kind) { mutableListOf() } += rows
    }

    override fun load(kind: DataRowKind): Sequence<DataRow> =
        registry[kind].orEmpty().asSequence()
}
