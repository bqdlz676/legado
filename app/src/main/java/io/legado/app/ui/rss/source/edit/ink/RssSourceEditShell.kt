package io.legado.app.ui.rss.source.edit.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssDivider
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssMonoFamily
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 订阅源编辑 Compose 新壳。
 *
 * 表单按“基本信息 / 选项 / 列表规则 / 正文规则”分组，规则与响应字段用等宽字体；绢帛面 + 暖金
 * 描边，无 Material 实心按钮。保存时把编辑后的 [RssSource] 交宿主 ViewModel 落库，壳内
 * 不直接写 DAO。
 *
 * 选项卡 / 开关 / 类型选择器的布局规则单点读 [RssSourceEditLayoutContract.CURRENT]，与旧
 * `activity_rss_source_edit.xml` 逐槽位对齐：表头可点可聚焦 48dp、摘要单行省略、箭头 tint
 * 与无障碍忽略、四开关换行 48dp、选择器在卡片外且序位在后。契约为纯 JVM data class，
 * 单测可直接断言。
 *
 * 覆盖范围：源名 / 地址 / 分组 / 备注 / 启停、单 URL、CookieJar、预加载、源类型 / 列表样式，
 * 以及文章列表、标题、描述、图片、链接、正文、排序规则、请求头。其余高阶字段（JS 库、注入 /
 * 预载脚本、起始页 HTML / 样式 / 脚本、并发限频、登录规则、样式定制等）沿用旧规则编辑器，
 * 本轮未在 Compose 表单复刻（见交付报告“遗留未接线点”）。
 */
@Composable
fun RssSourceEditShell(
    source: RssSource?,
    onSave: (RssSource) -> Unit,
    onPaste: () -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit,
    onDebug: (RssSource) -> Unit = {},
) {
    // 以入参源为底稿拷一份可编辑状态；新建时给空源。字段变更只改本地副本，保存才上库。
    var name by remember { mutableStateOf(source?.sourceName.orEmpty()) }
    var url by remember { mutableStateOf(source?.sourceUrl.orEmpty()) }
    var group by remember { mutableStateOf(source?.sourceGroup.orEmpty()) }
    var comment by remember { mutableStateOf(source?.sourceComment.orEmpty()) }
    var enabled by remember { mutableStateOf(source?.enabled ?: true) }
    var singleUrl by remember { mutableStateOf(source?.singleUrl ?: false) }
    var cookieJar by remember { mutableStateOf(source?.enabledCookieJar ?: true) }
    var preload by remember { mutableStateOf(source?.preload ?: false) }
    var sourceType by remember { mutableStateOf(source?.type ?: 0) }
    var articleStyle by remember { mutableStateOf(source?.articleStyle ?: 0) }
    // 旧 XML `options_content` 初始 `visibility=gone`：首帧收起，点表头才展开。
    var optionsExpanded by remember { mutableStateOf(false) }
    var ruleArticles by remember { mutableStateOf(source?.ruleArticles.orEmpty()) }
    var ruleNextPage by remember { mutableStateOf(source?.ruleNextPage.orEmpty()) }
    var ruleTitle by remember { mutableStateOf(source?.ruleTitle.orEmpty()) }
    var ruleDescription by remember { mutableStateOf(source?.ruleDescription.orEmpty()) }
    var ruleImage by remember { mutableStateOf(source?.ruleImage.orEmpty()) }
    var ruleLink by remember { mutableStateOf(source?.ruleLink.orEmpty()) }
    var ruleContent by remember { mutableStateOf(source?.ruleContent.orEmpty()) }
    var sortUrl by remember { mutableStateOf(source?.sortUrl.orEmpty()) }
    var header by remember { mutableStateOf(source?.header.orEmpty()) }

    // 以当前表单副本组装待落库源；调试与保存共用同一装配口径，避免两处字段裁剪分叉。
    fun assembleEdited(): RssSource = (source ?: RssSource()).copy(
        sourceName = name.trim(),
        sourceUrl = url.trim(),
        sourceGroup = group.trim().ifBlank { null },
        sourceComment = comment.trim().ifBlank { null },
        enabled = enabled,
        singleUrl = singleUrl,
        enabledCookieJar = cookieJar,
        preload = preload,
        type = sourceType,
        articleStyle = articleStyle,
        ruleArticles = ruleArticles.trim().ifBlank { null },
        ruleNextPage = ruleNextPage.trim().ifBlank { null },
        ruleTitle = ruleTitle.trim().ifBlank { null },
        ruleDescription = ruleDescription.trim().ifBlank { null },
        ruleImage = ruleImage.trim().ifBlank { null },
        ruleLink = ruleLink.trim().ifBlank { null },
        ruleContent = ruleContent.trim().ifBlank { null },
        sortUrl = sortUrl.trim().ifBlank { null },
        header = header.trim().ifBlank { null },
    )

    Column(
        modifier = Modifier.fillMaxSize().background(rssPaper),
    ) {
        RssTopBar(
            title = if (source == null) {
                stringResource(R.string.rss_edit_title_add)
            } else {
                stringResource(R.string.rss_edit_title_edit)
            },
            onBack = onBack,
            actions = buildList {
                add(RssTopAction(label = stringResource(R.string.rss_edit_paste), onClick = onPaste))
                add(RssTopAction(label = stringResource(R.string.rss_edit_import), onClick = onImport))
                // 调试入口承接旧编辑器菜单「调试源」项：仅在已落库源（source 非空且地址非空）时出现；
                // 新建草稿无源可调试，不渲染该项，避免空键拉起调试页空崩。
                if (source != null && url.isNotBlank()) {
                    add(RssTopAction(
                        label = stringResource(R.string.debug_source),
                        onClick = { onDebug(assembleEdited()) },
                    ))
                }
                add(RssTopAction(label = stringResource(R.string.rss_edit_save), onClick = { onSave(assembleEdited()) }))
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(rssGap),
            verticalArrangement = Arrangement.spacedBy(rssGap),
        ) {
            FormSection(stringResource(R.string.rss_edit_basic)) {
                FormField(stringResource(R.string.rss_edit_name), name, { name = it }, placeholder = stringResource(R.string.rss_edit_name_hint))
                FormField(stringResource(R.string.rss_edit_url), url, { url = it }, placeholder = stringResource(R.string.rss_edit_url_hint))
                FormField(stringResource(R.string.rss_edit_group), group, { group = it }, placeholder = stringResource(R.string.rss_edit_group_hint))
                FormField(stringResource(R.string.rss_edit_remark), comment, { comment = it }, placeholder = stringResource(R.string.rss_edit_remark_hint), mono = false)
                EnabledToggle(enabled = enabled, onToggle = { enabled = it })
            }
            OptionsCard(
                enabled = enabled,
                singleUrl = singleUrl,
                onSingleUrlChange = { singleUrl = it },
                cookieJar = cookieJar,
                onCookieJarChange = { cookieJar = it },
                preload = preload,
                onPreloadChange = { preload = it },
                expanded = optionsExpanded,
                onToggleExpanded = { optionsExpanded = !optionsExpanded },
            )
            TypeSelectorRow(
                sourceType = sourceType,
                onTypeChange = { sourceType = it },
                articleStyle = articleStyle,
                onStyleChange = { articleStyle = it },
            )
            FormSection(stringResource(R.string.rss_edit_article_rules)) {
                FormField(stringResource(R.string.rss_edit_rule_list), ruleArticles, { ruleArticles = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_next), ruleNextPage, { ruleNextPage = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_sort), sortUrl, { sortUrl = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_header), header, { header = it }, mono = true)
            }
            FormSection(stringResource(R.string.rss_edit_content_rules)) {
                FormField(stringResource(R.string.rss_edit_rule_title), ruleTitle, { ruleTitle = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_desc), ruleDescription, { ruleDescription = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_image), ruleImage, { ruleImage = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_link), ruleLink, { ruleLink = it }, mono = true)
                FormField(stringResource(R.string.rss_edit_rule_content), ruleContent, { ruleContent = it }, mono = true, multiline = true)
            }
        }
    }
}

/**
 * 选项卡：表头可点 / 可聚焦 / 48dp 触达，标题 + 单行省略摘要 + 无障碍忽略的展开箭头；
 * 内容初始收起，展开后卡片内三枚开关（单 URL / CookieJar / 预加载）换行排布；启停开关
 * 由基本信息区 [EnabledToggle] 承接。规则读 [RssSourceEditLayoutContract.CURRENT]。
 */
@Composable
private fun OptionsCard(
    enabled: Boolean,
    singleUrl: Boolean,
    onSingleUrlChange: (Boolean) -> Unit,
    cookieJar: Boolean,
    onCookieJarChange: (Boolean) -> Unit,
    preload: Boolean,
    onPreloadChange: (Boolean) -> Unit,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val contract = RssSourceEditLayoutContract.CURRENT
    val header = contract.optionsHeader

    fun slotChecked(entityField: String): Boolean = when (entityField) {
        "enabled" -> enabled
        "singleUrl" -> singleUrl
        "enabledCookieJar" -> cookieJar
        "preload" -> preload
        else -> false
    }

    // stringResource 只能在组合上下文求值：先在组合作用域取全部文案，局部函数只做查表。
    val labelOf = mapOf(
        "is_enable" to stringResource(R.string.is_enable),
        "single_url" to stringResource(R.string.single_url),
        "auto_save_cookie" to stringResource(R.string.auto_save_cookie),
        "preload" to stringResource(R.string.enable_preload),
    )
    fun slotLabel(labelKey: String): String = labelOf[labelKey] ?: labelOf.getValue("preload")

    val yesText = stringResource(R.string.yes)
    val noText = stringResource(R.string.no)
    val summary = contract.switches.joinToString(" | ") { slot ->
        "${slotLabel(slot.label)}: ${if (slotChecked(slot.entityField)) yesText else noText}"
    }
    val actionLabel = stringResource(
        if (expanded) R.string.book_intro_collapse else R.string.book_intro_expand,
    )
    val headerDescription = "${stringResource(R.string.setting)}, $summary, $actionLabel"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = header.minHeightDp.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onToggleExpanded() }
                .focusable()
                .semantics { contentDescription = headerDescription },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BasicText(
                    text = stringResource(R.string.setting),
                    style = TextStyle(
                        fontFamily = rssSerifFamily,
                        fontSize = 16.sp,
                        color = rssInk,
                    ),
                )
                BasicText(
                    text = summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = header.summary.textSizeSp.sp,
                        color = rssSecondary,
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .size(header.expandArrow.sizeDp.dp)
                    .semantics { invisibleToUser() },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "›",
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = 16.sp,
                        color = rssSecondary,
                    ),
                    modifier = Modifier.rotate(if (expanded) -90f else 90f),
                )
            }
        }
        if (expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                contract.switches.filter { it.renderedBy == "OptionSwitch" }.forEach { slot ->
                    OptionSwitch(
                        label = slotLabel(slot.label),
                        checked = slotChecked(slot.entityField),
                        minHeightDp = slot.minHeightDp,
                        onToggle = { next ->
                            when (slot.entityField) {
                                "singleUrl" -> onSingleUrlChange(next)
                                "enabledCookieJar" -> onCookieJarChange(next)
                                "preload" -> onPreloadChange(next)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 启停开关：绢帛描边圆角，暖金小点表示启用；承接旧 `cb_is_enable`。 */
@Composable
private fun EnabledToggle(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(rssPaper)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onToggle(!enabled) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(7.dp).height(7.dp)
                .clip(RoundedCornerShape(50))
                .background(if (enabled) rssGold else rssTertiary),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = if (enabled) {
                stringResource(R.string.rss_source_enable)
            } else {
                stringResource(R.string.rss_source_disable)
            },
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssSecondary),
        )
    }
}

/** 单个开关：48dp 触达、暖金勾选框 + 文案；换行由外层 FlowRow 承接。 */
@Composable
private fun OptionSwitch(
    label: String,
    checked: Boolean,
    minHeightDp: Int,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = minHeightDp.dp)
            .clip(RoundedCornerShape(rssCardRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onToggle(!checked) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) rssGold else rssPaper)
                .border(1.dp, if (checked) rssGold else rssDivider, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                BasicText(
                    text = "✓",
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = 12.sp,
                        color = rssPaper,
                    ),
                )
            }
        }
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = 13.sp,
                color = rssInk,
            ),
        )
    }
}

/**
 * 类型 / 样式选择器行：位于选项卡之外、文档序在卡片之后（旧 XML `sp_type` / `ly_type`）。
 * 组内芯片承接旧 Spinner 的选项序位；实体字段绑定读契约。
 */
@Composable
private fun TypeSelectorRow(
    sourceType: Int,
    onTypeChange: (Int) -> Unit,
    articleStyle: Int,
    onStyleChange: (Int) -> Unit,
) {
    val slots = RssSourceEditLayoutContract.CURRENT.typeSelectors.slots
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SelectorGroup(
            slot = slots[0],
            selected = sourceType,
            onSelect = onTypeChange,
        )
        SelectorGroup(
            slot = slots[1],
            selected = articleStyle,
            onSelect = onStyleChange,
        )
    }
}

/** 单个选择器组：标签 + 选项芯片；序位与条目读契约槽位。 */
@Composable
private fun SelectorGroup(
    slot: RssSourceEditLayoutContract.TypeSlot,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = stringResource(
                when (slot.label) {
                    "book_type" -> R.string.book_type
                    else -> R.string.layout_type
                },
            ),
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = 13.sp,
                color = rssTertiary,
            ),
        )
        slot.entries.forEachIndexed { index, entry ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(rssCardRadius))
                    .background(if (active) rssGold else rssSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(index) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = entry,
                    style = TextStyle(
                        fontFamily = rssBodyFamily,
                        fontSize = 13.sp,
                        color = if (active) rssPaper else rssInk,
                    ),
                )
            }
        }
    }
}

/** 分组卡片：绢帛面，标题前置暖金短竖线。 */
@Composable
private fun FormSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(2.dp).height(14.dp).background(rssGold))
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = title,
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssSecondary),
            )
        }
        content()
    }
}

/** 表单字段：标签 + 输入框；规则字段走等宽字体，多行正文可换行。 */
@Composable
private fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    mono: Boolean = true,
    multiline: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = label,
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
        )
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = !multiline,
            textStyle = TextStyle(
                fontFamily = if (mono) rssMonoFamily else rssBodyFamily,
                fontSize = 13.sp,
                color = rssInk,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(rssPaper)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (value.isEmpty() && placeholder.isNotBlank()) {
                    BasicText(
                        text = placeholder,
                        style = TextStyle(fontFamily = rssBodyFamily, fontSize = 13.sp, color = rssTertiary),
                    )
                }
                inner()
            },
        )
    }
}
