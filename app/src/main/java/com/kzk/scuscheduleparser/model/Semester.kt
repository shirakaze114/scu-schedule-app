package com.kzk.scuscheduleparser.model

/**
 * 学期数据类
 */
data class Semester(
    val value: String,      // planCode 值，如 "2025-2026-2-1"
    val displayName: String // 显示名称，如 "2025-2026 学年春 (当前)"
) {
    override fun toString(): String {
        return displayName
    }
}
