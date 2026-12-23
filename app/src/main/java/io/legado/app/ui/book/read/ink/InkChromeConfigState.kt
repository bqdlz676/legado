package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Observer
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.utils.eventObservable
import kotlinx.coroutines.delay

/**
 * 页眉页脚**配置快照 + Compose 观察器**（H12：改设置回阅读页立刻生效，不靠 remember 键碰运气重组）。
 *
 * 背景：`ReadTipConfig` / `ReadBookConfig` 的槽位类型 / 模板 / 字号 / 颜色 / 模式 / 边距 /
 * 分隔线开关都是普通 Kotlin `var`，背后是内存中的 Gson `Config` 对象（持久化到
 * `readConfig.json` / `shareReadConfig.json`），**没有 Compose State 观察**，也没有
 * SharedPreferences 实例可挂监听器。旧 `InkReaderBook` 把配置值散读进各 `remember` 键：
 * 配置在设置页改完回到阅读页，若 Composition 不重组，键值不刷新，页面仍是旧口径。
 *
 * 本件把 H12 涉及的配置收成不可变 [ChromeConfigSnapshot]：
 *  - 快照值不可变、逐字段可比较；读取 / 装配口径与旧实现逐项一致（边距 / 字号 / 颜色 /
 *    分隔线 / 六槽装配一字不改），只是取值来源改为快照；
 *  - [rememberChromeConfigSnapshot] 用 `mutableStateOf` 持有当前快照，变更源触发重读后
 *    回写新快照，Composition 随 State 失效重组，下游一律从快照取值；
 *  - 判定逻辑（[snapshotDiffers]、[shouldRefreshOnEvent]、[shouldPollRead] 与回写门
 *    [ConfigSyncGate]）全部下沉为纯函数 / 纯状态机，不触 Compose / View / Context，
 *    普通 JVM 单测可构造。
 *
 * 观察源（已核实，file:line 见 `行为规格.md` 决策段）：配置真值是内存 Config 对象，
 * 无 SP 实例可挂 `OnSharedPreferenceChangeListener`；既有变更信号为全局总线
 * `EventBus.UP_CONFIG`（设置对话框写完配置后 `postEvent`），主路径按事件驱动订阅；
 * Compose 侧取不到 `LifecycleOwner` 时退化为 [CONFIG_SYNC_INTERVAL_MS] 低频轮询兜底。
 */

/**
 * 页眉页脚配置不可变快照。
 *
 * 字段分组（位置敏感，错位互换不得相等）：
 *  - 六槽类型编号：页眉左 / 中 / 右 → 页脚左 / 中 / 右（`ReadTipConfig.tipHeader*` /
 *    `tipFooter*`，0 = 无内容）；
 *  - 六槽自定义模板：与类型编号同位；`null` = 回落类型编号保留件模板，空串 = 显式清空；
 *  - 字号 / 文字色 / 分隔线色：`tipTextSize` / `tipColor` / `tipDividerColor`；
 *  - 两模式：`headerMode`（0=随状态栏 / 1=始终显示 / 2=始终隐藏）/ `footerMode`（0=显示 / 1=隐藏）；
 *  - 八边距：页眉 / 页脚各左 / 上 / 右 / 下，单位 dp（`ReadBookConfig.headerPadding*` /
 *    `footerPadding*`）；
 *  - 正文四边距 + 上下联动：`paddingTop/Bottom/Left/Right`、`paddingTopBottomLinked`；
 *  - 两分隔线开关：`showHeaderLine` / `showFooterLine`；
 *  - 状态栏可见性：`statusBarVisible`（页眉模式 0「随状态栏」裁决用；快照化后参与
 *    逐字段相等比较，状态栏显隐变化也能驱动回写重组，不再只在装配时现读）。
 */
data class ChromeConfigSnapshot(
    val headerLeftType: Int,
    val headerMiddleType: Int,
    val headerRightType: Int,
    val footerLeftType: Int,
    val footerMiddleType: Int,
    val footerRightType: Int,
    val headerLeftTemplate: String?,
    val headerMiddleTemplate: String?,
    val headerRightTemplate: String?,
    val footerLeftTemplate: String?,
    val footerMiddleTemplate: String?,
    val footerRightTemplate: String?,
    val textSize: Int,
    val textColor: Int,
    val dividerColor: Int,
    val headerMode: Int,
    val footerMode: Int,
    val headerPaddingLeft: Int,
    val headerPaddingTop: Int,
    val headerPaddingRight: Int,
    val headerPaddingBottom: Int,
    val footerPaddingLeft: Int,
    val footerPaddingTop: Int,
    val footerPaddingRight: Int,
    val footerPaddingBottom: Int,
    val bodyPaddingTop: Int,
    val bodyPaddingBottom: Int,
    val bodyPaddingLeft: Int,
    val bodyPaddingRight: Int,
    val topBottomLinked: Boolean,
    val showHeaderLine: Boolean,
    val showFooterLine: Boolean,
    /**
     * 状态栏当前是否可见（页眉模式 0 裁决用）。追加在末尾并带默认值 `false`：
     * 既有按命名实参构造 / `copy(...)` 的旧调用方无需改动；`read()` 从配置源现读灌入。
     */
    val statusBarVisible: Boolean = false,
) {

    companion object {

        /**
         * 从 `ReadTipConfig` / `ReadBookConfig` 现读装配快照（H12 唯一触配置源的入口）。
         *
         * 读取口径与旧 `InkReaderBook` 散读一致：`tipTextSize`  getter 已在配置侧夹取
         * 5..50；颜色 / 模板原样透传；边距为 dp 原值，负值夹到 0 的兜底仍在
         * `InkChromeMetrics` 边距装配层（口径不变）。
         */
        fun read(): ChromeConfigSnapshot = snapshotOf(
            headerLeftType = ReadTipConfig.tipHeaderLeft,
            headerMiddleType = ReadTipConfig.tipHeaderMiddle,
            headerRightType = ReadTipConfig.tipHeaderRight,
            footerLeftType = ReadTipConfig.tipFooterLeft,
            footerMiddleType = ReadTipConfig.tipFooterMiddle,
            footerRightType = ReadTipConfig.tipFooterRight,
            headerLeftTemplate = ReadTipConfig.tipHeaderLeftTemplate,
            headerMiddleTemplate = ReadTipConfig.tipHeaderMiddleTemplate,
            headerRightTemplate = ReadTipConfig.tipHeaderRightTemplate,
            footerLeftTemplate = ReadTipConfig.tipFooterLeftTemplate,
            footerMiddleTemplate = ReadTipConfig.tipFooterMiddleTemplate,
            footerRightTemplate = ReadTipConfig.tipFooterRightTemplate,
            textSize = ReadTipConfig.tipTextSize,
            textColor = ReadTipConfig.tipColor,
            dividerColor = ReadTipConfig.tipDividerColor,
            headerMode = ReadTipConfig.headerMode,
            footerMode = ReadTipConfig.footerMode,
            headerPaddingLeft = ReadBookConfig.headerPaddingLeft,
            headerPaddingTop = ReadBookConfig.headerPaddingTop,
            headerPaddingRight = ReadBookConfig.headerPaddingRight,
            headerPaddingBottom = ReadBookConfig.headerPaddingBottom,
            footerPaddingLeft = ReadBookConfig.footerPaddingLeft,
            footerPaddingTop = ReadBookConfig.footerPaddingTop,
            footerPaddingRight = ReadBookConfig.footerPaddingRight,
            footerPaddingBottom = ReadBookConfig.footerPaddingBottom,
            bodyPaddingTop = ReadBookConfig.paddingTop,
            bodyPaddingBottom = ReadBookConfig.paddingBottom,
            bodyPaddingLeft = ReadBookConfig.paddingLeft,
            bodyPaddingRight = ReadBookConfig.paddingRight,
            topBottomLinked = ReadBookConfig.paddingTopBottomLinked,
            showHeaderLine = ReadBookConfig.showHeaderLine,
            showFooterLine = ReadBookConfig.showFooterLine,
            statusBarVisible = !ReadBookConfig.hideStatusBar,
        )

        /**
         * 纯函数工厂：原始配置值 → 不可变快照。不触配置对象 / Compose / View / Context，
         * 普通 JVM 单测可任意构造；字段落位顺序与 [ChromeConfigSnapshot] 主构造一一对应。
         */
        fun snapshotOf(
            headerLeftType: Int,
            headerMiddleType: Int,
            headerRightType: Int,
            footerLeftType: Int,
            footerMiddleType: Int,
            footerRightType: Int,
            headerLeftTemplate: String?,
            headerMiddleTemplate: String?,
            headerRightTemplate: String?,
            footerLeftTemplate: String?,
            footerMiddleTemplate: String?,
            footerRightTemplate: String?,
            textSize: Int,
            textColor: Int,
            dividerColor: Int,
            headerMode: Int,
            footerMode: Int,
            headerPaddingLeft: Int,
            headerPaddingTop: Int,
            headerPaddingRight: Int,
            headerPaddingBottom: Int,
            footerPaddingLeft: Int,
            footerPaddingTop: Int,
            footerPaddingRight: Int,
            footerPaddingBottom: Int,
            bodyPaddingTop: Int,
            bodyPaddingBottom: Int,
            bodyPaddingLeft: Int,
            bodyPaddingRight: Int,
            topBottomLinked: Boolean,
            showHeaderLine: Boolean,
            showFooterLine: Boolean,
            statusBarVisible: Boolean = false,
        ): ChromeConfigSnapshot = ChromeConfigSnapshot(
            headerLeftType = headerLeftType,
            headerMiddleType = headerMiddleType,
            headerRightType = headerRightType,
            footerLeftType = footerLeftType,
            footerMiddleType = footerMiddleType,
            footerRightType = footerRightType,
            headerLeftTemplate = headerLeftTemplate,
            headerMiddleTemplate = headerMiddleTemplate,
            headerRightTemplate = headerRightTemplate,
            footerLeftTemplate = footerLeftTemplate,
            footerMiddleTemplate = footerMiddleTemplate,
            footerRightTemplate = footerRightTemplate,
            textSize = textSize,
            textColor = textColor,
            dividerColor = dividerColor,
            headerMode = headerMode,
            footerMode = footerMode,
            headerPaddingLeft = headerPaddingLeft,
            headerPaddingTop = headerPaddingTop,
            headerPaddingRight = headerPaddingRight,
            headerPaddingBottom = headerPaddingBottom,
            footerPaddingLeft = footerPaddingLeft,
            footerPaddingTop = footerPaddingTop,
            footerPaddingRight = footerPaddingRight,
            footerPaddingBottom = footerPaddingBottom,
            bodyPaddingTop = bodyPaddingTop,
            bodyPaddingBottom = bodyPaddingBottom,
            bodyPaddingLeft = bodyPaddingLeft,
            bodyPaddingRight = bodyPaddingRight,
            topBottomLinked = topBottomLinked,
            showHeaderLine = showHeaderLine,
            showFooterLine = showFooterLine,
            statusBarVisible = statusBarVisible,
        )
    }

    /**
     * 快照 → 六槽绑定（顺序同 `InkChromeSix.slots`：页眉左 / 中 / 右，页脚左 / 中 / 右）。
     *
     * 供 `InkChromeValues.slots(bindings = ...)` 注入，避免装配层再回头静态读 `ReadTipConfig`
     * （H12：改六槽类型 / 模板也要随快照即时生效）。纯映射，可离线单测。
     */
    fun toBindings(): List<ChromeBinding> = InkChromeSix.bindingsOf(
        headerLeft = headerLeftType,
        headerLeftTemplate = headerLeftTemplate,
        headerMiddle = headerMiddleType,
        headerMiddleTemplate = headerMiddleTemplate,
        headerRight = headerRightType,
        headerRightTemplate = headerRightTemplate,
        footerLeft = footerLeftType,
        footerLeftTemplate = footerLeftTemplate,
        footerMiddle = footerMiddleType,
        footerMiddleTemplate = footerMiddleTemplate,
        footerRight = footerRightType,
        footerRightTemplate = footerRightTemplate,
    )
}

/**
 * 两份快照是否不同：任一字段取值变化即 `true`；同值（含模板 `null` 与空串区分）即 `false`。
 *
 * 纯函数，供观察器避免同值回写触发无效重组；相等判定走 data class 逐字段 `equals`，
 * 位置敏感——边距 / 槽位在同位互换会判为不同。
 */
fun snapshotDiffers(a: ChromeConfigSnapshot, b: ChromeConfigSnapshot): Boolean = a != b

/**
 * 事件到达后是否需要回写 State：`fresh` 与当前快照 `current` 不同才回写；同值不回写、
 * 不触发重组。纯函数，判定口径与 [snapshotDiffers] 一致。
 */
fun shouldRefreshOnEvent(
    fresh: ChromeConfigSnapshot,
    current: ChromeConfigSnapshot,
): Boolean = snapshotDiffers(fresh, current)

/**
 * 轮询到点判定（纯函数）：距上次对齐已达一个间隔才触发重读；间隔非正、未到点、
 * 时间差为负均不触发。供兜底轮询路径与离线单测复用。
 */
fun shouldPollRead(nowMs: Long, lastReadMs: Long, intervalMs: Long): Boolean =
    intervalMs > 0 && nowMs - lastReadMs >= intervalMs

/**
 * 配置对齐回写门（纯状态机，不触 Compose / 配置源 / 总线）。
 *
 * 连续到达的多次配置变更只保留最后一次候选：先到的中间态不进入已提交快照；
 * 回写时以最近一次到达为准，避免中间态被当作最终结果提交。`offer` 只记候选，
 * `commit` 才把候选落成已提交快照；供观察器与离线单测复用。
 */
class ConfigSyncGate(initial: ChromeConfigSnapshot) {

    private var committed: ChromeConfigSnapshot = initial

    /** 最近一次待提交候选（尚无新到达时等于已提交快照）。 */
    var pending: ChromeConfigSnapshot = initial
        private set

    /** 是否存在相对已提交快照的待回写变更。 */
    var hasPending: Boolean = false
        private set

    /** 已提交快照（最近一次 `commit` 落定的结果）。 */
    val committedSnapshot: ChromeConfigSnapshot get() = committed

    /** 一次对齐到达：与已提交快照比较，不同则记为最新候选；相同则忽略、不动已有候选。 */
    fun offer(incoming: ChromeConfigSnapshot) {
        if (!snapshotDiffers(incoming, committed)) return
        pending = incoming
        hasPending = true
    }

    /** 把候选提交为已提交快照；提交后无待回写。 */
    fun commit() {
        committed = pending
        hasPending = false
    }
}

/**
 * 配置快照观察器：Composition 挂载后持有当前快照，订阅既有总线 `EventBus.UP_CONFIG`，
 * 事件到即现读快照；快照变化才回写 State，驱动下游重组取值。
 *
 * 变更源：设置对话框写完配置后向全局总线 `UP_CONFIG` 发事件（file:line 见 `行为规格.md`）；
 * 观察者收到事件后经 [ConfigSyncGate] / [snapshotDiffers] 过滤，同值不回写、不触发重组。
 * Compose 侧取不到 `LifecycleOwner`（`LocalLifecycleOwner.current` 为 null）时，
 * 退化为按 [CONFIG_SYNC_INTERVAL_MS] 轮询对齐兜底；Composition 释放即随
 * `DisposableEffect` / `LaunchedEffect` 结构一并停止订阅。
 */
@Composable
fun rememberChromeConfigSnapshot(): ChromeConfigSnapshot {
    val gate = remember { ConfigSyncGate(ChromeConfigSnapshot.read()) }
    var snapshot by remember { mutableStateOf(gate.committedSnapshot) }
    val owner = LocalLifecycleOwner.current

    DisposableEffect(owner) {
        val observable = eventObservable<ArrayList<Int>>(EventBus.UP_CONFIG)
        val observer = Observer<ArrayList<Int>> {
            val fresh = ChromeConfigSnapshot.read()
            gate.offer(fresh)
            if (gate.hasPending) {
                gate.commit()
                snapshot = gate.committedSnapshot
            }
        }
        if (owner != null) observable.observe(owner, observer)
        onDispose {
            if (owner != null) observable.removeObserver(observer)
        }
    }

    if (owner == null) {
        LaunchedEffect(Unit) {
            var lastReadMs = 0L
            while (true) {
                delay(CONFIG_SYNC_INTERVAL_MS)
                val nowMs = System.currentTimeMillis()
                if (shouldPollRead(nowMs, lastReadMs, CONFIG_SYNC_INTERVAL_MS)) {
                    lastReadMs = nowMs
                    val fresh = ChromeConfigSnapshot.read()
                    gate.offer(fresh)
                    if (gate.hasPending) {
                        gate.commit()
                        snapshot = gate.committedSnapshot
                    }
                }
            }
        }
    }

    return snapshot
}

/**
 * 兜底轮询间隔（毫秒）。
 *
 * 主路径为事件驱动（订阅 `UP_CONFIG`，零轮询）；本间隔仅用于 Compose 侧取不到
 * `LifecycleOwner` 的退化兜底。取值依据：配置真值是内存 Gson 对象，27 个字段全为纯 getter，
 * 一次 `read()` 无 IO、无分配放大；300ms 一次即每秒约 3.3 次对齐，开销可忽略。
 * 事件驱动未覆盖的写路径（备份恢复 / 导入直写内存 Config）见 `未闭合.md`。
 */
internal const val CONFIG_SYNC_INTERVAL_MS: Long = 300L
