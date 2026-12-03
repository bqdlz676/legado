package io.legado.app.core.ink

/**
 * 笔迹采样点「最小间距丢点」冻结纯 JVM 内核（core 侧只落不可变状态与封闭结论）。
 *
 * 〔干什么〕对一笔已上报的采样点列（批量、事后）按「与上一保留点的欧氏距离 ≥ 最小间距」
 * 做丢点判据：首点无条件保留，末点强制保留；间距不足的内部点丢弃并计数。本件只算距离与
 * 保留 / 丢弃判据，不做平滑、不出贝塞尔段、不派生笔宽，不碰 `Canvas` / `Path`、不读时钟、
 * 不接平台随机源。
 *
 * 〔分工划界〕双阈值流式准入 + 速度派生笔宽归 [InkStrokeState] / [InkStrokeSampler]；
 * RDP 垂直距离抽稀与贝塞尔骨架归 [StrokeSmoother]；方向折返 / 抖动剔除归 [StrokeDirectionFilter]；
 * 导出三件契约与位图降采样归 ui 契约层 `InkExportPayload`。本件只管「相邻保留点最小间距」一条判据。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；六类边界（点数 < 2、间距非正、坐标越界、
 * 连续重复点、全点被丢弃、间距大于整条轨迹长度）各落显式分支，禁 `null` 兜底、禁裸抛、
 * 禁静默降级；阈值集中在 [InkSampleDropConfig]。core 侧不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。
 */

/**
 * 丢点判据阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕能锚到既有件 / 规格的逐条标路径行号；规格未给的写兜底取值理由，B 段接线补口径时
 * 只改本类。
 */
data class InkSampleDropConfig(
    /** 相邻保留点最小间距（坐标单位）：与上一保留点距离小于此值的内部点丢弃。 */
    val minSpacing: Float = DEFAULT_MIN_SPACING,
    /** 坐标合法上界（含）：横纵坐标超过此值落坐标越界拒绝态。 */
    val maxCoordinate: Float = DEFAULT_MAX_COORDINATE,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkSampleDropConfig = InkSampleDropConfig()

        /**
         * 最小间距 2.0 坐标单位：锚既有采样口径
         * `core/src/main/java/io/legado/app/core/ink/InkStrokeState.kt:50`
         * `StrokeConfig.DEFAULT_MIN_SPACING = 2.0f`；本件批量事后抽稀与流式采样共用同一间距档，
         * 避免同一笔上两套间距口径互相打架。
         */
        const val DEFAULT_MIN_SPACING: Float = 2.0f

        /**
         * 坐标上界 4096 坐标当量：锚导出契约
         * `app/src/main/java/io/legado/app/ui/components/inkslate/contract/InkExportPayload.kt:29`
         * `MAX_SIDE = 4096`；core 坐标当量与 px / dp 当量的换算由上层接线对齐，B 段接入真实
         * 画布尺寸时只改本常量。
         */
        const val DEFAULT_MAX_COORDINATE: Float = 4096f
    }
}

/**
 * 待判采样点：坐标为不可变标量；合法性由过滤器校验通过后才进入保留列。
 *
 * 〔为什么存在〕把位置绑成不可变值，状态机只在本类型上传递，不泄露可变列表；压感 / 时间戳
 * 不属于本判据域，缺省不带入，避免两套口径污染。
 */
data class InkDropSample(
    /** 横坐标（坐标单位）；必为有限值且落在 [0, maxCoordinate] 闭区间内。 */
    val x: Float,
    /** 纵坐标（坐标单位）；必为有限值且落在 [0, maxCoordinate] 闭区间内。 */
    val y: Float,
)

/**
 * 丢点判据结论（sealed 七分支；每个边界态都带非空定位说明或回显原值，禁 `null` 兜底）。
 *
 * 上层 `when(result)` 须穷尽七分支，不允许把任一结论读成默认空列表或空占位。
 */
sealed interface InkSampleDropResult {

    /**
     * 保留态：点列通过全部校验，内部点按最小间距丢弃；首末点必在列，顺序与输入一致。
     *
     * @param retained 保留点列；顺序与采样点上报顺序一致。
     * @param retainedCount 保留点数，与 [retained] 长度一致。
     * @param droppedCount 被间距闸丢弃的内部点数；首末点永不计入丢弃。
     */
    data class Kept(
        val retained: List<InkDropSample>,
        val retainedCount: Int,
        val droppedCount: Int,
    ) : InkSampleDropResult

    /** ① 点数不足：输入序列 < 2，两点才能构成间距判据；[count] 回显实际点数。 */
    data class TooFewPoints(val count: Int) : InkSampleDropResult

    /** ② 间距非法：最小间距非有限或 ≤ 0；[spacing] 回显被拒阈值，不静默夹取为默认值。 */
    data class SpacingInvalid(val spacing: Float) : InkSampleDropResult

    /**
     * ③ 坐标越界：x / y 为 NaN / ±Inf 等非有限值，或越出 [0, maxCoordinate] 闭区间。
     *
     * @param index 首处非法下标。
     * @param point 回显非法点原值。
     * @param bound 本配置坐标上界（回显，便于留痕复核）。
     */
    data class CoordinateOutOfRange(
        val index: Int,
        val point: InkDropSample,
        val bound: Float,
    ) : InkSampleDropResult

    /**
     * ④ 连续重复点：与上一相邻点坐标完全重合（距离 0）。
     *
     * @param index 重复点下标。
     * @param point 回显重复点原值。
     */
    data class DuplicatePoint(val index: Int, val point: InkDropSample) : InkSampleDropResult

    /**
     * ⑤ 全点被丢弃：抽稀后退化到保留列不足两点（防御性分支；首末强制保留下仅在非相邻重复
     * 等异常退化时出现，正常路径不可达，保留分支供上层穷尽与留痕）。
     *
     * @param attemptedCount 参与判据的输入点数。
     */
    data class AllDropped(val attemptedCount: Int) : InkSampleDropResult

    /**
     * ⑥ 间距大于整条轨迹长度：阈值 > 相邻段里程总和，任何内部点都达不到间距档；端点随
     * [endpoints] 回显，不静默降级为单端点。
     *
     * @param spacing 被拒的最小间距阈值。
     * @param trajectoryLength 整条轨迹里程（相邻段欧氏长度之和，坐标单位）。
     * @param endpoints 轨迹首末点回显；顺序为「首点、末点」。
     */
    data class SpacingExceedsTrajectory(
        val spacing: Float,
        val trajectoryLength: Float,
        val endpoints: List<InkDropSample>,
    ) : InkSampleDropResult
}
