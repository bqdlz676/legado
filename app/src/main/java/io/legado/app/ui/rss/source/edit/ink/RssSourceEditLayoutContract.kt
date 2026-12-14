package io.legado.app.ui.rss.source.edit.ink

/**
 * RSS 源编辑页 · 布局只读契约（平台无关层）。
 *
 * 〔口径来源〕旧布局 `app/src/main/res/layout/activity_rss_source_edit.xml`，逐槽位对齐：
 *  - 选项卡 `options_card`：CardView 底色 `background_card`、圆角 16dp（R66 裁定；旧 XML 原值 8dp）、elevation 0、卡片本身不可点；
 *  - 表头 `options_header`：minHeight 48dp、clickable / focusable、纵向居中，左侧标题 + 摘要
 *    （单行、`ellipsize=end`、12sp、secondaryText），右侧展开箭头 40dp、tint secondaryText、
 *    `importantForAccessibility=no`；表头带汇总 `contentDescription`；
 *  - 选项内容 `options_content`：初始 `visibility=gone` 收起态；`options_switches` Flexbox 换行、
 *    起始对齐；四个 `ThemeCheckBox` minHeight 48dp；
 *  - 类型选择器 `sp_type` / `ly_type`：不在选项卡内，文档序排在卡片之后。
 *
 * 〔字段口径〕开关与选择器绑定的实体字段以 `RssSource` 为准：
 *  `enabled` / `singleUrl` / `enabledCookieJar` / `preload` / `type` / `articleStyle`，
 *  不另造字段。
 *
 * 〔为什么抽成 data class〕渲染侧 [RssSourceEditShell] 单点读 [CURRENT] 求值修饰符与槽位清单；
 * 纯 JVM 单测直接断言本契约字段，不必抓像素、不依赖 Compose runtime。本文件不引用任何
 * Compose / Android 类型，标签以旧 strings.xml 键名登记，渲染侧再经 `stringResource` 解析。
 */
data class RssSourceEditLayoutContract(
    /** 选项卡卡片规则。 */
    val optionsCard: OptionsCard,
    /** 选项表头规则。 */
    val optionsHeader: OptionsHeader,
    /** 选项内容区规则。 */
    val optionsContent: OptionsContent,
    /** 四个开关槽位（实体字段 / 标签键名 / 默认值 / 触达高度）。 */
    val switches: List<SwitchSlot>,
    /** 类型 / 样式选择器规则及其层级序位。 */
    val typeSelectors: TypeSelectors,
) {

    /** 选项卡（旧 XML：`options_card` CardView）。 */
    data class OptionsCard(
        /**
         * 卡片圆角档位（R66 裁定 16dp）。
         * 为什么 16dp：与底栏/半屏圆角档对齐，8dp 在长标签下显得切线生硬；
         * 旧 XML `cardCornerRadius=8dp` 仅作历史留档，渲染侧走既有卡片圆角 token，不另造裸 dp。
         */
        val cornerRadiusDp: Int,
        /** 旧 XML `cardElevation=0dp` 平卡。 */
        val elevationDp: Int,
        /** 旧 XML 卡片无 `clickable`，卡片本身不可点（点按只落在表头）。 */
        val clickable: Boolean,
        /** 旧 XML `cardBackgroundColor=@color/background_card`。 */
        val backgroundToken: String,
        /**
         * Compose 承接件名：旧 CardView 槽位退役后的等价卡片容器（旧 DOM `tagName` 断言的 Compose 对照）。
         * 为什么登记名字而非视图类：Compose 无 View 类层级，测试按承接件名对账即可。
         */
        val renderedBy: String,
        /** 旧 XML 层级：`options_header` 是 `options_card` 的后代（旧 DOM parentNode 链断言的 Compose 对照）。 */
        val headerNestedInCard: Boolean,
    )

    /** 选项表头（旧 XML：`options_header` 水平 LinearLayout）。 */
    data class OptionsHeader(
        /** 旧 XML `minHeight=48dp` 无障碍触达下限。 */
        val minHeightDp: Int,
        /** 旧 XML `clickable=true` 表头可点按切换收起。 */
        val clickable: Boolean,
        /** 旧 XML `focusable=true` 表头可聚焦。 */
        val focusable: Boolean,
        /** 旧 XML 标题文案键名（`setting`）。 */
        val title: String,
        /** 表头无障碍汇总描述键名 / 标识。 */
        val contentDescription: String,
        /** 摘要行规则。 */
        val summary: SummaryRule,
        /** 展开箭头规则。 */
        val expandArrow: ExpandArrow,
    )

    /** 摘要行（旧 XML：`tv_options_summary`）。 */
    data class SummaryRule(
        /** 旧 XML `singleLine=true`。 */
        val singleLine: Boolean,
        /** 旧 XML `ellipsize=end` 尾部省略。 */
        val ellipsize: String,
        /** 旧 XML `textSize=12sp`。 */
        val textSizeSp: Int,
        /** 旧 XML `textColor=@color/secondaryText`。 */
        val colorToken: String,
    )

    /** 展开箭头（旧 XML：`iv_options_expand` ImageView）。 */
    data class ExpandArrow(
        /** 旧 XML 宽高 40dp。 */
        val sizeDp: Int,
        /** 旧 XML `app:tint=@color/secondaryText`。 */
        val tintToken: String,
        /** 旧 XML `importantForAccessibility=no` 箭头不进无障碍遍历。 */
        val importantForAccessibility: String,
    )

    /** 选项内容区（旧 XML：`options_content` + `options_switches`）。 */
    data class OptionsContent(
        /** 旧 XML 初始 `visibility=gone`：首帧收起。 */
        val initiallyCollapsed: Boolean,
        /** 旧 XML `flexWrap=wrap` 标签换行排布。 */
        val wraps: Boolean,
        /** 旧 XML `justifyContent=flex_start` 起始对齐。 */
        val arrangement: String,
        /**
         * Compose 换行承接件名：旧 FlexboxLayout 槽位退役后的等价容器（旧 DOM `tagName` 断言的 Compose 对照）。
         */
        val switchRow: String,
        /** 旧 XML 层级：`options_switches` 是 `options_content` 的后代（旧 DOM parentNode 断言的 Compose 对照）。 */
        val switchesNestedInContent: Boolean,
    )

    /** 单个开关槽位（旧 XML：四个 `ThemeCheckBox`）。 */
    data class SwitchSlot(
        /** 绑定的 `RssSource` 实体字段名。 */
        val entityField: String,
        /** 旧 strings.xml 标签键名。 */
        val label: String,
        /** 旧 XML / 实体默认勾选态。 */
        val defaultValue: Boolean,
        /** 旧 XML `minHeight=48dp` 触达下限。 */
        val minHeightDp: Int,
        /** 渲染承接件：`EnabledToggle`（既有启停 pill）/ `OptionSwitch`（卡片内勾选开关）。 */
        val renderedBy: String,
        /** 旧 XML 层级：开关父节点即 `options_switches` 换行行（旧 DOM parentNode 断言的 Compose 对照）。 */
        val nestedInSwitchRow: Boolean,
    )

    /** 类型 / 样式选择器层级与序位（旧 XML：`sp_type` / `ly_type`）。 */
    data class TypeSelectors(
        /** 旧 XML：选择器不是选项卡后代，位于卡片之外。 */
        val outsideOptionsCard: Boolean,
        /** 旧 XML 文档序：选择器排在选项卡之后。 */
        val afterCardInDocumentOrder: Boolean,
        /** 选择器槽位清单（实体字段 / 标签键名 / 选项条目）。 */
        val slots: List<TypeSlot>,
    )

    /** 单个选择器槽位。 */
    data class TypeSlot(
        /** 绑定的 `RssSource` 实体字段名（`type` / `articleStyle`）。 */
        val entityField: String,
        /** 旧 strings.xml 标签键名。 */
        val label: String,
        /** 旧 `rss_type` / `layout_type` 数组条目。 */
        val entries: List<String>,
    )

    companion object {
        /**
         * 当前渲染侧生效的契约口径，与旧 XML 逐槽位对齐；渲染修饰符与 JVM 断言共读此单源，
         * 避免渲染层、契约层、测试三处数值漂移。
         */
        val CURRENT: RssSourceEditLayoutContract = RssSourceEditLayoutContract(
            optionsCard = OptionsCard(
                cornerRadiusDp = 16,
                elevationDp = 0,
                clickable = false,
                backgroundToken = "background_card",
                renderedBy = "OptionsCard",
                headerNestedInCard = true,
            ),
            optionsHeader = OptionsHeader(
                minHeightDp = 48,
                clickable = true,
                focusable = true,
                title = "setting",
                contentDescription = "options_header",
                summary = SummaryRule(
                    singleLine = true,
                    ellipsize = "end",
                    textSizeSp = 12,
                    colorToken = "secondaryText",
                ),
                expandArrow = ExpandArrow(
                    sizeDp = 40,
                    tintToken = "secondaryText",
                    importantForAccessibility = "no",
                ),
            ),
            optionsContent = OptionsContent(
                initiallyCollapsed = true,
                wraps = true,
                arrangement = "flex_start",
                switchRow = "FlowRow",
                switchesNestedInContent = true,
            ),
            switches = listOf(
                SwitchSlot(entityField = "enabled", label = "is_enable", defaultValue = true, minHeightDp = 48, renderedBy = "EnabledToggle", nestedInSwitchRow = true),
                SwitchSlot(entityField = "singleUrl", label = "single_url", defaultValue = false, minHeightDp = 48, renderedBy = "OptionSwitch", nestedInSwitchRow = true),
                SwitchSlot(entityField = "enabledCookieJar", label = "auto_save_cookie", defaultValue = true, minHeightDp = 48, renderedBy = "OptionSwitch", nestedInSwitchRow = true),
                SwitchSlot(entityField = "preload", label = "enable_preload", defaultValue = false, minHeightDp = 48, renderedBy = "OptionSwitch", nestedInSwitchRow = true),
            ),
            typeSelectors = TypeSelectors(
                outsideOptionsCard = true,
                afterCardInDocumentOrder = true,
                slots = listOf(
                    TypeSlot(
                        entityField = "type",
                        label = "book_type",
                        entries = listOf("网页", "图片", "视频"),
                    ),
                    TypeSlot(
                        entityField = "articleStyle",
                        label = "layout_type",
                        entries = listOf("列表", "单列", "双列", "瀑布", "三列"),
                    ),
                ),
            ),
        )
    }
}
