package io.legado.app.ui.rss.source.edit.ink

import io.legado.app.ui.widget.code.EditSafety

/**
 * RSS 源编辑列表 · Compose 行件布局契约（平台无关层）。
 *
 * 〔口径来源〕退役的两件旧 item 布局：
 *  - `item_source_edit.xml`：`TextInputLayout` 包裹多行 `CodeView`（minHeight 48dp、
 *    水平 12dp、上下 12dp、`textMultiLine`）；hint 绑定 `EditEntity.hint`，文案绑定
 *    `EditEntity.value`，字段名旧挂值标签。
 *  - `item_source_edit_check_box.xml`：纵向 `LinearLayout` 根（padding 3dp）内
 *    `ThemeCheckBox`（垂直 padding 12dp）+ 1dp `@color/secondaryText` 分隔线；文案绑定
 *    hint，勾选态取 `value.isTrue()`，回写 `value = isChecked.toString()`。
 *
 * 〔为什么抽成 data class〕行件渲染侧与 JVM 单测共读 [CURRENT]，避免 Compose 修饰符、契约、
 * 测试三处数值漂移；本文件不引 Compose / Android 视图类型，纯 JVM 可直接断言。
 */
data class RssSourceEditRowContract(
    val editRow: EditRow,
    val checkRow: CheckRow,
) {

    /** 规则文本行（旧 `item_source_edit.xml`）。 */
    data class EditRow(
        /** 旧 XML `minHeight=48dp` 输入区触达下限。 */
        val minHeightDp: Int,
        /** 旧 XML `paddingHorizontal=12dp`。 */
        val paddingHorizontalDp: Int,
        /** 旧 XML `paddingTop/Bottom=12dp`。 */
        val paddingVerticalDp: Int,
        /** 旧 XML `inputType=textMultiLine`。 */
        val multiline: Boolean,
        /** 超长 / 组合字符不可内联时的预览行数（旧 `EditSafety.PREVIEW_LINES`）。 */
        val previewLines: Int,
        /** 旧行标签绑定字段（`EditEntity.hint`）。 */
        val labelField: String,
        /** 旧行文案绑定字段（`EditEntity.value`）。 */
        val valueField: String,
    )

    /** 复选框行（旧 `item_source_edit_check_box.xml`）。 */
    data class CheckRow(
        /** 旧 XML 根 `padding=3dp`。 */
        val rootPaddingDp: Int,
        /** 旧 XML `paddingVertical=12dp`。 */
        val verticalPaddingDp: Int,
        /** 旧 XML 分隔线 `height=1dp`。 */
        val dividerHeightDp: Int,
        /** 旧 XML 分隔线 `background=@color/secondaryText`。 */
        val dividerColorToken: String,
        /** 旧行文案绑定字段（`EditEntity.hint`）。 */
        val labelField: String,
        /** 旧勾选态取值口径（`value.isTrue()`）。 */
        val checkedSource: String,
    )

    companion object {
        /**
         * 当前行件生效契约，与旧 XML 逐槽位对齐；渲染修饰符与 JVM 断言共读此单源，
         * 避免渲染层、契约层、测试三处数值漂移。
         */
        val CURRENT: RssSourceEditRowContract = RssSourceEditRowContract(
            editRow = EditRow(
                minHeightDp = 48,
                paddingHorizontalDp = 12,
                paddingVerticalDp = 12,
                multiline = true,
                previewLines = EditSafety.PREVIEW_LINES,
                labelField = "hint",
                valueField = "value",
            ),
            checkRow = CheckRow(
                rootPaddingDp = 3,
                verticalPaddingDp = 12,
                dividerHeightDp = 1,
                dividerColorToken = "secondaryText",
                labelField = "hint",
                checkedSource = "value.isTrue()",
            ),
        )
    }
}
