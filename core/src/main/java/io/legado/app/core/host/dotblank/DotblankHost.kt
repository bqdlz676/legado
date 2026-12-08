package io.legado.app.core.host.dotblank

/**
 * 三态空态归类宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 点距、点径或压深为负：参数非法，进 Failed 态。
 * - 点距为 0：无网格间距，进 Empty 态。
 * - 点径为 0：点径非法，进 Empty 态。
 * - 压深为 0：未起压，进 Empty 态。
 * - 三类信号齐备为正常就绪态，文案键与建议均为空串。
 */
class DotblankHost {

    private val recorder = DotblankStatsRecorder()

    private var initialized = false
    private var last: BlankState = BlankState(0, 0, 0, BlankKind.None, "", "", "")
    private var lastMark: BlankMark = BlankMark.OK

    /** 投递一个判定事件，返回空态只读快照；统一入口分流到归类或复位，外部不直接改写内部状态。 */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Classify -> classify(event.pitch, event.diameter, event.depth, event.nowMs)
        is BlankEvent.Reset -> onReset()
    }

    /** 归类一组空态信号，返回命中类别、文案键与建议；判定与文案键收口在此，上层不就地拼文案。 */
    fun classify(pitch: Int, diameter: Int, depth: Int, nowMs: Long): BlankState {
        recorder.recordGauge(nowMs)
        if (pitch < MIN_VALUE || diameter < MIN_VALUE || depth < MIN_VALUE) {
            return fail(pitch, diameter, depth, "blank parameter invalid")
        }
        if (pitch == ZERO) {
            recorder.recordNoPitch()
            initialized = true
            lastMark = BlankMark.NO_PITCH
            last = BlankState(
                pitch = pitch,
                diameter = diameter,
                depth = depth,
                kind = BlankKind.NoPitch,
                copyKey = KEY_NO_PITCH,
                suggestion = SUGGEST_NO_PITCH,
                reason = "pitch zero",
            )
            return last
        }
        if (diameter == ZERO) {
            recorder.recordBadDiameter()
            initialized = true
            lastMark = BlankMark.BAD_DIAMETER
            last = BlankState(
                pitch = pitch,
                diameter = diameter,
                depth = depth,
                kind = BlankKind.BadDiameter,
                copyKey = KEY_BAD_DIAMETER,
                suggestion = SUGGEST_BAD_DIAMETER,
                reason = "diameter illegal",
            )
            return last
        }
        if (depth == ZERO) {
            recorder.recordNoDepth()
            initialized = true
            lastMark = BlankMark.NO_DEPTH
            last = BlankState(
                pitch = pitch,
                diameter = diameter,
                depth = depth,
                kind = BlankKind.NoDepth,
                copyKey = KEY_NO_DEPTH,
                suggestion = SUGGEST_NO_DEPTH,
                reason = "depth zero",
            )
            return last
        }
        initialized = true
        lastMark = BlankMark.OK
        last = BlankState(
            pitch = pitch,
            diameter = diameter,
            depth = depth,
            kind = BlankKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前空态只读快照；返回的是不可变数据副本，外部改不动宿主内的上一态。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态；按最近处置标记分流四态，界面只认枚举、不解析内部字段。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        lastMark == BlankMark.NO_PITCH -> BlankStage.Empty
        lastMark == BlankMark.BAD_DIAMETER -> BlankStage.Empty
        lastMark == BlankMark.NO_DEPTH -> BlankStage.Empty
        lastMark == BlankMark.INVALID -> BlankStage.Failed
        else -> BlankStage.Ready
    }

    /** 当前累计统计只读快照；复制一份计数对外，外部改不动内部累计账本。 */
    fun stats(): DotblankStats = recorder.snapshot()

    private fun fail(pitch: Int, diameter: Int, depth: Int, reason: String): BlankState {
        recorder.recordInvalid()
        initialized = true
        lastMark = BlankMark.INVALID
        last = BlankState(
            pitch = pitch,
            diameter = diameter,
            depth = depth,
            kind = BlankKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): BlankState {
        initialized = false
        lastMark = BlankMark.OK
        last = BlankState(0, 0, 0, BlankKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val KEY_NO_PITCH: String = "dotblank.no.pitch"
        const val KEY_BAD_DIAMETER: String = "dotblank.bad.diameter"
        const val KEY_NO_DEPTH: String = "dotblank.no.depth"
        const val SUGGEST_NO_PITCH: String = "点距为 0：补定点距后再生成点阵"
        const val SUGGEST_BAD_DIAMETER: String = "点径非法：补正点径后再压印"
        const val SUGGEST_NO_DEPTH: String = "压深为 0：补足压深后再判断凹陷"
    }
}
