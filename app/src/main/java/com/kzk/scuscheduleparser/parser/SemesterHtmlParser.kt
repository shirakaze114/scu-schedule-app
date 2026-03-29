package com.kzk.scuscheduleparser.parser

import com.kzk.scuscheduleparser.model.Semester
import java.util.regex.Pattern

/**
 * 学期 HTML 解析器
 * 从教务系统 HTML 中解析学期选项
 */
object SemesterHtmlParser {

    /**
     * 从 HTML 中解析学期列表
     * @param html 包含 <select name="planCode"> 的 HTML 内容
     * @return 学期列表
     */
    fun parse(html: String): List<Semester> {
        val semesters = mutableListOf<Semester>()

        // 匹配 <option> 标签及其内容
        // 使用非贪婪匹配，处理 option 内可能包含 HTML 标签的情况
        val optionPattern = Pattern.compile(
            "<option\\s+([^>]*?)>(.*?)</option>",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )

        val matcher = optionPattern.matcher(html)

        while (matcher.find()) {
            val attributes = matcher.group(1) ?: continue
            val innerHtml = matcher.group(2) ?: continue

            // 从 inner HTML 中提取纯文本（移除所有 HTML 标签）
            val textPattern = Pattern.compile("<[^>]+>")
            val textMatcher = textPattern.matcher(innerHtml)
            val displayName = textMatcher.replaceAll("").trim()

            // 跳过空名称
            if (displayName.isEmpty()) {
                continue
            }

            // 从属性中提取 value
            val valuePattern = Pattern.compile("value=[\"']([^\"']+)[\"']")
            val valueMatcher = valuePattern.matcher(attributes)

            if (valueMatcher.find()) {
                val value = valueMatcher.group(1) ?: continue

                // 清理显示名称，移除多余的空白字符
                val cleanDisplayName = displayName
                    .replace(Regex("\\s+"), " ")
                    .trim()

                semesters.add(Semester(value, cleanDisplayName))
            }
        }

        return semesters
    }
}
