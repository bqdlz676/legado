package io.legado.app.core.tocindex.jump

/**
 * 跳转定位输入条目（不可变纯数据快照；本包自定义模型，不引用其他 tocindex 子包类型，FQN 隔离）。
 *
 * @param anchorIndex 稳定锚点下标（0 起始）：与线性索引行的锚点口径一致，越界由定位内核夹紧
 * @param chapterNo 章节号：目录展示序号；可为非连续，最近邻比较按差值绝对值
 * @param title 标题原文；定位结果回显用，不参与匹配
 */
data class JumpEntry(
    val anchorIndex: Int,
    val chapterNo: Int,
    val title: String,
)

/**
 * 跳转命中来源枚举：直接命中 / 端点夹紧 / 最近邻回退。
 *
 * 为什么分源：上层回显跳转落点时须区分「用户点中的章」与「越界后兜到的章」，
 * 来源不同的提示文案与留痕口径不同，封闭枚举禁 `null` 兜底。
 */
enum class JumpSource {
    /** 直接命中：请求锚点 / 章节号与条目精确相等。 */
    DIRECT,

    /** 端点夹紧：请求下标越界，夹紧到首 / 末条合法端点。 */
    FALLBACK_CLAMP,

    /** 最近邻：章节号无精确相等，回退到差值绝对值最小的条目；并列取先现。 */
    FALLBACK_NEAREST,
}

/**
 * 跳转定位结果（不可变纯数据）。
 *
 * @param anchorIndex 命中条目锚点下标
 * @param chapterNo 命中条目章节号
 * @param title 命中条目标题
 * @param source 命中来源；区分直接命中与各类回退
 * @param fallbackDistance 回退距离：章节号口径为号差绝对值；直接命中为 0；端点夹紧记端点偏移
 */
data class JumpTarget(
    val anchorIndex: Int,
    val chapterNo: Int,
    val title: String,
    val source: JumpSource,
    val fallbackDistance: Int,
)
