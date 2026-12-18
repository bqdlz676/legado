package io.legado.app.core.theme.v3

/**
 * FEED-THEME-01 单一主题与动效层内核（落文3.0 总规格 v3 §6.0，P0-B）。
 *
 * 纯 JVM 枚举层：零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import（core 纯净闸机械判红）。
 *
 * 〔口径〕[ThemeMode] 三态：LIGHT/DARK 是最终明暗终态；SYSTEM 是「跟随系统」选择项，
 * 不是终态——解析层 [ThemePriorityResolver] 把 SYSTEM 落到系统当前明暗上，不允许把
 * SYSTEM 直接当作渲染主题。
 */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** 最终主题生效来源：用于日志归因与排查「当前为什么是这个主题」。 */
enum class ThemeSource { MANUAL, SCHEDULED, SYSTEM }
