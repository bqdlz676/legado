// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。
package io.legado.app.assembly

/** host 状态机目录表：条目来自 core/host 扫描，运行时只反射加载，不在启动时全表 Class.forName。 */
object HostCatalog {
    val entries: List<HostEntry> = listOf(
        HostCatalogShard01.entries, HostCatalogShard02.entries, HostCatalogShard03.entries, HostCatalogShard04.entries, HostCatalogShard05.entries
    ).flatten()

    fun count(): Int = entries.size

    fun descriptorOf(pkg: String): HostEntry? =
        entries.firstOrNull { it.pkg == pkg }
}
