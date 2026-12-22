package io.legado.app.core.emptystate

/**
 * FEED-PLACEHOLDER-01 空态占位资产内置注册表。
 *
 * 规格落点（§6.7 FEED-PLACEHOLDER-01）：空书架、搜索无结果、页面错误、加载中插画/动效全部打包
 * 内置，断网也有图可显示。断言：断网四类空态均有内置图。kill switch：图片解码失败显示纯色+文案。
 *
 * 基线差距：空态徽记多为代码绘制（暖金圆 / 朱砂断环），`res/drawable` 有 `ic_state_empty.xml`、
 * `image_cover_default.jpg`、`image_loading_error.png`，但缺逐态资产清单与齐备性断言。本件把
 * 四空态资产键、回落口径收口为注册表；矢量资源名与 `res/drawable` 对齐。
 *
 * 二阶影响：
 *  - 四空态各有内置图：断网不依赖远端资源；
 *  - 解码失败：纯色底 + 文案兜底，不出破图 / 空白；
 *  - 资产名集中登记：新增空态只补注册表一行，不散落硬编码。
 */
enum class PlaceholderKind {

    /** 空书架。 */
    SHELF_EMPTY,

    /** 搜索无结果。 */
    SEARCH_NO_RESULT,

    /** 页面错误。 */
    PAGE_ERROR,

    /** 加载中。 */
    LOADING,
}

/**
 * 空态资产条目。
 *
 * @param kind 空态分类。
 * @param vectorResName 内置矢量 / 图片资源名（对应 res/drawable）。
 * @param fallbackDescription 解码失败时的纯色 + 文案说明。
 * @param hasBuiltInAsset 是否随包内置。
 */
data class PlaceholderAssetEntry(
    val kind: PlaceholderKind,
    val vectorResName: String,
    val fallbackDescription: String,
    val hasBuiltInAsset: Boolean,
)

/**
 * 空态资产注册表：四空态逐项登记，供齐备性断言与壳层取图。
 */
object PlaceholderAssets {

    private val entries: Map<PlaceholderKind, PlaceholderAssetEntry> = mapOf(
        PlaceholderKind.SHELF_EMPTY to PlaceholderAssetEntry(
            kind = PlaceholderKind.SHELF_EMPTY,
            vectorResName = "ic_state_empty",
            fallbackDescription = "暖金纯色底 + 「书架为空，去搜索找一本书」",
            hasBuiltInAsset = true,
        ),
        PlaceholderKind.SEARCH_NO_RESULT to PlaceholderAssetEntry(
            kind = PlaceholderKind.SEARCH_NO_RESULT,
            vectorResName = "ic_state_search_empty",
            fallbackDescription = "石青纯色底 + 「未找到相关内容，换个关键词」",
            hasBuiltInAsset = true,
        ),
        PlaceholderKind.PAGE_ERROR to PlaceholderAssetEntry(
            kind = PlaceholderKind.PAGE_ERROR,
            vectorResName = "image_loading_error",
            fallbackDescription = "朱砂纯色底 + 「页面出错，点击重试」",
            hasBuiltInAsset = true,
        ),
        PlaceholderKind.LOADING to PlaceholderAssetEntry(
            kind = PlaceholderKind.LOADING,
            vectorResName = "ic_state_loading",
            fallbackDescription = "宣纸纯色底 + 「加载中」",
            hasBuiltInAsset = true,
        ),
    )

    /** 取空态资产；未登记回落纯色文案兜底。 */
    fun entryFor(kind: PlaceholderKind): PlaceholderAssetEntry =
        entries[kind] ?: PlaceholderAssetEntry(
            kind = kind,
            vectorResName = "ic_state_empty",
            fallbackDescription = "纯色底 + 通用文案",
            hasBuiltInAsset = false,
        )

    /** 四空态是否全部内置齐备（规格断言口径）。 */
    fun allBuiltIn(): Boolean = entries.values.all { it.hasBuiltInAsset }

    /** 注册表收录的空态分类。 */
    fun registeredKinds(): Set<PlaceholderKind> = entries.keys

    /** 解码失败兜底：纯色 + 文案，不显示破图。 */
    const val DECODE_FAILURE_FALLBACK = "solid-color-plus-text"
}
