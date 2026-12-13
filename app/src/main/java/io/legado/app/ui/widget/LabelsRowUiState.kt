package io.legado.app.ui.widget

/**
 * 落文 · 分类标签条只读快照（纯数据契约）。
 *
 * 〔为什么是纯数据〕本件不引 Compose runtime / Android 框架，JVM 单测可直接构造并断言
 * 标签列表、选中态、流式换行策略、对齐与估算行数；Composable 只做真实折行渲染。
 *
 * 口径取自旧链（证据见 `docs/研究/接线/接线-R67.md`）：
 * - 旧 `item_search.xml:91-104` `ll_kind`：宽 0dp（约束内铺满）、flexDirection=row、
 *   flexWrap=wrap、justifyContent=flex_start、alignItems=center，顶部接 `tv_author`。
 * - 旧 `LabelsBar.kt:39-57`：标签单行、末端省略；标签间横向 2dp，折行后纵向 2dp。
 */
data class LabelsRowUiState(
    /** 标签文案（旧 `LabelsBar.setLabels`） */
    val labels: List<String>,
    /** 每标签选中态（与 [labels] 等长；搜索 / 发现结果默认全不选） */
    val selected: List<Boolean>,
    /** 是否流式换行（旧 `flexWrap="wrap"`） */
    val wrap: Boolean,
    /** 主轴方向（旧 `flexDirection="row"`） */
    val direction: Direction,
    /** 主轴对齐（旧 `justifyContent`） */
    val justifyContent: Justify,
    /** 交叉轴对齐（旧 `alignItems`） */
    val alignItems: Align,
    /** 估算折行行数（按纯宽度模型贪心打包；真实行数由 Compose 布局量算，契约层给可判估值） */
    val rowCount: Int,
) {

    /** 主轴方向（旧 FlexboxLayout flexDirection） */
    enum class Direction {
        /** 横向行（旧 `row`） */
        Row,
    }

    /** 主轴对齐（旧 FlexboxLayout justifyContent） */
    enum class Justify {
        /** 起点排布（旧 `flex_start`，搜索 / 发现结果口径） */
        FlexStart,

        /** 居中排布（旧 `center`，详情页标签口径） */
        Center,
    }

    /** 交叉轴对齐（旧 FlexboxLayout alignItems） */
    enum class Align {
        /** 居中（旧 `center`） */
        Center,
    }

    companion object {
        /** 标签横向间距 dp（旧 `LabelsBar.kt:50` `marginEnd = 2dp`） */
        const val TAG_GAP_DP: Int = 2

        /** 标签纵向间距 dp（旧 `LabelsBar.kt:54` 折行 `bottomMargin = 2dp`） */
        const val TAG_LINE_GAP_DP: Int = 2

        /** 标签横向内距 dp（旧 `LabelsBar.kt:42` `padding 3dp`） */
        const val TAG_PADDING_H_DP: Int = 3

        /**
         * 构造搜索 / 发现结果标签条快照：起点排布、交叉轴居中、流式换行。
         *
         * @param labels 标签列表
         * @param selected 选中态列表；缺省与标签等长的全 false
         * @param maxRowWidthDp 单行可用宽度 dp；用于纯模型估算行数，≤0 时退化为每行一条
         */
        fun from(
            labels: List<String>,
            selected: List<Boolean> = List(labels.size) { false },
            maxRowWidthDp: Int = 0,
        ): LabelsRowUiState {
            val safeSelected = if (selected.size == labels.size) {
                selected
            } else {
                List(labels.size) { false }
            }
            return LabelsRowUiState(
                labels = labels,
                selected = safeSelected,
                wrap = true,
                direction = Direction.Row,
                justifyContent = Justify.FlexStart,
                alignItems = Align.Center,
                rowCount = estimateRowCount(labels, maxRowWidthDp),
            )
        }

        /**
         * 纯宽度模型贪心打包：标签 chip 宽 ≈ 字数 × 单字宽 + 横向内距×2；
         * 超出单行宽度即折行。模型只用于契约层给出行数可判接缝，不参与真实渲染测量。
         */
        fun estimateRowCount(labels: List<String>, maxRowWidthDp: Int, charWidthDp: Int = 12): Int {
            if (labels.isEmpty()) return 0
            if (maxRowWidthDp <= 0) return labels.size
            var rows = 1
            var used = 0
            labels.forEach { label ->
                val chipWidth = label.length * charWidthDp + TAG_PADDING_H_DP * 2
                val withGap = if (used == 0) chipWidth else used + TAG_GAP_DP + chipWidth
                if (withGap > maxRowWidthDp) {
                    rows += 1
                    used = chipWidth
                } else {
                    used = withGap
                }
            }
            return rows
        }
    }
}
