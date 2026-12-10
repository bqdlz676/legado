package io.legado.app.core.a11yspeak.verbosity

/**
 * 详略编排待成文片段（不可变）。
 *
 * 为什么独立于 announce 层：本件只服务详略档位的角色过滤、规范序重排与上限截尾；
 * 角色口径用本包的 [VerboseRole]，与 announce 层的 SpeakRole / SpeakFragment 按 FQN 隔离，
 * 互不 import、不互相转写。
 *
 * @param role 片段角色，决定其在各档位画像中是否保留、以及重排归位次序。
 * @param text 原文切片，未做数字转写与标点口头化；空文本片段由上层口径决定是否跳过。
 */
data class VerboseFragment(
    val role: VerboseRole,
    val text: String,
)
