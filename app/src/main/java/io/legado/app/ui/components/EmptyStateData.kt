package io.legado.app.ui.components

/**
 * 空态动作键枚举（切片-25「十一、空状态卡」三变体出口收口）。
 *
 * 为什么枚举而不是页面各自写字面量：动作文案一旦散在页面里，重试 / 去搜索 / 去书架会出现
 * 同义异名、动作与成因对不上；枚举之后呈现层按键取默认文案，接线层按键接到对应导航 / 重试入口，
 * 单测可逐键断言。新增出口只补本枚举一行，页面不许自造动作词。
 *
 * @param label 按钮短文案（≤12 字），呈现层可被宿主 [actionLabel] 覆盖。
 */
enum class EmptyAction(
    val label: String,
) {

    /** 首启空架：本机还没有任何条目；出口是去发现页挑一本（进发现页导航）。 */
    GoDiscover("去发现页看看"),

    /** 检索无果：带明确查询词但命中为零；出口是回搜索框换词 / 清空筛选（进搜索页）。 */
    GoSearch("去搜索换词"),

    /** 未找到：书目在本站 / 本架查无；出口是回书架翻本机已藏书目。 */
    GoShelf("去书架翻翻"),

    /** 不可用 / 离线：数据缺失或链路断开；出口是就地重走加载 / 连通性检查（重试入口）。 */
    Retry("重试"),
}

/**
 * 空态动作挂到的宿主回调通道（纯映射，单测逐键断言）。
 *
 * 为什么单独立通道枚举：动作键是呈现层语义（去发现 / 换词 / 回架 / 重试），回调名是宿主实现层；
 * 映射表收口在这里，页面不许把动作键对到字面 lambda；新增出口只补枚举与映射各一行。
 */
enum class EmptyActionChannel {

    /** 去发现页导航：首启空架。 */
    Discover,

    /** 回搜索框换词 / 清空筛选：检索无果。 */
    SearchRefocus,

    /** 回书架翻本机书目 / 退出搜索浮层：未找到。 */
    Shelf,

    /** 就地重试：离线 / 失败。 */
    Retry,
}

/**
 * 动作键 → 宿主回调通道的唯一映射（纯 JVM，可单测）。
 * 键与通道一一对应；新增动作键必须在此补映射，否则编译期遗漏可被单测兜住。
 */
val EmptyAction.channel: EmptyActionChannel
    get() = when (this) {
        EmptyAction.GoDiscover -> EmptyActionChannel.Discover
        EmptyAction.GoSearch -> EmptyActionChannel.SearchRefocus
        EmptyAction.GoShelf -> EmptyActionChannel.Shelf
        EmptyAction.Retry -> EmptyActionChannel.Retry
    }

/**
 * 出口键槽位闸（纯 JVM，可单测）：宿主未注入回调（[onAction] 为 null）时整键不落，
 * 不留空格 / 多余分隔线；回调非空才渲染按钮。卡片与 variants 两侧都用本函数判闸，
 * 不许各写一份 `!= null` 造成口径漂移。
 */
fun emptyActionVisible(onAction: (() -> Unit)?): Boolean = onAction != null

/** 推荐词条上限：规格「三行随机推荐书名」，超过三行截断，不破坏三行节奏。 */
const val EMPTY_RECOMMENDATION_LIMIT: Int = 3

/**
 * 未找到 / 检索无果变体的推荐词条解析（纯 JVM，单测可断言）。
 *
 * 数据口径：候选必须来自真实数据源——现有书架书名、最近阅读书目、历史搜索词；
 * 组件本身不查库，只清洗宿主注入的候选。候选清洗后为空时回落 [fallbackSearchGuides]
 * 三行「去搜索」引导；兜底行是引导语，不是伪造的书名。
 *
 * @param candidates 宿主从书架 / 最近阅读 / 搜索候选取出的原始词条。
 * @return 去重去空白后的前三行；空表返回三行既定引导语。
 */
fun resolveEmptyRecommendations(candidates: List<String>): List<String> {
    val cleaned = candidates
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    return if (cleaned.isEmpty()) {
        fallbackSearchGuides
    } else {
        cleaned.take(EMPTY_RECOMMENDATION_LIMIT)
    }
}

/**
 * 兜底引导三行：真实候选为空时的既定出口。
 *
 * 为什么不用经典书名占位：书名必须指得到书架 / 最近阅读 / 搜索候选里的真实条目；
 * 占位经典书目属于伪造数据，查不到时只能给「下一步去哪」的引导，不许编书名充数。
 */
private val fallbackSearchGuides: List<String> = listOf(
    "去搜索页换个书名",
    "按作者或朝代再找",
    "清空筛选查看全部",
)

/**
 * 离线册数文案装配（纯 JVM，单测可断言）。
 *
 * 册数口径：[localBookCount] 是宿主从书架数据源实时统计出来的数（DAO count），
 * 组件与本函数都不写死任何册数常量；宿主已拼好整句时优先采用 [injected]。
 *
 * @param localBookCount 本机可读册数；null 表示宿主尚未取到统计值，回落无册数引导句。
 * @param injected 宿主拼接好的整句（可能附书单摘要）；非空时优先返回。
 * @return 落屏文案；取不到册数时文案不出现占位「xx」，也不出现假册数。
 */
fun offlineBookCountText(localBookCount: Int?, injected: String?): String {
    if (!injected.isNullOrBlank()) return injected.trim()
    val count = localBookCount ?: return "断网时可翻阅本机留存的最近内容"
    val safeCount = count.coerceAtLeast(0)
    return "本地已有 $safeCount 本书可离线阅读"
}
