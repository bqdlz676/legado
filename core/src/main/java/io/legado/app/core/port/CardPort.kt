package io.legado.app.core.port

/**
 * 卡片容器行为端口（FU-202 卡片容器行为 + FU-255 五态，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕卡片容器的「类属 / 五态 / 展开 / 加载 / 错误」快照若直绑既有视觉件
 * （`app/src/main/java/io/legado/app/ui/components/InkCard.kt:43` 主重载签名，
 * 三变体 `InkCard.kt:40` `enum class InkCardVariant`），纯 JVM 单测无法钉五态闭环，
 * 也无法断言「高度 / 展开变化走同一 Host、各页不自算」。本端口出 [CardState] 快照与
 * 封闭迁移动作；五态枚举 [CardPhase] 缺一即判红。
 *
 * 〔职责边界〕
 * - 本件：类属 / 五态 / 展开 / 加载 / 错误快照 + 迁移动作 + 内存假件；不算卡片高度、不画样式。
 * - 视觉侧：按快照画骨架 / 空态 / 错误角标；外观槽位归
 *   `core/host/card/CardAppearanceProvider.kt:94`。
 * - 对照组：`core/host/card/CardHostContract.kt:18` 是交互 reducer（手势 → 状态迁移
 *   规则），本件是状态接缝端口，两层并存、不改写既有 reducer；全仓无既有 `*CardPort`，
 *   不挂 2 后缀。
 *
 * 〔五态口径 FU-255〕[CardPhase.PLACEHOLDER] 占位骨架 → [CardPhase.LOADING] 加载中
 * → [CardPhase.READY] 就绪；数据空落 [CardPhase.EMPTY]；加载 / 渲染失败落
 * [CardPhase.ERROR]。视觉侧 `when` 必须五分支穷尽，缺一判红。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface CardPort {

    /** 当前卡片快照；不可变。 */
    fun snapshot(): CardState

    /**
     * 登记一次迁移动作；实现只记录 / 转发封闭动作，不在本方法内装配内容或取高度。
     */
    fun dispatch(action: CardAction)
}

/** 卡片五态（FU-255）：占位 / 加载 / 就绪 / 空 / 错误；枚举数量恒为 5，缺一判红。 */
enum class CardPhase { PLACEHOLDER, LOADING, READY, EMPTY, ERROR }

/**
 * 卡片类属：对照既有 `InkCardVariant` 三变体（InkCard.kt:40）。端口侧只收类属名，
 * 不携色值 / 圆角。新增类属须先在既有视觉件登记变体，再回填本枚举，禁凭空加档。
 */
enum class CardKind { ELEVATED, GLASS, OUTLINE }

/**
 * 卡片快照（纯数据，不携平台句柄）。
 *
 * @param kind 类属；见 [CardKind]。
 * @param phase 五态；见 [CardPhase]。
 * @param expanded 是否展开；长按 / 次级入口迁移结果，未展开为 `false`。
 * @param loading 是否加载中；与 [phase] == [CardPhase.LOADING] 互为旁证，端口不替调用方归一。
 * @param error 错误口径；`null` = 无错误；非空串 = 失败待恢复（对应 [CardPhase.ERROR]）。
 */
data class CardState(
    val kind: CardKind,
    val phase: CardPhase,
    val expanded: Boolean,
    val loading: Boolean,
    val error: String?,
)

/** 卡片迁移动作封闭集合；迁移规则不在本件执行，只登记意图。 */
sealed interface CardAction {

    /** 展开 / 收起切换；[expanded] 为目标态。 */
    data class ToggleExpanded(val expanded: Boolean) : CardAction

    /** 外部数据层推入五态；[phase] 为目标态，视觉侧不得自行改迁移规则。 */
    data class ApplyPhase(val phase: CardPhase) : CardAction
}

/**
 * 内存假件：快照可切换，动作按发生序留痕；按动作确定性迁移快照。非生产实现。
 *
 * @param initial 初始卡片快照。
 */
class FakeCardPort(initial: CardState) : CardPort {

    private var state: CardState = initial
    private val recorded: MutableList<CardAction> = mutableListOf()

    override fun snapshot(): CardState = state

    override fun dispatch(action: CardAction) {
        recorded += action
        when (action) {
            is CardAction.ToggleExpanded -> state = state.copy(expanded = action.expanded)
            is CardAction.ApplyPhase -> state = state.copy(
                phase = action.phase,
                loading = action.phase == CardPhase.LOADING,
            )
        }
    }

    /** 脚本切换快照；整体替换而非就地改字段。 */
    fun setSnapshot(next: CardState) {
        state = next
    }

    /** 已登记动作快照（发生序）；只读。 */
    fun recordedActions(): List<CardAction> = recorded.toList()
}
