package io.legado.app.core.skindeepen.ramp

/**
 * 派生后的一条语义色 token：名字唯一（首见去重后），色值为 ARGB 整数。
 *
 * 〔为什么色值走 Long 整数〕core 纯 JVM 层不引 android.graphics.Color / Compose Color，
 * 0xAARRGGBB 在单测、序列化、跨层传递之间只走整数，避免平台类型泄漏到内核。
 *
 * @param token 语义名，如 `text-dim`；去重后同表内不重复
 * @param argb 0xAARRGGBB，四通道均已钳进 0..255
 * @param level 来源步长序号，回源对照 [LightStep.level]
 * @param role 来源角色名，回源对照规格对应下标
 */
data class RampToken(
    val token: String,
    val argb: Long,
    val level: Int,
    val role: String,
)

/**
 * 一张色阶 token 表：派生结果只读快照，附带去重与剔除留痕。
 *
 * @param baseArgb 规格基色，掩码后回传，便于上层核对未被派生件改动
 * @param tokens 存活 token 序列，次序按步长稳定排序，确定性可复现
 * @param duplicates 被去重淘汰的重名 token（首见保留，后续同名进本清单）
 * @param droppedRoles 角色名折叠后为空白、未占位的步长标签清单
 */
data class RampPalette(
    val baseArgb: Long,
    val tokens: List<RampToken>,
    val duplicates: List<String>,
    val droppedRoles: List<String>,
)

/**
 * 派生留痕：计数可回源，空列表 / 0 表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 ramp / texture / audit 三包内各自声明，
 * 靠 FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    val derivedCount: Int,
    val duplicateCount: Int,
    val droppedRoleCount: Int,
)
