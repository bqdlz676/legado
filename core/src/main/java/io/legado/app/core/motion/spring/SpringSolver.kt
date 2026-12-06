package io.legado.app.core.motion.spring

/**
 * 弹簧单帧状态：相对平衡点的位移 [x] 与速度 [v]，纯数值快照，不含渲染与帧循环。
 *
 * @property x 相对平衡点位移（归一或 px，由上层坐标系约定）。
 * @property v 当前速度（与位移同单位 / 秒）。
 */
data class SpringState(val x: Double, val v: Double)

/**
 * 固定步长弹簧积分器：半隐式欧拉，步长 dt 由调用方逐帧传入，禁读系统钟。
 *
 * 〔为什么需要本件〕回弹手感必须与帧率解耦：同一物理过程在 60fps 与 120fps 下轨迹一致，
 * 因此积分只认传入的 dt（秒），不碰墙钟。半隐式欧拉先更新速度、再用新速度更新位移，
 * 比显式欧拉更不易发散。
 *
 * 〔方程〕a = -(k·x + c·v)/m；v += a·dt；x += v·dt。
 *
 * 〔边界〕dt 非有限或 ≤0 视为坏帧，原样返回状态不推进；spec 非法时回落 [SpringSpec.DEFAULT]，
 * 保证坏参数下链路仍能跑、不抛异常。
 *
 * 〔分工边界〕本件只做单步数值解算；不记录静止、不选预设、不驱动动画。既有对照：
 * `core/host/springmotion` 的宿主积分迁移持事件状态机；本件是无状态纯函数。
 */
object SpringSolver {

    /**
     * 推进一帧。
     *
     * @param state 上一帧位移与速度
     * @param spec 弹簧规格；非法时回落默认规格
     * @param dt 步长（秒）；≤0 或非有限时不推进
     * @return 新位移与速度
     */
    fun step(state: SpringState, spec: SpringSpec, dt: Double): SpringState {
        val s = if (spec.valid) spec else SpringSpec.DEFAULT
        if (!dt.isFinite() || dt <= 0.0) return state

        val accel = -(s.stiffness * state.x + s.damping * state.v) / s.mass
        val nextV = state.v + accel * dt
        val nextX = state.x + nextV * dt
        return SpringState(nextX, nextV)
    }
}
