package io.legado.app.core.world

/**
 * 地表 / 水面状态的同源推导结果（MAP-STATE-01 断言：冰面渲染与通行判定同源）。
 *
 * 为什么必须单结果对象：渲染侧要材质键、通行侧要可通行布尔，历史上最容易各写一套
 * 判定（渲染画成冰面、规则还按水面挡人）。本件把「是否结冰」「渲染材质键」「通行布尔」
 * 收进同一个 [SurfaceState]，由唯一推导函数 [derive] 产出；两类消费者都只从这个结果
 * 对象取数，不允许各自再判一次季节 / 天气。
 *
 * 不可变：字段全 `val`；推导纯函数，不读时钟、不持可变状态。
 */
data class SurfaceState(
    /** 地表类别：陆地 / 未结冰水面 / 已结冰水面。 */
    val kind: Kind,
    /** 水面是否已结冰；陆地恒为 false。 */
    val frozen: Boolean,
    /** 渲染材质键：冰面键 / 开放水面键 / 地表预设材质键。 */
    val renderMaterialKey: String,
    /** 通行布尔：陆地与冰面可通行；开放水面不可通行。 */
    val passable: Boolean,
) {
    /** 地表类别枚举。 */
    enum class Kind {
        /** 陆地：走季节预设地表材质，恒可通行。 */
        LAND,

        /** 开放水面：未结冰，不可通行。 */
        WATER,

        /** 已结冰水面：可通行，贴冰面材质。 */
        FROZEN_WATER,
    }

    companion object {
        /** 冰面材质键：结冰水面渲染与通行同源引用同一键。 */
        const val MATERIAL_ICE: String = "water_ice"

        /** 开放水面材质键：未结冰水面的渲染键。 */
        const val MATERIAL_WATER: String = "water_open"

        /**
         * 唯一推导函数：渲染材质键与通行布尔只能从这一个结果对象取。
         *
         * 结冰口径（MAP-STATE-01 / MAP-SEASON-01 同源断言）：冬季 或 降雪天气时，
         * 水面结冰；其余季节与天气下水面保持开放。陆地不参与结冰判定。
         *
         * @param snapshot 单一世界状态快照；四类消费者共持的同一份。
         * @param kind 待判定地表类别，默认水面（渲染取全局水面材质时用）。
         * @param preset 季节预设；缺省取快照自带预设，便于测试注入兜底预设。
         */
        fun derive(
            snapshot: WorldSnapshot,
            kind: Kind = Kind.WATER,
            preset: SeasonPreset = snapshot.preset,
        ): SurfaceState {
            if (kind == Kind.LAND) {
                return SurfaceState(
                    kind = Kind.LAND,
                    frozen = false,
                    renderMaterialKey = preset.surfaceMaterial,
                    passable = true,
                )
            }

            val frozen = snapshot.season == Season.WINTER || snapshot.weather == Weather.SNOW
            return if (frozen) {
                SurfaceState(
                    kind = Kind.FROZEN_WATER,
                    frozen = true,
                    renderMaterialKey = MATERIAL_ICE,
                    passable = true,
                )
            } else {
                SurfaceState(
                    kind = Kind.WATER,
                    frozen = false,
                    renderMaterialKey = MATERIAL_WATER,
                    passable = false,
                )
            }
        }
    }
}
