package io.legado.app.core.host

/**
 * U6 半屏 Sheet · 交互契约（功能侧冻结项，视觉接缝）。
 *
 * 〔边界口径〕与 [ReadingHost] 同一纪律：本契约只声明交互状态快照 [HostState]、用户输入
 * 翻译出的动作 [HostAction]、状态迁移规则 [SheetHostReducer]；配色、圆角、阴影、字体、
 * 图标、动效曲线、遮罩质感一律归视觉侧，core 不持有任何外观类型，也不 import 任何
 * `android.*` / `io.legado.app.ui.*` 类型（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔迁移规则从哪来〕开合 / 拖拽阈值 / 下甩速度 / 回弹 / 返回键吞并 / 关闭后内容不丢，
 * 这套业务语义原样沿用既有 `ui/components/HalfSheetModel.kt` 的 `HalfSheetAnchors`：
 * - 低段阈值 0.15f：`HalfSheetModel.kt:37`（`DISMISS_THRESHOLD`）；
 * - 下甩速度 600 px/s：`HalfSheetModel.kt:40`（`DISMISS_VELOCITY_PX_PER_SEC`）；
 * - 高度上限 60%：`HalfSheetModel.kt:28`（`MAX_HEIGHT_FRACTION`）；
 * - 判定式：`HalfSheetModel.kt:80-84`（`shouldDismiss`）。
 * 为什么常数在这里再写一份：core 纯度闸禁止 core 反向 import ui 包，无法直接引用
 * `HalfSheetAnchors`；故阈值/速度/上限在本契约镜像一份，注释指向源头行。双份常数的
 * 单源合并留待旧件下沉 core 后收口（登记见实现报告「新发现问题」节），本单不重写业务
 * 语义、不改判定口径。
 *
 * 〔§5.4 关闭后状态不变〕[HostState.contentSlots] 是内容槽的有序标识列表；Close /
 * 回弹 / 返回键吞并都只改开合与进度，不动这份列表。视觉侧渲染顺序必须逐槽按此列表走，
 * 不得自行重排。
 */
interface SheetHostContract {

    /**
     * 交互状态快照：不可变，视觉侧只读它来画，不得就地改状态。
     *
     * @param open 是否已展开（false = 收起，不占用交互层）
     * @param progress 展开进度 0f（收起）..1f（全升）；拖拽跟手期间落在两者之间
     * @param closable 当前是否可关（加载 / 禁用等降级态不可由拖拽/返回键关掉）
     * @param contentSlots 内容槽顺序标识（对应 §5.2 人物五段 / §5.3 字词四段）；
     *        开合前后必须逐项相等，关闭不得重排或丢槽
     */
    data class HostState(
        val open: Boolean,
        val progress: Float,
        val closable: Boolean,
        val contentSlots: List<String>,
    ) {
        companion object {
            /** 收起态空槽兜底：无宿主内容可采时使用，不代表真实分区。 */
            val Closed: HostState = HostState(
                open = false,
                progress = 0f,
                closable = true,
                contentSlots = emptyList(),
            )
        }
    }

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface HostAction {
        /**
         * 跟手拖拽中。
         * @param fraction 当前 Sheet 高度占屏比例 0f..1f
         * @param velocityPxPerSec 垂直速度（正值向下，px/s）
         */
        data class Drag(val fraction: Float, val velocityPxPerSec: Float) : HostAction

        /**
         * 拖拽松手：按阈值 / 速度判定关闭还是回弹。
         * @param velocityPxPerSec 松手瞬间垂直速度（正值向下，px/s）
         */
        data class Release(val velocityPxPerSec: Float) : HostAction

        /** 打开（弹起）。 */
        data object Open : HostAction

        /** 关闭（点遮罩 / 手势达标 / 外部 dismiss）。 */
        data object Close : HostAction

        /** 系统返回键按下；迁移器同时给出是否吞并（展开态吞并，收起态交还宿主）。 */
        data object BackPressed : HostAction
    }

    /**
     * 迁移结果：下一个快照 + 返回键是否被吞并。
     * @param next 迁移后的状态快照
     * @param consumeBack true = 返回键被本 Sheet 吞并（不再上溯宿主）；
     *        false = 未吞并，宿主可继续处理返回栈
     */
    data class ReduceResult(
        val next: HostState,
        val consumeBack: Boolean,
    )

    /** 契约常数与迁移文字声明（视觉侧实现必须满足；外观表现不受约束）。 */
    object Contract {
        /** 拖拽低于该占屏比例视为关闭（未过阈值回弹）；源头 `HalfSheetModel.kt:37`。
         *  判据为严格 `fraction < DISMISS_THRESHOLD`：恰等于 0.15f 不算达标、回弹（Q-755 M-2 补明）。 */
        const val DISMISS_THRESHOLD: Float = 0.15f

        /** 快速下甩关闭速度阈值（px/s，正值向下）；源头 `HalfSheetModel.kt:40`。
         *  判据为严格 `velocity > DISMISS_VELOCITY_PX_PER_SEC`：恰等于 600f 不算达标（Q-755 M-2 补明）。 */
        const val DISMISS_VELOCITY_PX_PER_SEC: Float = 600f

        /** Sheet 最大高度占屏比例；源头 `HalfSheetModel.kt:28`。
         *  判据为严格 `fraction < MAX_HEIGHT_FRACTION`：恰等于 0.60f 时若速度未达标则不关闭（Q-755 M-2 补明）。 */
        const val MAX_HEIGHT_FRACTION: Float = 0.60f

        /**
         * 状态迁移规则（文字收口，纯函数实现见 [SheetHostReducer]）：
         * Closed --Open--> Open(progress=1)；Open --Close/Release 达标--> Closed；
         * Open --Release 未达标--> 回弹 Open(progress=1)；Open --BackPressed--> 吞并并关闭；
         * Closed --BackPressed--> 不吞并，状态原样；任何迁移都不改 [HostState.contentSlots] 顺序。
         */
        val transitions: String =
            "Closed--Open-->Open; Open--Close|Release(达标)-->Closed; " +
                "Open--Release(未达标)-->Open; Open--BackPressed-->吞并+关闭; " +
                "Closed--BackPressed-->不吞并; contentSlots 全程不变"
    }
}

/**
 * 交互状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照 + 返回键吞并标记。
 *
 * 为什么归 core：迁移规则是零 android import 的纯 JVM 规则，与 `ReadingHostReducer` 同类，
 * 可在纯 JVM 下单测；视觉侧不许自己改状态，只能发动作，规则全部收口在这里。
 */
// Kotlin 规则：`object X : Interface` 不继承接口内嵌套类型名，裸用 HostState / HostAction /
// ReduceResult / Contract 一律 Unresolved（与 ReadingHost.kt 同一根因，CI 实红于 46392879867）。
// 故取文件级别名：对外契约名一字不改（测试仍以 SheetHostContract.HostState 全限定引用）。
private typealias SheetState = SheetHostContract.HostState
private typealias SheetAction = SheetHostContract.HostAction
private typealias SheetReduce = SheetHostContract.ReduceResult
private typealias SheetConst = SheetHostContract.Contract

object SheetHostReducer : SheetHostContract {

    /**
     * 纯函数迁移：不读全局状态、不调平台 API。
     *
     * 〔写法口径·勿回退〕Kotlin 不把接口内嵌套类型带进实现体作用域，裸写
     * HostState / HostAction.X / ReduceResult / Contract 全部 Unresolved，
     * typealias 走 `别名.Open` 同样解析不到（CI 实红 46392879867 / 46393607105）。
     * 实现体一律全限定：SheetHostContract.X。
     */
    fun reduce(
        state: SheetHostContract.HostState,
        action: SheetHostContract.HostAction
    ): SheetHostContract.ReduceResult = when (action) {
        is SheetHostContract.HostAction.Open -> SheetHostContract.ReduceResult(
            next = state.copy(open = true, progress = 1f, closable = true),
            consumeBack = false,
        )

        is SheetHostContract.HostAction.Close -> SheetHostContract.ReduceResult(
            // §5.4：关闭只改开合与进度，contentSlots 原样保留。
            next = state.copy(open = false, progress = 0f),
            consumeBack = false,
        )

        is SheetHostContract.HostAction.Drag ->
            if (!state.open || action.fraction.isNaN()) { // !open 早退；fraction 为 NaN 的坏帧丢弃，进度保留上一合法值（coerceIn 对 NaN 无效，不入库污染状态）
                SheetHostContract.ReduceResult(state, consumeBack = false)
            } else {
                SheetHostContract.ReduceResult(
                    next = state.copy(
                        progress = action.fraction.coerceIn(
                            0f,
                            SheetHostContract.Contract.MAX_HEIGHT_FRACTION
                        ),
                    ),
                    consumeBack = false,
                )
            }

        is SheetHostContract.HostAction.Release ->
            if (!state.open) {
                SheetHostContract.ReduceResult(state, consumeBack = false)
            } else if (state.closable && shouldDismiss(state.progress, action.velocityPxPerSec)) {
                // closable=false（加载/禁用等降级态）：KDoc :33 明写「不可由拖拽/返回键关掉」。
                // 此前 Release 分支未校验 closable，只有 BackPressed 校验，导致降级态拖到底松手会关掉——
                // 与契约冲突（Q-755 X-1）。dragOffset 跟手照旧，只是松手不落地关闭、回弹全升。
                SheetHostContract.ReduceResult(
                    next = state.copy(open = false, progress = 0f),
                    consumeBack = false,
                )
            } else {
                // 未过阈值：回弹到唯一停留锚点（全升），槽位不动。
                SheetHostContract.ReduceResult(
                    next = state.copy(progress = 1f),
                    consumeBack = false,
                )
            }

        is SheetHostContract.HostAction.BackPressed ->
            if (state.open && state.closable) {
                // 展开态返回键被吞并：本 Sheet 消费，转关闭态，不上溯宿主返回栈。
                SheetHostContract.ReduceResult(
                    next = state.copy(open = false, progress = 0f),
                    consumeBack = true,
                )
            } else {
                // 收起态（或降级不可关态）：不吞并，交还宿主处理。
                SheetHostContract.ReduceResult(state, consumeBack = false)
            }
    }

    /**
     * 是否跟手关闭：拖出高度低于低段阈值，或中段高度下快速下甩。
     * 判定式原样沿用 `HalfSheetModel.kt:80-84`，仅阈值常数改为本契约镜像值。
     */
    private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
        // NaN 守卫：coerceIn 对 NaN 夹持无效、NaN 与任何值比较恒 false；NaN 视为不可关闭（保守短路 false，不误关，与未打开态早退同口径）。
        if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false
        val c = SheetHostContract.Contract
        val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)
        return clamped < c.DISMISS_THRESHOLD ||
            (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)
    }
}
