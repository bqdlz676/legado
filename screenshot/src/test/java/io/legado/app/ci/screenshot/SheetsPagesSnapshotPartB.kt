package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.book.read.ink.InkContentEditSheet
import io.legado.app.ui.book.read.ink.InkContentEditState
import io.legado.app.ui.book.read.ink.InkEditTarget
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.ui.CsvSkyNameProvider
import io.legado.app.ui.map.globe.astro.ui.SkySheet
import io.legado.app.ui.map.globe.astro.ui.YuelingSheet
import org.junit.Rule
import org.junit.Test

/**
 * Sheet / Page 快照帧 · Part B（内容编辑面板 + 星空星点 Sheet + 月令卡 Sheet）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；状态由离线夹具构造，
 * 不读宿主持久化。每个调用点形参名 / 类型逐字对齐主源签名（见各帧注释依据），不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 本批只写 Sheet/Page 域；`ScreensSnapshot*` 系列文件由并行单负责，本件不读不碰。
 */
class SheetsPagesSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ---- 内容编辑半屏（已加载正文态） ----

    /**
     * InkContentEditSheet 在场态（open，正文已加载）。
     * 签名依据（ui/book/read/ink/InkContentEditSheet.kt:81-90）：
     * state: InkContentEditState；onSave: () -> Unit；onReset: () -> Unit；
     * onRename: (String) -> Unit；onCopyAll: () -> Unit；onTogglePlainText: (Boolean) -> Unit；
     * onReload: () -> Unit；onDismiss: () -> Unit。
     * 状态夹具走状态机公开入口：open(...) 置在场 + 加载中 → applyLoaded(...) 落正文、收加载态；
     * 不直接写私有字段。回写 / 复制 / 纯文本 / 重试 / 关闭全部空 lambda。
     */
    @Test
    fun contentEditSheetOpen() {
        paparazzi.snapshot {
            InkContentEditSheet(
                state = contentEditState(),
                onSave = {},
                onReset = {},
                onRename = {},
                onCopyAll = {},
                onTogglePlainText = {},
                onReload = {},
                onDismiss = {},
            )
        }
    }

    // ---- 星空星点半屏卡片 ----

    /**
     * SkySheet 在场态（open，星名由离线 CSV 夹具注入；store=null 不回 Room）。
     * 签名依据（ui/map/globe/astro/ui/SkySheet.kt:188-194）：
     * selectedId: Long?；store: StarStore?；nameProvider: SkyNameProvider? = null；
     * onDismiss: () -> Unit；modifier: Modifier = Modifier。
     * 星名表两行（西名 / 今名）对齐源文件末尾 @Preview 样例口径；实体行因 store=null 不渲染，
     * 标题走名称回退链，不崩不留白。
     */
    @Test
    fun skySheetOpen() {
        paparazzi.snapshot {
            SkySheet(
                selectedId = 32263L,
                store = null,
                nameProvider = CsvSkyNameProvider(skyNameRows),
                onDismiss = {},
            )
        }
    }

    // ---- 月令卡半屏（道相态派生） ----

    /**
     * YuelingSheet 在场态（open，state 由纯函数 derive 派生，不持 ViewModel）。
     * 签名依据（ui/map/globe/astro/ui/YuelingSheet.kt:48-52）：
     * state: CosmoState?；onDismiss: () -> Unit；modifier: Modifier = Modifier。
     * 派生入口 CosmoState.derive(utcMillis: Long, zoneOffsetHours: Int = 8) 为表驱动纯函数，
     * 不碰 Room / 网络 / Activity；固定时间戳保证基线帧可复现。
     */
    @Test
    fun yuelingSheetOpen() {
        paparazzi.snapshot {
            YuelingSheet(
                state = CosmoState.derive(1765526400000L),
                onDismiss = {},
            )
        }
    }

    /** 内容编辑面板离线状态：在场 + 正文已加载，标题 / 摘录取古典篇目样例文案。 */
    private fun contentEditState(): InkContentEditState {
        val state = InkContentEditState()
        state.open(
            target = InkEditTarget(
                bookUrl = "screenshot://book/luoshen-fu",
                chapterIndex = 0,
                chapterPos = 0,
            ),
            title = "洛神赋",
            plainText = false,
        )
        state.applyLoaded(
            content = "翩若惊鸿，婉若游龙。\n荣曜秋菊，华茂春松。\n髣髴兮若轻云之蔽月，飘飖兮若流风之回雪。",
            title = "洛神赋",
        )
        return state
    }

    /** 星名 CSV 夹具行（表头 + 西名 + 今名）；解析口径对齐 CsvSkyNameProvider.parse。 */
    private val skyNameRows = listOf(
        "starId,name,lang,source,isPrimary",
        "32263,Sirius,en-iau,IAU WGSN（经 HYG v44 汇编）,1",
        "32263,天狼,zh-modern,《天文学名词》（第二版，1998）,1",
    )
}
