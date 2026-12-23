package io.legado.app.ui.config.sections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.model.BookCover
import io.legado.app.ui.config.ConfigTag
import io.legado.app.ui.config.coverrule.CoverRuleSheet
import io.legado.app.ui.config.settings.SettingGroup
import io.legado.app.ui.config.settings.SettingList
import io.legado.app.ui.config.settings.SectionActions
import io.legado.app.ui.config.settings.SheetExitHost
import io.legado.app.ui.config.settings.SwitchRow
import io.legado.app.ui.config.settings.ValueRow
import io.legado.app.ui.config.settings.rememberSheetExitController
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString

/**
 * 封面分区（对应旧 pref_config_cover.xml + CoverConfigFragment）。
 *
 * 封面生成 / 默认封面兜底复用 [BookCover]；封面图选择走宿主图片契约，
 * 选择 / 清除后回吐 [BookCover.upDefaultCover] 刷新默认封面。
 */
@Composable
fun CoverSection(actions: SectionActions) {
    val context = LocalContext.current

    // 封面规则弹层槽位：两段式离场控制器，与其它分区弹层同口径（离场段拒收重复打开）。
    var coverRuleOpen by remember { mutableStateOf(false) }
    val coverRuleExit = rememberSheetExitController()

    fun pickCover(key: String) {
        actions.pickImage { uri ->
            if (uri != null) {
                context.putPrefString(key, uri.toString())
                BookCover.upDefaultCover()
            }
        }
    }

    val groups = listOf(
        SettingGroup(
            null,
            listOf(
                SwitchRow(PreferKey.loadCoverOnlyWifi, stringRes(R.string.only_wifi), stringRes(R.string.only_wifi_summary), false),
                ValueRow(stringRes(R.string.cover_rule), stringRes(R.string.cover_rule_summary)) {
                    // 入口改落新设置面内页弹层；旧壳 CoverRuleConfigDialog 类保留供旧调用链，不在本分区再拉起。
                    if (coverRuleExit.canOpen) {
                        coverRuleOpen = true
                        coverRuleExit.open()
                    }
                },
                SwitchRow(PreferKey.useDefaultCover, stringRes(R.string.use_default_cover), stringRes(R.string.use_default_cover_s), false) {
                    BookCover.upDefaultCover()
                },
                ValueRow(stringRes(R.string.cover_font_config)) { actions.openConfig(ConfigTag.COVER_FONT_CONFIG) },
            ),
        ),
        SettingGroup(
            stringRes(R.string.day),
            listOf(
                ValueRow(stringRes(R.string.default_cover), context.getPrefString(PreferKey.defaultCover) ?: stringRes(R.string.select_image)) {
                    pickCover(PreferKey.defaultCover)
                },
                SwitchRow(PreferKey.coverShowName, stringRes(R.string.cover_show_name), stringRes(R.string.cover_show_name_summary), true) {
                    BookCover.upDefaultCover()
                },
                SwitchRow(PreferKey.coverShowAuthor, stringRes(R.string.cover_show_author), stringRes(R.string.cover_show_author_summary), true) {
                    BookCover.upDefaultCover()
                },
            ),
        ),
        SettingGroup(
            stringRes(R.string.night),
            listOf(
                ValueRow(stringRes(R.string.default_cover), context.getPrefString(PreferKey.defaultCoverDark) ?: stringRes(R.string.select_image)) {
                    pickCover(PreferKey.defaultCoverDark)
                },
                SwitchRow(PreferKey.coverShowNameN, stringRes(R.string.cover_show_name), stringRes(R.string.cover_show_name_summary), true) {
                    BookCover.upDefaultCover()
                },
                SwitchRow(PreferKey.coverShowAuthorN, stringRes(R.string.cover_show_author), stringRes(R.string.cover_show_author_summary), true) {
                    BookCover.upDefaultCover()
                },
            ),
        ),
        SettingGroup(
            stringRes(R.string.read_record_covers),
            listOf(
                ValueRow(stringRes(R.string.read_record_cover_day), context.getPrefString(PreferKey.readRecordCover) ?: stringRes(R.string.select_image)) {
                    pickCover(PreferKey.readRecordCover)
                },
                ValueRow(stringRes(R.string.read_record_cover_night), context.getPrefString(PreferKey.readRecordCoverDark) ?: stringRes(R.string.select_image)) {
                    pickCover(PreferKey.readRecordCoverDark)
                },
            ),
        ),
    )

    SettingList(groups)

    if (coverRuleOpen) {
        SheetExitHost(coverRuleExit, onFinished = { coverRuleOpen = false }) {
            CoverRuleSheet(
                visible = coverRuleExit.visible,
                onDismiss = { coverRuleExit.beginExit() },
            )
        }
    }
}

@Composable
private fun stringRes(id: Int): String = androidx.compose.ui.res.stringResource(id)
