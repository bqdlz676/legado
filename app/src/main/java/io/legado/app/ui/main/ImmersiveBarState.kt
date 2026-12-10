package io.legado.app.ui.main

/**
 * WB159 · 阅读页顶部栏 / 状态栏显隐三档纯 JVM 状态定义。
 *
 * 职责口径（任务书 WB159）：三档封闭集（常显 / 自动隐藏 / 常隐）互斥切换；进入沉浸档
 * 时记忆进入前的前一档，退出沉浸时恢复该前档；未知档、自动隐藏缺阈值、阈值非正、同刻
 * 请求常显与常隐冲突一律落封闭拒绝分支，不抛裸异常、不返回 null、不静默降级。
 *
 * 分域：本件只管档位与阈值快照、事件与结果态；切档归约规则见 [ImmersiveBarMachine]。
 * 档位切换的动效时长 / 曲线归 ui/motion/contract MotionSpec，底部导航归 WB110
 * [BottomNavMachine]，书架网格分域归 [GridColumnResolver]，本件不干预。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言；三档集合按 [ImmersiveBarMode.defaultOrder] 固定序，结果不依赖
 * 访问序与 hash 序。
 */

/**
 * 显隐三档封闭集：三档互斥，同刻只能落其中之一。
 */
enum class ImmersiveBarMode {

    /** 常显：顶部栏与状态栏常驻可见，阅读页初始默认档。 */
    ALWAYS_VISIBLE,

    /**
     * 自动隐藏：空闲达延迟阈值后收起；滚动位移超触发阈值或点按呼出。本件只登记档位与
     * 阈值，收起 / 呼出的动效时长与曲线不在本件实现。
     */
    AUTO_HIDE,

    /** 常隐：沉浸阅读，顶部栏与状态栏持续收起，需手动呼出。 */
    ALWAYS_HIDDEN;

    /**
     * 是否沉浸档：除常显外两档均为沉浸档；进入沉浸时记忆前档，退出沉浸时恢复。
     */
    val isImmersive: Boolean
        get() = this != ALWAYS_VISIBLE

    companion object {

        /** 三档固定序：常显 → 自动隐藏 → 常隐；快照与结果按此序，不随访问序漂移。 */
        val defaultOrder: List<ImmersiveBarMode> = entries.toList()

        /**
         * 档名键 → 档位；大小写不敏感。空白 / 未知键 / null 返回 null，由归约器走
         * [ImmersiveBarRejectReason.UNKNOWN_MODE] 显式拒绝，不静默回落默认档。
         */
        fun byKey(key: String?): ImmersiveBarMode? = when (key?.trim()?.uppercase()) {
            "ALWAYS_VISIBLE", "VISIBLE", "SHOW" -> ALWAYS_VISIBLE
            "AUTO_HIDE", "AUTO", "AUTOHIDE" -> AUTO_HIDE
            "ALWAYS_HIDDEN", "HIDDEN", "HIDE" -> ALWAYS_HIDDEN
            else -> null
        }
    }
}

/**
 * 拒绝原因：每条边界分支显式登记，禁静默吞事件、禁 null 兜底、禁空白态降级。
 */
enum class ImmersiveBarRejectReason {

    /** 目标档键名 / 枚举无法解析到在册三档之一。 */
    UNKNOWN_MODE,

    /** 切自动隐藏未给阈值：延迟毫秒与触发位移任一为空即拒绝。 */
    AUTO_HIDE_MISSING_THRESHOLD,

    /** 自动隐藏阈值非正：延迟毫秒 ≤ 0 或触发位移 ≤ 0 即拒绝。 */
    THRESHOLD_NON_POSITIVE,

    /** 同一刻同时请求常显与常隐，两互斥档冲突，请求不落地。 */
    VISIBLE_HIDDEN_CONFLICT,

    /** 退出沉浸时无前档可恢复：初始态或已恢复后再次请求恢复。 */
    RESTORE_NO_PREVIOUS,
}

/**
 * 顶部栏 / 状态栏显隐状态快照。
 *
 * @property current 当前可见档位，三档之一
 * @property remembered 进入沉浸前记忆的前一档；未进入过沉浸为 null，退出沉浸恢复后清空
 * @property autoHideDelayMillis 自动隐藏空闲延迟阈值（毫秒）；非自动隐藏档恒为 null
 * @property scrollTriggerOffsetPx 滚动触发隐藏的位移阈值（像素）；非自动隐藏档恒为 null
 */
data class ImmersiveBarState(
    val current: ImmersiveBarMode,
    val remembered: ImmersiveBarMode?,
    val autoHideDelayMillis: Long?,
    val scrollTriggerOffsetPx: Int?,
) {

    companion object {

        /**
         * 自动隐藏默认空闲延迟（毫秒）。
         *
         * 兜底取值：规格无阅读页空闲隐藏超时条目——`docs/落文-规格切片/切片-15-全局动效
         * 铁律.md:7` 仅登记动画时长（点触反馈 120ms、遮罩淡入淡出 200ms、气泡 250ms、
         * 卡片 stagger 350ms、翻页掀角 400ms），无空闲超时；`docs/规格-功能与交互底层
         * -统一.md:126` 手势分区只定性「位移超阈值」，亦无超时。3D 战役回放域的
         * `app/src/main/java/io/legado/app/ui/map/replay/ReplayConfig.kt:35`
         * `TOP_BAR_IDLE_MS = 3000L` 属切片-07 回放域，不跨域借用。兜底取 2000ms：
         * 阅读页无操作两秒后收起顶栏，量级介于点触反馈与回放空闲超时之间。
         */
        const val DEFAULT_AUTO_HIDE_DELAY_MILLIS: Long = 2000L

        /**
         * 滚动触发隐藏的默认位移阈值（像素）。
         *
         * 兜底取值：`docs/规格-功能与交互底层-统一.md:126` 仅定性「滑：位移超阈值 →
         * 翻页」，未给像素值；切片-09 阅读页竖排条目（列宽 / 行距 / 字号）亦未给滚动
         * 触发量。兜底取 16px：轻量触发量，避免页面小幅抖动误收起顶栏，取值待规格补条
         * 目后回填。
         */
        const val DEFAULT_SCROLL_TRIGGER_OFFSET_PX: Int = 16

        /** 初始态：常显、无前档记忆、无阈值。 */
        val Initial: ImmersiveBarState = ImmersiveBarState(
            current = ImmersiveBarMode.ALWAYS_VISIBLE,
            remembered = null,
            autoHideDelayMillis = null,
            scrollTriggerOffsetPx = null,
        )
    }
}

/**
 * 顶部栏 / 状态栏显隐事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [ImmersiveBarState]；归约规则见 [ImmersiveBarMachine]，
 * 纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface ImmersiveBarEvent {

    /**
     * 切到指定档（枚举直传）。
     *
     * @param mode 目标档；null 落 [ImmersiveBarRejectReason.UNKNOWN_MODE]
     * @param autoHideDelayMillis 切自动隐藏所需的空闲延迟阈值（毫秒）；非自动隐藏档忽略
     * @param scrollTriggerOffsetPx 切自动隐藏所需的滚动触发位移阈值（像素）；非自动隐藏档忽略
     */
    data class SelectMode(
        val mode: ImmersiveBarMode?,
        val autoHideDelayMillis: Long?,
        val scrollTriggerOffsetPx: Int?,
    ) : ImmersiveBarEvent

    /**
     * 切档请求（键名解析）：键名由归约器按 [ImmersiveBarMode.byKey] 解析；未知键名
     * 显式拒绝，不静默回落档位。
     *
     * @param modeKey 目标档键名（沿 [ImmersiveBarMode.byKey] 口径）
     * @param autoHideDelayMillis 切自动隐藏所需的空闲延迟阈值（毫秒）
     * @param scrollTriggerOffsetPx 切自动隐藏所需的滚动触发位移阈值（像素）
     */
    data class SelectByKey(
        val modeKey: String?,
        val autoHideDelayMillis: Long?,
        val scrollTriggerOffsetPx: Int?,
    ) : ImmersiveBarEvent

    /**
     * 并置显隐请求：宿主同一刻同时提出常显与常隐两项要求。两标志皆真构成互斥冲突，
     * 落 [ImmersiveBarRejectReason.VISIBLE_HIDDEN_CONFLICT]；仅一真按该档切换；
     * 皆真之外皆假落 [ImmersiveBarRejectReason.UNKNOWN_MODE]。
     */
    data class RequestExclusivePair(
        val wantAlwaysVisible: Boolean,
        val wantAlwaysHidden: Boolean,
    ) : ImmersiveBarEvent

    /** 退出沉浸：回到进入沉浸前记忆的前一档，并清空记忆；无前档落拒绝分支。 */
    object RestorePrevious : ImmersiveBarEvent
}

/**
 * 归约结果（sealed 三族）：接受分「已切换 / 已恢复」两态，边界落 [Rejected]。
 *
 * 被拒绝的事件不写入快照；拒绝前状态随 [Rejected] 原样保留，便于改输入后直接重试。
 */
sealed class ImmersiveBarResult {

    /**
     * 已切换：一次被接受的档位切换落地。
     *
     * @property state 归约后的新快照
     * @property current 归约后当前档
     * @property previous 切换前的前一档（同档重复切时与当前档相同，幂等放行）
     */
    data class Switched(
        val state: ImmersiveBarState,
        val current: ImmersiveBarMode,
        val previous: ImmersiveBarMode,
    ) : ImmersiveBarResult()

    /**
     * 已恢复：退出沉浸，回到进入沉浸前记忆的前一档。
     *
     * @property state 归约后的新快照（记忆已清空，阈值随非自动隐藏档置空）
     * @property restoredTo 恢复到的档位
     */
    data class Restored(
        val state: ImmersiveBarState,
        val restoredTo: ImmersiveBarMode,
    ) : ImmersiveBarResult()

    /**
     * 拒绝：事件未通过校验，未写入显隐快照。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照原样保留
     */
    data class Rejected(
        val reason: ImmersiveBarRejectReason,
        val stateBefore: ImmersiveBarState,
    ) : ImmersiveBarResult()
}
