package io.legado.app.core.reading.notes

/**
 * 注疏锚表资产相对路径清单：装配层逐表喂给 [NoteLookup.parse] 的输入。
 *
 * 清单由 assets 实况生成：当前工作树 assets 内尚无 `entry chapter lemma gloss type
 * book line confidence` 列序的注疏锚表（`reading/notes` 下落盘 tsv / json 为零），
 * 故 [REL_PATHS] 为空。新增注疏表必须同步登记本清单；本清单只收录真实存在的资产路径，
 * 不预填计划路径。注疏数据源落盘前，即使装配侧接通列举能力，NOTES 域也按空表兜底。
 *
 * 归属键口径：[NoteAnchor] 按 `book + line` 锚定；本清单只负责「有哪些表要装载」，
 * 不参与行号到段落 / 章内 offset 的映射（那是后续接线层职责）。
 */
object NoteAssetList {

    /** 注疏锚表相对路径；空表 = 注疏数据源尚未落盘，需数据位先产表。 */
    val REL_PATHS: List<String> = emptyList()
}
