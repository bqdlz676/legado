package io.legado.app.core.emptystate

/**
 * 为什么判定器只吃这一组纯基本量信号：分类函数必须在纯 JVM 单测里逐分支构造输入，不碰
 * Android、IO、文件、协程、日志、随机与系统钟；每个信号都带保守缺省值，缺信号时按最安全
 * 口径归类，不抛异常。
 *
 * @param loading 是否正在首屏回灌
 * @param hasNetwork 当前是否有可用链路
 * @param hasCache 本机是否留有最近快照（仅供兜底策略取用，不参与态判定）
 * @param hasQuery 当前是否带明确查询词（区分「搜索无果」与「本就无数据」）
 * @param hitCount 当前检索命中条数
 * @param candidateCount 同名候选人数（大于一为歧义未解）
 * @param parsedYear 是否解析出可信年份
 * @param frameDurationMs 最近一帧耗时毫秒，非正数视为未知、不判掉线
 * @param permissionGranted 必要权限是否已授予
 * @param hasContent 是否已有可展示正文
 */
data class StateSignals(
    val loading: Boolean = false,
    val hasNetwork: Boolean = true,
    val hasCache: Boolean = false,
    val hasQuery: Boolean = false,
    val hitCount: Int = 0,
    val candidateCount: Int = 0,
    val parsedYear: Boolean = true,
    val frameDurationMs: Int = 0,
    val permissionGranted: Boolean = true,
    val hasContent: Boolean = false,
)
