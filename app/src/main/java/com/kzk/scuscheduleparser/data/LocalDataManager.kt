package com.kzk.scuscheduleparser.data

import android.content.Context
import android.content.SharedPreferences
import com.kzk.scuscheduleparser.model.Semester
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 本地数据管理器
 * 负责持久化存储 Cookie 和用户设置
 */
class LocalDataManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    companion object {
        private const val PREFS_NAME = "scu_schedule_prefs"

        private const val KEY_COOKIES = "cookies"
        private const val KEY_LOGIN_TIME = "login_time"
        private const val KEY_FIRST_WEEK_MONDAY = "first_week_monday"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_PLAN_CODE = "plan_code"
        private const val KEY_SEMESTER_LIST = "semester_list"
        private const val KEY_SELECTED_SEMESTER_VALUE = "selected_semester_value"
        private const val KEY_SELECTED_SEMESTER_NAME = "selected_semester_name"
    }
    
    /**
     * 保存 Cookie
     */
    fun saveCookies(cookies: String) {
        prefs.edit().apply {
            putString(KEY_COOKIES, cookies)
            putLong(KEY_LOGIN_TIME, System.currentTimeMillis())
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }
    
    /**
     * 获取保存的 Cookie
     */
    fun getCookies(): String? {
        return prefs.getString(KEY_COOKIES, null)
    }
    
    /**
     * 获取登录时间
     */
    fun getLoginTime(): Long? {
        return prefs.getLong(KEY_LOGIN_TIME, 0).takeIf { it > 0 }
    }
    
    /**
     * 检查是否已登录
     */
    fun isLoggedIn(): Boolean {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }
    
    /**
     * 保存第一周周一的日期
     */
    fun saveFirstWeekMonday(date: LocalDate) {
        prefs.edit().apply {
            putString(KEY_FIRST_WEEK_MONDAY, date.format(DateTimeFormatter.ISO_LOCAL_DATE))
            apply()
        }
    }
    
    /**
     * 获取第一周周一的日期
     */
    fun getFirstWeekMonday(): LocalDate? {
        return prefs.getString(KEY_FIRST_WEEK_MONDAY, null)
            ?.let { LocalDate.parse(it, DateTimeFormatter.ISO_LOCAL_DATE) }
    }
    
    /**
     * 保存培养方案代码
     */
    fun savePlanCode(planCode: String) {
        prefs.edit().apply {
            putString(KEY_PLAN_CODE, planCode)
            apply()
        }
    }

    /**
     * 获取培养方案代码
     */
    fun getPlanCode(): String? {
        return prefs.getString(KEY_PLAN_CODE, "").takeIf { it?.isNotEmpty() == true }
    }

    /**
     * 保存学期列表
     */
    fun saveSemesterList(semesters: List<Semester>) {
        val semesterJson = semesters.joinToString("|||") { "${it.value}::${it.displayName}" }
        prefs.edit().apply {
            putString(KEY_SEMESTER_LIST, semesterJson)
            apply()
        }
    }

    /**
     * 获取学期列表
     */
    fun getSemesterList(): List<Semester> {
        val semesterJson = prefs.getString(KEY_SEMESTER_LIST, null) ?: return emptyList()
        return semesterJson.split("|||").mapNotNull { item ->
            val parts = item.split("::")
            if (parts.size == 2) {
                Semester(parts[0], parts[1])
            } else {
                null
            }
        }
    }

    /**
     * 保存选中的学期
     */
    fun saveSelectedSemester(semester: Semester) {
        prefs.edit().apply {
            putString(KEY_SELECTED_SEMESTER_VALUE, semester.value)
            putString(KEY_SELECTED_SEMESTER_NAME, semester.displayName)
            // 同步保存 planCode
            putString(KEY_PLAN_CODE, semester.value)
            apply()
        }
    }

    /**
     * 获取选中的学期
     */
    fun getSelectedSemester(): Semester? {
        val value = prefs.getString(KEY_SELECTED_SEMESTER_VALUE, null) ?: return null
        val name = prefs.getString(KEY_SELECTED_SEMESTER_NAME, null) ?: return null
        return Semester(value, name)
    }

    /**
     * 清除登录状态
     */
    fun clearLoginStatus() {
        prefs.edit().apply {
            remove(KEY_COOKIES)
            remove(KEY_LOGIN_TIME)
            remove(KEY_IS_LOGGED_IN)
            apply()
        }
    }
    
    /**
     * 清除所有数据
     */
    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
