package io.legado.app.ui.book.read.ink

import android.content.Context
import android.provider.Settings
import io.legado.app.help.candlelight.CandlelightAmbience
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.help.candlelight.CandlelightTuning
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.putPrefString

/**
 * 烛光观感的偏好落点（读写都在这一件里，键只有 [D20PrefKeys] 一处定义）。
 *
 * 为什么单独一件、而不是塞进控制器：控制器是共享热点（广播明令禁改），而"读写三个数"
 * 这件事不需要控制器的任何东西 —— 它只要一个 Context。放在这里，D3「跨重启保留」
 * 才能在不碰 `InkReadController.kt` 的前提下闭合。
 *
 * 口径（与 `接线-持久化.md` 一致）：
 *  - 三参数存 `inkD20.candlelightParams`，值是 `CandlelightTuning.encode` 的千分整数裸串；
 *  - 环境光档存 `inkD20.candlelightAmbience`（`FIXED` / `ADAPTIVE`）；
 *  - **环境亮度不存**——它是环境量，每次进阅读页现读系统亮度（[screenBrightness]）。
 *
 * 兜底：键缺失 / 写坏（如 `"abc"`）→ `decode` 返回 null → 回落 [CandlelightTuning.DEFAULT]
 * （= 旧渲染层写死的常量，未接线时观感不跳变）。全程空安全回落，不 try-catch、不吞异常。
 */
internal object CandlelightStore {

    /**
     * 类型安全读（第 10 波 D74，闭合未闭合 #14）。
     *
     * 为什么不能直接 `getPrefString`：它转发到 `SharedPreferences.getString`，若同键在历史版本
     * 或别的模块里被写成 Int / Boolean / Set，系统会抛 `ClassCastException`，而本线铁律禁止
     * 兜底捕获（本仓 G8 禁写项）—— 所以不"接异常"，而是**先看真实类型**：`all` 快照里拿到的是
     * 键的实际对象，`is String` 命中才当串用，否则按"没存过"处理（回落缺省，不是静默篡改）。
     *
     * 代价：`all` 会复制一次偏好快照；本件读取点只在"进阅读页一次"与"首帧一次"，不在翻页热路径。
     */
    fun readPrefString(context: Context, key: String): String? =
        when (val raw = context.defaultSharedPreferences.all[key]) {
            is String -> raw
            else -> null
        }

    /** 读三参数；没存过 / 认不出 / 类型不符回落缺省档。 */
    fun readParams(context: Context): CandlelightParams =
        CandlelightTuning.decode(readPrefString(context, D20PrefKeys.CANDLELIGHT_PARAMS))
            ?: CandlelightTuning.DEFAULT

    /** 写三参数；同一组数重复写由调用方（状态层同值不落盘）拦住。 */
    fun writeParams(context: Context, params: CandlelightParams) {
        context.putPrefString(D20PrefKeys.CANDLELIGHT_PARAMS, CandlelightTuning.encode(params))
    }

    /** 读环境光档；没存过 / 认不出回落 [CandlelightAmbience.FIXED]（不擅自开自适应）。 */
    fun readAmbience(context: Context): CandlelightAmbience {
        val raw = readPrefString(context, D20PrefKeys.CANDLELIGHT_AMBIENCE)?.trim()
        return CandlelightAmbience.values().firstOrNull { it.name == raw } ?: CandlelightAmbience.FIXED
    }

    /** 写环境光档。 */
    fun writeAmbience(context: Context, ambience: CandlelightAmbience) {
        context.putPrefString(D20PrefKeys.CANDLELIGHT_AMBIENCE, ambience.name)
    }

    /**
     * 系统亮度归一 0..1（供自适应档用）。
     *
     * 取 `Settings.System.SCREEN_BRIGHTNESS`（0..255，缺省 128）：它反映用户手动亮度；
     * 自动亮度开启时该值仍是系统当前生效亮度，所以不需要额外判自动开关。
     * 非真实设备（亮度读不到）落到缺省 128 → 0.502，行为中性。
     */
    fun screenBrightness(context: Context): Float {
        val raw = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            SCREEN_BRIGHTNESS_FALLBACK,
        )
        return (raw.coerceIn(0, SCREEN_BRIGHTNESS_MAX) / SCREEN_BRIGHTNESS_MAX.toFloat())
    }

    private const val SCREEN_BRIGHTNESS_MAX = 255

    private const val SCREEN_BRIGHTNESS_FALLBACK = 128
}
