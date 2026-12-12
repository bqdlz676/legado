package io.legado.app.ui.main.my

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.ui.about.AboutInkActivity
import io.legado.app.ui.about.ReadRecordActivity
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.config.settings.GroupHeader
import io.legado.app.ui.file.FileManageActivity
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.toastOnUi

/**
 * 落文 · 我的（主壳第三槽承载壳，X84）。
 *
 * 〔承载口径〕旧本体 [io.legado.app.ui.main.my.MyFragment] / [io.legado.app.ui.main.my.MyInkFragment]
 * 为 Preference / viewBinding 旧壳；本批按「迁一个最小 Compose 壳承载」口径：槽位内只铺账户区与
 * 四类入口行，动作全部回既有已注册 Activity 与既有 B3 设置面板，不在本壳第二套实现页面编排。
 * 旧两个 Fragment 类原位保留（测试直读钉住，禁止删除 / 改断言），本批不挂载。
 *
 * 〔入口归属〕
 *  - 阅读统计 → [ReadRecordActivity]（阅读记录；空记录汇总卡在目标页显 0，不留白）；
 *  - 设置入口 → [B3SettingScreen] 槽内二级覆盖层（既有面板复用，不另造设置套壳）；
 *  - 关于 → [AboutInkActivity]（品牌关于页）；
 *  - 数据管理 → [FileManageActivity]（本机书籍与缓存文件）。
 *
 * 〔边界口径〕
 *  - 未登录：本应用无账号体系，账户区固定渲染「访客」本地阅读档；
 *  - 无统计：条目计数不进壳层，空态由阅读记录目标页自身汇总卡兜底；
 *  - 无网络：账户区按 [NetworkUtils.isAvailable] 落离线文案；网络型动作的失败提示收口在目标页，
 *    壳层启动 Intent 失败给可读 toast，不起死键、不崩。
 *
 * @param reduceMotion 系统减少动画档，透传给二级设置面板；本壳主体为静态列表。
 */
@Composable
fun MyProfileScreen(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val context = LocalContext.current
    // 设置二级覆盖层在场标记：返回键先收覆盖层，再回我的槽；不新增底部标签、不自建路由。
    var showSettings by remember { mutableStateOf(false) }

    val entries = listOf(
        ProfileEntry(
            title = stringResource(R.string.read_record),
            summary = "读过什么、读了多少",
            target = ProfileTarget.READ_RECORD,
        ),
        ProfileEntry(
            title = stringResource(R.string.setting),
            summary = stringResource(R.string.other_setting),
            target = ProfileTarget.SETTINGS,
        ),
        ProfileEntry(
            title = "关于落文",
            summary = "版本、开源许可",
            target = ProfileTarget.ABOUT,
        ),
        ProfileEntry(
            title = stringResource(R.string.file_manage),
            summary = "本地书籍与缓存文件",
            target = ProfileTarget.DATA_MANAGE,
        ),
    )

    Box(modifier = modifier.fillMaxSize().background(EasternTokens.paper)) {
        Column(Modifier.fillMaxSize()) {
            MyAccountHeader(Modifier.fillMaxWidth())
            GroupHeader("记录与管理")
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(entries, key = { _, entry -> entry.target.name }) { index, entry ->
                    SettingRowCard(
                        title = entry.title,
                        value = entry.summary,
                        showArrow = true,
                        showDivider = index < entries.lastIndex,
                        onClick = {
                            when (entry.target) {
                                ProfileTarget.READ_RECORD ->
                                    context.openProfileTarget(ReadRecordActivity::class.java, "阅读记录")

                                ProfileTarget.SETTINGS -> showSettings = true

                                ProfileTarget.ABOUT ->
                                    context.openProfileTarget(AboutInkActivity::class.java, "关于落文")

                                ProfileTarget.DATA_MANAGE ->
                                    context.openProfileTarget(FileManageActivity::class.java, "文件管理")
                            }
                        },
                    )
                }
            }
        }

        // 设置二级覆盖层：复用既有 B3 面板；在场时返回键先收面板，不把我的槽压进返回栈。
        if (showSettings) {
            BackHandler { showSettings = false }
            B3SettingScreen(modifier = Modifier.fillMaxSize(), reduceMotion = reduceMotion)
        }
    }
}

/** 我的页入口目标枚举；稳定键供列表项复用定位，不携带视图态。 */
private enum class ProfileTarget { READ_RECORD, SETTINGS, ABOUT, DATA_MANAGE }

/** 入口行模型：标题 / 副文案 / 目标枚举；行视觉收口到 [SettingRowCard]。 */
private data class ProfileEntry(
    val title: String,
    val summary: String,
    val target: ProfileTarget,
)

/**
 * 账户区：本应用无账号体系，固定访客档；联网状态只影响副文案，不隐藏入口。
 * 取不到联网判定时回落视为在线（[runCatching] 兜底），避免权限 / 机型差异把整页打成离线死态。
 */
@Composable
private fun MyAccountHeader(modifier: Modifier) {
    val online = remember { runCatching { NetworkUtils.isAvailable() }.getOrDefault(true) }
    Row(
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(EasternTokens.paperFrost),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "客",
                style = TextStyle(
                    color = EasternTokens.ink,
                    fontFamily = FontFamily.Serif,
                    fontSize = 18.sp,
                ),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            BasicText(
                text = "访客",
                style = TextStyle(
                    color = EasternTokens.ink,
                    fontFamily = FontFamily.Serif,
                    fontSize = 17.sp,
                ),
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = if (online) "未登录 · 本地阅读" else "离线模式 · 未登录",
                style = TextStyle(
                    color = EasternTokens.muted,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                ),
            )
        }
    }
}

/**
 * 拉起既有内部 Activity：启动失败收口到 [AppLog] 与可读 toast，不留点了没反应的死键。
 * 与发现页宿主同一兜底口径（runCatching + 日志 + toast），不在本壳另造异常分支。
 */
private fun Context.openProfileTarget(clazz: Class<*>, label: String) {
    runCatching { startActivity(Intent(this, clazz)) }
        .onFailure {
            AppLog.put("我的页打开 $label 失败", it)
            toastOnUi("这个入口暂时打不开，稍后再试")
        }
}
