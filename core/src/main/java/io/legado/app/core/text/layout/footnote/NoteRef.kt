package io.legado.app.core.text.layout.footnote

/**
 * 正文注号锚：正文中一个注号与其注文的绑定。
 *
 * @property anchorOrdinal 注号在正文中出现的顺序序号（0 起）；同页脚注按此序排列，
 *   与注条目的录入序、字号大小、mark 字形均无关。
 * @property mark 注号展示标记（① / 孳 / 1 等），纯展示串，本层不改写、不重编号。
 * @property noteId 注条目回查键；同一注被多处引用时各自带锚，条目体由上层索引层维护。
 * @property noteText 注文原文；本层只做几何排布，不裁切、不改写注文一字。
 */
data class NoteRef(
    val anchorOrdinal: Int,
    val mark: String,
    val noteId: String,
    val noteText: String,
)
