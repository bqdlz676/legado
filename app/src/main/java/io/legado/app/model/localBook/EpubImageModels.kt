package io.legado.app.model.localBook

/**
 * EPUB 插图数据层模型（X73）。
 *
 * 本层只做数据抽取与归属，不做阅读页渲染：
 *  - 遍历 spine 章节 XHTML，抽取 `<img src>` 与 SVG `<image xlink:href>`；
 *  - 按 spine 顺序 + 文档内出现顺序建「章节 → 插图列表」索引；
 *  - 每图记录字节数与文件头读取的像素尺寸；
 *  - 包内缺失资源只标记 [EpubImageStatus.MISSING]，不抛异常，并汇总进 [EpubImageIndex.missing]。
 */

/** 插图在包内的归属状态。 */
enum class EpubImageStatus {
    /** 在资源清单中命中，可读到实际字节。 */
    FOUND,

    /** 清单中未找到；只标记，不抛异常。 */
    MISSING,

    /** `data:` 内嵌 URI，不在包内资源清单中。 */
    EMBEDDED,
}

/** 插图来源标签。 */
enum class EpubImageSource {
    /** 普通 `<img src="...">`。 */
    IMG,

    /** SVG 内嵌 `<image xlink:href="...">`（含 SVG2 裸 `href`）。 */
    SVG_IMAGE,
}

/**
 * 单条插图引用。
 *
 * @property chapterIndex spine 顺序下标，0 起；spine 缺资源时为 -1 占位。
 * @property chapterUrl 章节 XHTML 在包内的资源 href（已解码）；spine 缺资源时为空串。
 * @property indexInChapter 文档内出现顺序，0 起。
 * @property source 来源标签（img / SVG image）。
 * @property rawSrc HTML 原文属性值，未解码、未解析，便于回源核对。
 * @property resolvedHref 解析命中的资源 href；[EpubImageStatus.MISSING] / [EpubImageStatus.EMBEDDED] 为 null。
 * @property status 归属状态。
 * @property mediaType 资源清单 media-type；缺失或内嵌为 null。
 * @property byteSize 字节数；Missing 为 0，Embedded 为 base64 解码后字节数。
 * @property pixelWidth 文件头读取的像素宽；读不到为 null。
 * @property pixelHeight 文件头读取的像素高；读不到为 null。
 * @property dataUri 是否为 `data:` 内嵌 URI。
 */
data class EpubImageRef(
    val chapterIndex: Int,
    val chapterUrl: String,
    val indexInChapter: Int,
    val source: EpubImageSource,
    val rawSrc: String,
    val resolvedHref: String?,
    val status: EpubImageStatus,
    val mediaType: String?,
    val byteSize: Long,
    val pixelWidth: Int?,
    val pixelHeight: Int?,
    val dataUri: Boolean,
)

/**
 * 缺失清单单条记录。
 *
 * @property reason 缺失原因：`empty-src` / `decode-failed` / `not-in-resources` / `spine-resource-null`。
 */
data class EpubMissingImage(
    val chapterIndex: Int,
    val chapterUrl: String,
    val indexInChapter: Int,
    val rawSrc: String,
    val resolvedHref: String?,
    val reason: String,
)

/** 单个 spine 章节归属的插图列表。 */
data class ChapterEpubImages(
    val chapterIndex: Int,
    val chapterUrl: String,
    val chapterTitle: String?,
    val images: List<EpubImageRef>,
)

/**
 * 整本书的插图索引。
 *
 * @property chapters 按 spine 顺序排列的章节归属；spine 缺资源的章节以空列表占位保留。
 * @property totalImages 全部插图条目数（含 Missing / Embedded，按出现次数计，不去重）。
 * @property foundCount 命中包内资源的条目数。
 * @property missingCount 清单未命中的条目数。
 * @property embeddedCount `data:` 内嵌条目数。
 * @property totalBytes 命中 + 内嵌条目字节数合计；Missing 不计入。
 * @property missing 可读的缺失清单，按章节与出现顺序排列。
 */
data class EpubImageIndex(
    val chapters: List<ChapterEpubImages>,
    val totalImages: Int,
    val foundCount: Int,
    val missingCount: Int,
    val embeddedCount: Int,
    val totalBytes: Long,
    val missing: List<EpubMissingImage>,
) {
    /** 取指定章节的全部插图引用（按文档内出现顺序）。 */
    fun imagesOf(chapterUrl: String): List<EpubImageRef> =
        chapters.firstOrNull { it.chapterUrl == chapterUrl }?.images.orEmpty()

    /** 全部 Missing 条目（扁平视图）。 */
    val missingRefs: List<EpubImageRef>
        get() = chapters.flatMap { it.images }.filter { it.status == EpubImageStatus.MISSING }
}
