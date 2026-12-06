package io.legado.app.ui2.skin.model

/**
 * 皮肤 id 是稳定字符串，改名等于换皮肤，禁止复用旧 id。
 *
 * 用 [JvmInline] 包一层避免裸 String 在调用点被随意拼接；
 * 序列化与持久化时取 [value]，不要把 id 当展示名。
 */
@JvmInline
value class SkinId(val value: String)
