package io.legado.app.core.emptystate

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `StateClassifier` 判定链纯 JVM 校验。
 *
 * 断言全部回源生产件：枚举常量名取自 [EmptyState]，信号字段名与类型取自 [StateSignals]，
 * 优先序取自 [StateClassifier.classify] 源码分支顺序（失败组 权限 > 链路 > 掉线 > 消歧，
 * 其后加载，再后空组 年份缺失 > 检索无果 > 无数据，末位就绪）。
 *
 * 本文件只测 classify 本身，不测规划动作、不测落地文案；不实例化 Android、IO、协程或时钟。
 * 每条用例标注改坏哪条规则会让它红。
 */
class StateClassifierTest {

    /** 与 [StateSignals] 缺省值逐字对齐；缺信号时按最安全口径归类，不抛异常。 */
    private fun signals(
        loading: Boolean = false,
        hasNetwork: Boolean = true,
        hasCache: Boolean = false,
        hasQuery: Boolean = false,
        hitCount: Int = 0,
        candidateCount: Int = 0,
        parsedYear: Boolean = true,
        frameDurationMs: Int = 0,
        permissionGranted: Boolean = true,
        hasContent: Boolean = false,
    ) = StateSignals(
        loading = loading,
        hasNetwork = hasNetwork,
        hasCache = hasCache,
        hasQuery = hasQuery,
        hitCount = hitCount,
        candidateCount = candidateCount,
        parsedYear = parsedYear,
        frameDurationMs = frameDurationMs,
        permissionGranted = permissionGranted,
        hasContent = hasContent,
    )

    // ── 一、单分支命中 ──────────────────────────────────────────

    @Test
    fun `权限未授予归权限被拒`() {
        // 红点：权限拒被排在链路之后，硬阻塞先被空态或断网文案盖住，本用例红。
        assertEquals(
            EmptyState.PermissionDenied,
            StateClassifier.classify(signals(permissionGranted = false, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `无链路归网络断开`() {
        assertEquals(
            EmptyState.NetworkDown,
            StateClassifier.classify(signals(hasNetwork = false, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `单帧超阈值归帧率掉线`() {
        // 阈值由 FRAME_DROP_THRESHOLD_MS 定义，用阈值加一验证越过，不写死数字。
        val justOver = StateClassifier.FRAME_DROP_THRESHOLD_MS + 1
        assertEquals(
            EmptyState.FrameDropped,
            StateClassifier.classify(signals(frameDurationMs = justOver, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `多名候选归消歧失败`() {
        assertEquals(
            EmptyState.DisambiguationFailed,
            StateClassifier.classify(signals(candidateCount = 2, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `回灌途中归加载中`() {
        // 红点：加载被空态抢画，回灌途中先弹出无数据文案，本用例红。
        assertEquals(
            EmptyState.Loading,
            StateClassifier.classify(signals(loading = true, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `年份未解析归年份缺失`() {
        assertEquals(
            EmptyState.YearMissing,
            StateClassifier.classify(signals(parsedYear = false, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `带查询零命中归检索无果`() {
        assertEquals(
            EmptyState.SearchNoResult,
            StateClassifier.classify(signals(hasQuery = true, hitCount = 0)),
        )
    }

    @Test
    fun `无查询零命中归本就无数据`() {
        assertEquals(
            EmptyState.NoData,
            StateClassifier.classify(signals(hasQuery = false, hitCount = 0)),
        )
    }

    @Test
    fun `候选为零即使有正文仍归无数据`() {
        // 源码分支：候选数为零先于正文判定归无数据；红点：该分支被删掉，本用例红。
        assertEquals(
            EmptyState.NoData,
            StateClassifier.classify(signals(candidateCount = 0, hitCount = 3, hasContent = true)),
        )
    }

    @Test
    fun `有命中无正文归无数据`() {
        // 命中数只是查到几行；拿不出可展示正文时界面仍不能报就绪。
        assertEquals(
            EmptyState.NoData,
            StateClassifier.classify(signals(hitCount = 3, hasContent = false)),
        )
    }

    @Test
    fun `唯一候选有正文归就绪`() {
        assertEquals(
            EmptyState.Ready,
            StateClassifier.classify(signals(candidateCount = 1, hitCount = 3, hasContent = true)),
        )
    }

    // ── 二、失败组与空组优先级交叉 ──────────────────────────────

    @Test
    fun `权限拒先于断网`() {
        assertEquals(
            EmptyState.PermissionDenied,
            StateClassifier.classify(signals(permissionGranted = false, hasNetwork = false)),
        )
    }

    @Test
    fun `断网先于掉帧与歧义`() {
        assertEquals(
            EmptyState.NetworkDown,
            StateClassifier.classify(
                signals(hasNetwork = false, frameDurationMs = 60, candidateCount = 2),
            ),
        )
    }

    @Test
    fun `掉帧先于歧义`() {
        assertEquals(
            EmptyState.FrameDropped,
            StateClassifier.classify(signals(frameDurationMs = 60, candidateCount = 2)),
        )
    }

    @Test
    fun `歧义先于加载`() {
        assertEquals(
            EmptyState.DisambiguationFailed,
            StateClassifier.classify(signals(candidateCount = 2, loading = true)),
        )
    }

    @Test
    fun `加载先于年份缺失`() {
        assertEquals(
            EmptyState.Loading,
            StateClassifier.classify(signals(loading = true, parsedYear = false)),
        )
    }

    @Test
    fun `年份缺失先于检索无果`() {
        assertEquals(
            EmptyState.YearMissing,
            StateClassifier.classify(signals(parsedYear = false, hasQuery = true, hitCount = 0)),
        )
    }

    // ── 三、安全侧兜底：非法或越界输入不抛异常 ─────────────────

    @Test
    fun `负命中数不抛异常落安全态`() {
        // 红点：负命中数穿透到后续分支抛越界，或被误判成就绪，本用例红。
        assertEquals(
            EmptyState.NoData,
            StateClassifier.classify(signals(hitCount = -1, hasQuery = false)),
        )
        assertEquals(
            EmptyState.SearchNoResult,
            StateClassifier.classify(signals(hitCount = -1, hasQuery = true)),
        )
    }

    @Test
    fun `非正帧耗时不判掉线不抛异常`() {
        // 零与负数视为未知帧耗时，不越过掉线阈值；其余信号按就绪口径归类。
        assertEquals(
            EmptyState.Ready,
            StateClassifier.classify(signals(frameDurationMs = 0, candidateCount = 1, hitCount = 3, hasContent = true)),
        )
        assertEquals(
            EmptyState.Ready,
            StateClassifier.classify(signals(frameDurationMs = -5, candidateCount = 1, hitCount = 3, hasContent = true)),
        )
    }
}
