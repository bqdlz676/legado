package io.legado.app.core.exportlayout.folio

/**
 * 导出版式·单页页眉页脚占位。
 *
 * @property pageNo 页码（1 起）。
 * @property side 页侧别：首页 / 奇 / 偶。
 * @property header 页眉占位文本；免页眉页为 null。
 * @property footer 页脚占位文本（页码位）。
 * @property align 本页页码对齐方向。
 */
data class FolioMark(
    val pageNo: Int,
    val side: FolioSide,
    val header: String?,
    val footer: String,
    val align: FolioAlign,
)

/**
 * 页眉页脚整册回执：逐页占位 + 留痕；不可变。
 *
 * 为什么回执与单页占位分开：合成器既要给逐页落位，又要把首页免页眉、对齐口径
 * 等整册级结论集中留痕，分开后上层一次取全。
 */
data class FolioSheet(
    val marks: List<FolioMark>,
    val traces: List<FolioTrace>,
    val invalid: Boolean,
    val recordedAtMs: Long,
)
