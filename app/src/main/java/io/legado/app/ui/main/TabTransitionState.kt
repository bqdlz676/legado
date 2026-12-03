package io.legado.app.ui.main

/**
 * WB46 · 底部 Tab 切换方向与动效档位状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「点中槽位 → 切换方向（左去 / 右来）→ 动效时长档 → 连点去抖」
 * 的生命周期快照与事件；不压返回栈、不挂搜索浮层（归 WB05 [NavShellState]）、
 * 不筛书目（归 WB14 ShelfFilter*）、不持有滚动锚点（归 WB36 ScrollAnchor*），
 * 也不画 Compose / 取平台时钟。槽位集合直接复用同包 WB05 [NavTab]，不另造第二套
 * 三槽枚举（P-11：书架 · 发现 · 设置）。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言；时间戳一律由宿主注入，本件不取系统时钟。
 */

/**
 * 切换方向：按槽位固定顺序（书架 → 发现 → 设置）比较目标序与当前序得出。
 *
 * 口径（任务书 WB46）：目标序小于当前序判 [RIGHT]（右侧槽位被点中，旧页向右退出）；
 * 目标序大于当前序判 [LEFT]（左侧槽位被点中，旧页向左退出）；同槽位不产生方向。
 */
enum class TransitionDirection {

    /** 无切换：同槽位忽略 / 静止态，不带动效方向。 */
    NONE,

    /** 向左：目标槽位序大于当前槽位序（向列表更右的槽位翻）。 */
    LEFT,

    /** 向右：目标槽位序小于当前槽位序（回列表更左的槽位）。 */
    RIGHT,
}

/**
 * 动效时长档：切换动画抽象档位，归约器只登记档位与毫秒映射，不持有曲线 / 弹簧参数。
 *
 * 时长锚点（W21，docs/落文-规格切片/切片-15-全局动效铁律.md:7）：点触反馈 120ms、
 * 遮罩淡入淡出 200ms 为规格原文；280ms 档规格无 Tab 切换条目，取 Sheet 弹起 250ms
 * 与卡片浮入 350ms 之间的兜底值（理由见状态机 KDoc 与交付报告 §交付）。
 */
enum class TransitionTier(

    /** 档位映射的动画时长毫秒数；曲线 / spring 参数归画面层与 motion 契约。 */
    val durationMillis: Long,
) {

    /** 短档：点触反馈量级，120ms（切片-15:7 点触反馈 120ms）。 */
    SHORT(120L),

    /** 中档：遮罩淡入淡出量级，200ms（切片-15:7 遮罩淡入淡出 200ms）。 */
    MEDIUM(200L),

    /** 长档：Tab 跨槽转场兜底档，280ms（规格无 Tab 条目，250ms Sheet 与 350ms 卡片之间）。 */
    LONG(280L);

    companion object {

        /**
         * 档名键 → 档位；大小写不敏感，空白 / 未知键返回 null，由归约器走显式拒绝分支，
         * 不做静默兜底档位。
         */
        fun byKey(key: String?): TransitionTier? = when (key?.trim()?.uppercase()) {
            "SHORT", "S" -> SHORT
            "MEDIUM", "M" -> MEDIUM
            "LONG", "L" -> LONG
            else -> null
        }
    }
}

/**
 * 拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默吞事件。
 *
 * 被拒绝的事件不写入切换快照；拒绝前状态随 [TabTransitionState.Rejected] 原样保留。
 */
enum class TransitionRejectReason {

    /** 目标槽位键名无法解析到在册三槽之一（P-11 书架 / 发现 / 设置）。 */
    ILLEGAL_TAB,

    /** 动效时长档键名未知 / 空白，不在短 / 中 / 长三档之内。 */
    ILLEGAL_TIER,
}

/**
 * Tab 切换快照（sealed 五态）。
 *
 * 态族：静止 [Idle] → 切换中 [Switching] → 静止；同槽位请求落 [SameTabIgnored]
 * 不起动画；去抖窗口内的第二次点击落 [DebounceSuppressed]（仍留痕被抑制的目标，
 * 不吞切换结果）；非法输入落 [Rejected] 并携带原因码。
 */
sealed class TabTransitionState {

    /**
     * 静止：当前可见槽位，无在途切换；初始态落书架槽。
     *
     * @property current 当前可见槽位
     */
    data class Idle(val current: NavTab) : TabTransitionState()

    /**
     * 切换中：宿主已发起跨槽动画，落地确认前的过渡态。
     *
     * @property from 动画发起前可见槽位
     * @property target 本次切换目标槽位
     * @property direction 切换方向（[TransitionDirection.LEFT] / [RIGHT]）
     * @property tier 本次动画时长档
     * @property startedAtMillis 切换发起时刻毫秒时间戳（宿主注入时钟）
     */
    data class Switching(
        val from: NavTab,
        val target: NavTab,
        val direction: TransitionDirection,
        val tier: TransitionTier,
        val startedAtMillis: Long,
    ) : TabTransitionState()

    /**
     * 同槽位忽略：请求目标即当前槽位，不起动画、不压栈；留痕本次尝试槽位与时刻。
     *
     * @property attempted 被请求的槽位（应等于当前槽位）
     * @property atMillis 本次尝试时刻毫秒时间戳
     */
    data class SameTabIgnored(
        val attempted: NavTab,
        val atMillis: Long,
    ) : TabTransitionState()

    /**
     * 去抖抑制：距上次可接受切换不足去抖窗口，本次点击不计动画；被抑制目标留痕，
     * 窗口过期后下一次合法点击正常切换，抑制态不吞切换结果。
     *
     * @property current 抑制时刻可见槽位（未被本次点击改写）
     * @property suppressedTarget 被去抖拦下的目标槽位（供日志 / 二次复核）
     * @property suppressedAtMillis 本次被抑制时刻毫秒时间戳
     * @property lastAcceptedAtMillis 上一次可接受切换的发起时刻（去抖计时基准）
     */
    data class DebounceSuppressed(
        val current: NavTab,
        val suppressedTarget: NavTab,
        val suppressedAtMillis: Long,
        val lastAcceptedAtMillis: Long,
    ) : TabTransitionState()

    /**
     * 拒绝：事件未通过校验，未写入切换快照。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照原样保留，便于改输入后直接重试
     */
    data class Rejected(
        val reason: TransitionRejectReason,
        val stateBefore: TabTransitionState,
    ) : TabTransitionState()

    companion object {

        /**
         * 去抖窗口：连点在距上次可接受切换该窗口（含边界口径见归约器）内的第二次
         * 点击进抑制态、不计动画。
         *
         * 兜底取值：切片-15:7 未给 Tab 去抖条目；250ms 对齐 Sheet 弹起 / 气泡弹入
         * 250ms 量级，防连点连发两套跨槽转场。边界：`elapsed < 窗口` 抑制，
         * `elapsed == 窗口` 放行（临界值不算连点）。
         */
        const val DEBOUNCE_WINDOW_MILLIS: Long = 250L

        /** 初始态：静止在书架槽（P-11 默认主页口径同 WB05 回落书架）。 */
        val Initial: TabTransitionState = Idle(NavTab.BOOKSHELF)
    }
}

/**
 * Tab 切换事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [TabTransitionState]；事件分槽位请求（枚举直传 /
 * 键名解析）与落地确认三组。归约规则见 [TabTransitionMachine]，纯函数，不碰平台 /
 * 网络 / Compose。
 */
sealed interface TabTransitionEvent {

    /**
     * 槽位请求（枚举直传）：槽位与档位已在调用侧解析完成。
     *
     * @param tab 目标槽位
     * @param tier 动效时长档
     * @param now 本次请求时刻毫秒时间戳（宿主注入时钟）
     */
    data class SelectTab(
        val tab: NavTab,
        val tier: TransitionTier,
        val now: Long,
    ) : TabTransitionEvent

    /**
     * 槽位请求（键名解析）：槽位键名 / 档位键名由归约器解析；任一解析失败显式拒绝，
     * 不静默回落槽位或档位。
     *
     * @param tabKey 目标槽位键名（沿 WB05 [NavTab.byKey] 口径）
     * @param tierKey 时长档键名（沿 [TransitionTier.byKey] 口径）
     * @param now 本次请求时刻毫秒时间戳
     */
    data class SelectByKey(
        val tabKey: String?,
        val tierKey: String?,
        val now: Long,
    ) : TabTransitionEvent

    /** 切换落地确认：切换中态收口回静止在目标槽位；其余态幂等放行。 */
    object SwitchFinished : TabTransitionEvent
}
