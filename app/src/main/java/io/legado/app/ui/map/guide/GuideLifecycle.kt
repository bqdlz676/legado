package io.legado.app.ui.map.guide

/**
 * 引导生命周期四态（MAP-GUIDE-01）。
 *
 * 为什么收口成枚举：自动出现 / 跳过 / 完成 / 主动重看四条路径的判定都只看这一份状态；
 * 状态写坏（JSON 损坏、未知枚举值）必须安全回落 [NotShown]，不许把异常抛到地图壳层。
 */
enum class GuideLifecycle {

    /** 从未展示过（含首次安装、复位之后）。 */
    NotShown,

    /** 展示中：本次会话正在引导里；进程被杀重进按可恢复处理。 */
    Showing,

    /** 用户主动跳过：后续不再自动出现。 */
    Skipped,

    /** 引导走完：后续不再自动出现。 */
    Completed;

    companion object {

        /**
         * 从持久化原始串还原枚举；空串 / 未知值一律回落 [NotShown]，不抛异常。
         *
         * 为什么这么兜底：旧版本写过的枚举名、手改坏的存档都可能落进来；猜一个终态会把
         * 「该出现的引导」永久藏掉，回落 NotShown 才是最不坏的选择。
         */
        fun fromRaw(raw: String?): GuideLifecycle =
            entries.firstOrNull { it.name == raw?.trim() } ?: NotShown
    }
}

/**
 * 引导持久化抽象（纯 JVM；Android 侧实现由宿主按平台存储补挂，见交付报告交接小节）。
 *
 * 为什么抽象：状态机要在无 Android 环境下单测，存储走可注入接口；读失败返回 null
 * 等价于「从没存过」，坏值交由解析层统一回落。
 */
interface GuideStateStore {

    /** 读回持久化原始串；null = 未存过；坏值交由解析层回落。 */
    fun loadRaw(): String?

    /** 写入持久化原始串；写失败由实现层兜底，不抛到状态机。 */
    fun saveRaw(raw: String)

    /** 清空持久化（复位 / 重装等价）。 */
    fun clear()
}

/**
 * 一条引导持久化记录：生命周期 + 打开计数。
 *
 * openCount 只作审计与排查线索，不参与「是否自动出现」的判定；
 * 把计数和判定解耦，避免计数被改写后改变引导是否弹出。
 */
data class GuideRecord(
    val lifecycle: GuideLifecycle,
    val openCount: Int = 0,
)
