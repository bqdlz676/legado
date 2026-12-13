package io.legado.app.ui.book.info.edit

/**
 * 书信息编辑页 · 布局只读契约（平台无关层）。
 *
 * 〔口径来源〕旧布局 `app/src/main/res/layout/activity_book_info_edit.xml`，逐槽位对齐：
 *  - 封面右侧字段列：`layout_width=0dp` / `layout_weight=1` / `layout_marginStart=10dp`，
 *    书名 / 作者两个 `ThemeEditText` 均 `singleLine=true`；
 *  - 封面动作行：三个 `StrokeTextView`（选择本地封面 / 换源封面 / 刷新封面）各
 *    `layout_width=0dp` / `layout_weight=1` / `maxLines=1` / `minHeight=48dp` /
 *    `gravity=center` / `ellipsize=end`，autoSize `uniform`，字号 10sp–14sp、步长 1sp；
 *  - 简介 `ThemeEditText`：`minLines=4`、`gravity=top|start`；整页间距走 start/end 逻辑方向，
 *    无 `layout_marginLeft/Right`、无 `RtlHardcoded` 硬编码。
 *
 * 〔为什么抽成 data class〕渲染侧 [BookInfoEditScreen] 单点读 [CURRENT] 求值修饰符；
 * 纯 JVM 单测直接断言本契约字段，不必抓像素、不依赖 Compose runtime。本文件不引用任何
 * Compose / Android 类型，字段全部为 Kotlin 原生值类型。
 */
data class BookInfoEditLayoutContract(
    /** 封面右侧字段列规则。 */
    val fieldColumn: FieldColumn,
    /** 封面动作行规则。 */
    val actionRow: ActionRow,
    /** 简介输入框规则。 */
    val intro: IntroField,
) {

    /** 封面右侧字段列（旧 XML：书名 / 作者所在垂直 LinearLayout）。 */
    data class FieldColumn(
        /** 旧 XML `layout_weight=1`；Compose 列内权重份额。 */
        val weight: Float,
        /** 旧 XML `layout_marginStart=10dp`。 */
        val marginStartDp: Int,
        /** 旧 XML 书名 / 作者 EditText `singleLine=true`。 */
        val singleLine: Boolean,
    )

    /** 封面动作行（旧 XML：三个封面动作所在水平 LinearLayout）。 */
    data class ActionRow(
        /** 动作槽位个数：选择本地封面 / 换源封面 / 刷新封面。 */
        val slotCount: Int,
        /** 每槽位旧 XML `layout_weight=1`，行内等分。 */
        val shareWeight: Float,
        /** 旧 XML `minHeight=48dp` 无障碍触达下限。 */
        val minHeightDp: Int,
        /** 旧 XML `maxLines=1` 单行截断。 */
        val maxLines: Int,
        /** 旧 XML `gravity=center` 内容居中。 */
        val gravity: String,
        /** 旧 XML `ellipsize=end` 尾部省略。 */
        val ellipsize: String,
        /** 旧 XML autoSize 缩字口径。 */
        val autoSize: AutoSizeSpec,
    )

    /** 旧 XML `app:autoSizeTextType=uniform` 自动缩字档位。 */
    data class AutoSizeSpec(
        /** 是否启用均匀自动缩字。 */
        val enabled: Boolean,
        /** 旧 XML `app:autoSizeMinTextSize=10sp`。 */
        val minTextSizeSp: Int,
        /** 旧 XML `app:autoSizeMaxTextSize=14sp`。 */
        val maxTextSizeSp: Int,
        /** 旧 XML `app:autoSizeStepGranularity=1sp`。 */
        val stepGranularitySp: Int,
    )

    /** 简介输入框（旧 XML：`tie_book_intro`）。 */
    data class IntroField(
        /** 旧 XML `minLines=4` 预留四行高度。 */
        val minLines: Int,
        /** 旧 XML `gravity=top|start` 顶部起始对齐。 */
        val gravity: String,
        /** 旧 XML 无 Left/Right 硬约束、无 `RtlHardcoded`，间距走逻辑方向。 */
        val logicalDirection: Boolean,
    )

    companion object {
        /**
         * 当前渲染侧生效的契约口径，与旧 XML 逐槽位对齐；渲染修饰符与 JVM 断言共读此单源，
         * 避免渲染层、契约层、测试三处数值漂移。
         */
        val CURRENT: BookInfoEditLayoutContract = BookInfoEditLayoutContract(
            fieldColumn = FieldColumn(
                weight = 1f,
                marginStartDp = 10,
                singleLine = true,
            ),
            actionRow = ActionRow(
                slotCount = 3,
                shareWeight = 1f,
                minHeightDp = 48,
                maxLines = 1,
                gravity = "center",
                ellipsize = "end",
                autoSize = AutoSizeSpec(
                    enabled = true,
                    minTextSizeSp = 10,
                    maxTextSizeSp = 14,
                    stepGranularitySp = 1,
                ),
            ),
            intro = IntroField(
                minLines = 4,
                gravity = "top|start",
                logicalDirection = true,
            ),
        )
    }
}
