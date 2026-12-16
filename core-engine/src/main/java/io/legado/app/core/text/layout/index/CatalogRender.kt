package io.legado.app.core.text.layout.index

/**
 * 登记表文本渲染。
 *
 * 为什么只返回文本行、不落盘：渲染与 IO 分离——本件在 core 纯 JVM 侧，不知道产物
 * 该写到哪个文件、走什么编码；调用方拿到 [List] 后自行落盘或贴进 markdown 表。
 * 每行格式：包名（补齐到列宽）+ 用途（补齐到列宽）+ 降级标记；非法 / 重复条目在
 * 行尾追加 `[invalid]` / `[dup]` 标记，不参与列宽对齐。
 */
object CatalogRender {

    /**
     * 渲染全部留存条目为文本行，顺序与 [KernelCatalog.all] 一致（包名字典序）。
     *
     * @param pkgWidth 包名列宽；null 时按最长包名自适应。
     * @param purposeWidth 用途列宽；null 时按最长用途自适应。
     * @return 一行一个内核；空表返回空列表。
     */
    fun render(
        catalog: KernelCatalog,
        pkgWidth: Int? = null,
        purposeWidth: Int? = null,
    ): List<String> {
        val metas = catalog.all()
        val pkgW = (pkgWidth ?: metas.maxOfOrNull { it.pkg.length } ?: 0).coerceAtLeast(0)
        val purposeW = (purposeWidth ?: metas.maxOfOrNull { it.purpose.length } ?: 0).coerceAtLeast(0)

        return metas.map { meta ->
            val degrade = if (meta.degrades.isEmpty()) "-" else meta.degrades.joinToString("/")
            val tags = buildString {
                if (meta.invalid) append(" [invalid]")
                if (meta.duplicated) append(" [dup]")
            }
            listOf(
                meta.pkg.padEnd(pkgW),
                meta.purpose.ifBlank { "<invalid>" }.padEnd(purposeW),
                degrade,
            ).joinToString("  ") + tags
        }
    }
}
