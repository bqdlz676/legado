package io.legado.app.core.port

/**
 * 批注入口端口（FU-216，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕批注编辑器的「选区 → 编辑器状态」编排若直绑既有弹窗件
 * （`app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1593`
 * `openHighlightNoteDialog(highlight)`、`:1598` `showDialogFragment(HighlightNoteDialog(...))`），
 * 功能编排无法在纯 JVM 单测里模拟「无选中禁用 / 跨页拆段提示」两道闸，也无法断言
 * 端口不就地改写选区。本端口只出 [NoteEditorState] 快照；生产实现桥既有弹窗，测试落内存假件。
 *
 * 〔职责边界〕
 * - 本件：选区判定 + 编辑器状态快照；不拉起弹窗、不写批注内容、不持久化。
 * - Host：收到状态后再决定 show / dismiss；端口不碰 Fragment 节点。
 * - 视觉侧：按 [NoteEditorState.disabled] 压淡入口、按 [NoteEditorState.notice] 出提示。
 *
 * 〔对照组·查重留痕〕同域既有件：`app/src/main/java/io/legado/app/ui/book/read/NoteDialogExitGate.kt`
 * （弹窗阶段闸，非选区入口判定）、`app/src/test/java/io/legado/app/ui/book/toc/HighlightNoteEntryGateTest.kt`
 * （闸本体行为测试，非端口）；同批并行线 `core/src/main/java/io/legado/app/core/port/SelectHostPort.kt:28`
 * （选区宿主态 / 选词开关域，非批注编辑器入口域），型 / 责不同，按 R5 并存不判废、不挂 2 后缀。
 * HEAD 基线无既有 `*NoteEntryPort` / `*NotePort`，故本件不挂 2 后缀
 * （R5：同域已有端口才并挂 2 后缀作对照组）。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变，
 * 异常入参落字段约定，不抛异常穿透、不返回 `null` 快照。
 */
interface NoteEntryPort {

    /**
     * 按选区打开批注编辑器，返回编辑器状态快照。
     *
     * @param range 选区段；无选中（start == end）→ 禁用；跨页 → 拆成两段并提示。
     */
    fun open(range: SelectionRange): NoteEditorState
}

/** 选区段（章节字符流偏移，纯数值；不携平台选区句柄）。 */
data class SelectionRange(
    val start: Int,
    val end: Int,
    val crossPage: Boolean,
)

/**
 * 批注编辑器状态快照（纯数据）。
 *
 * @param disabled 是否禁用入口；`true` 时不开编辑器、段集为空。
 * @param opened 是否成功打开；禁用 / 坏选区时为 `false`。
 * @param segments 生效段集；跨页选区拆为两段，普通选区为单段。
 * @param notice 提示口径；`null` = 无提示；跨页 / 坏选区给出文案。
 */
data class NoteEditorState(
    val disabled: Boolean,
    val opened: Boolean,
    val segments: List<SelectionRange>,
    val notice: String?,
)

/**
 * 内存假件：按 [SelectionRange] 规则产出状态；供纯 JVM 单测注入，不是生产实现。
 */
class FakeNoteEntryPort : NoteEntryPort {

    override fun open(range: SelectionRange): NoteEditorState {
        // 坏入参：起 > 止，属无效选区；禁用并提示，不进段集。
        if (range.start > range.end) {
            return NoteEditorState(
                disabled = true,
                opened = false,
                segments = emptyList(),
                notice = "选区无效",
            )
        }
        // 无选中：起点即终点；入口禁用，不开编辑器。
        if (range.start == range.end) {
            return NoteEditorState(
                disabled = true,
                opened = false,
                segments = emptyList(),
                notice = "无选中，批注禁用",
            )
        }
        // 跨页：从居中处拆成两段，提示文案随快照带出。
        if (range.crossPage) {
            val mid = (range.start + range.end) / 2
            val first = SelectionRange(range.start, mid, crossPage = false)
            val second = SelectionRange(mid + 1, range.end, crossPage = false)
            return NoteEditorState(
                disabled = false,
                opened = true,
                segments = listOf(first, second),
                notice = "选中跨页，已拆成两段",
            )
        }
        return NoteEditorState(
            disabled = false,
            opened = true,
            segments = listOf(range),
            notice = null,
        )
    }
}
