package io.legado.app.core.reading.notes

/**
 * 注疏锚表资产相对路径清单：装配层逐表喂给 [NoteLookup.parse] 的输入。
 *
 * 清单由 assets 实况生成：sparse 检出 `app/src/main/assets/reading/notes` 后按目录
 * `ls` 逐条登记（2026-12-04 核对，共 39 张 `nt0xx.tsv`）。本清单只收录真实存在的
 * 资产路径，不预填计划路径；新增注疏表必须同步登记本清单。
 *
 * 收录口径：仅收 `entry chapter lemma gloss type book line confidence` 列序的注疏锚表。
 * 同目录的 `notes_index.tsv`（书目台账：id/book/note_system/entries/source/license/
 * confidence）与 `notes_unresolved.tsv`（未解台账：book/anchor/lemma/reason/stage）
 * 列序不同，不进锚表 parse，故不在本清单。
 *
 * 归属键口径：[NoteAnchor] 按 `book + line` 锚定；`line` 已实证为**书文本物理行号**
 * （1 基，按文件实际行序，含标题 / 空行；同一行可挂多条注疏）。本清单只负责「有哪些
 * 表要装载」，不参与行号到阅读段落 / 章内 offset 的映射（那是后续接线层职责）。
 */
object NoteAssetList {

    /** 注疏锚表相对路径（相对 assets 根，`/` 分隔）；条目数以目录实况为准。 */
    val REL_PATHS: List<String> = listOf(
        "reading/notes/nt001.tsv",
        "reading/notes/nt002.tsv",
        "reading/notes/nt003.tsv",
        "reading/notes/nt004.tsv",
        "reading/notes/nt015.tsv",
        "reading/notes/nt016.tsv",
        "reading/notes/nt017.tsv",
        "reading/notes/nt018.tsv",
        "reading/notes/nt019.tsv",
        "reading/notes/nt020.tsv",
        "reading/notes/nt021.tsv",
        "reading/notes/nt022.tsv",
        "reading/notes/nt023.tsv",
        "reading/notes/nt024.tsv",
        "reading/notes/nt025.tsv",
        "reading/notes/nt026.tsv",
        "reading/notes/nt027.tsv",
        "reading/notes/nt028.tsv",
        "reading/notes/nt029.tsv",
        "reading/notes/nt030.tsv",
        "reading/notes/nt031.tsv",
        "reading/notes/nt032.tsv",
        "reading/notes/nt033.tsv",
        "reading/notes/nt034.tsv",
        "reading/notes/nt035.tsv",
        "reading/notes/nt036.tsv",
        "reading/notes/nt037.tsv",
        "reading/notes/nt038.tsv",
        "reading/notes/nt039.tsv",
        "reading/notes/nt040.tsv",
        "reading/notes/nt041.tsv",
        "reading/notes/nt042.tsv",
        "reading/notes/nt043.tsv",
        "reading/notes/nt044.tsv",
        "reading/notes/nt045.tsv",
        "reading/notes/nt046.tsv",
        "reading/notes/nt047.tsv",
        "reading/notes/nt048.tsv",
        "reading/notes/nt049.tsv",
    )
}
