package com.kzk.scuscheduleparser.provider

import android.content.ContentResolver
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import com.kzk.scuscheduleparser.model.Course
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * SCU 课程表日历提供程序
 * 使用 CalendarContract API 管理系统日历
 */
class ScUAutoCalendarProvider(private val context: Context) {
    
    companion object {
        /**
         * 日历显示名称
         */
        const val CALENDAR_DISPLAY_NAME = "本学期日历"
        
        /**
         * 日历名称（唯一标识）
         */
        const val CALENDAR_NAME = "scu_auto_calender"
        
        /**
         * 日历账户名称
         */
        const val CALENDAR_ACCOUNT_NAME = "scu_auto_calender@local"
        
        /**
         * 日历账户类型（本地日历）
         */
        const val CALENDAR_ACCOUNT_TYPE = CalendarContract.ACCOUNT_TYPE_LOCAL
        
        private const val EVENT_TIMEZONE = "Asia/Shanghai"
    }
    
    private val contentResolver: ContentResolver = context.contentResolver
    
    /**
     * 查找或创建 SCU 课程日历
     * @return 日历 ID，如果创建失败返回 null
     */
    fun findOrCreateCalendar(): Long? {
        // 先查找是否已存在
        val existingCalendarId = findCalendar()
        if (existingCalendarId != null) {
            return existingCalendarId
        }
        
        // 不存在则创建
        return createCalendar()
    }
    
    /**
     * 查找已存在的 SCU 课程日历
     * @return 日历 ID，如果不存在返回 null
     */
    fun findCalendar(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME
        )
        
        val selection = "${CalendarContract.Calendars.ACCOUNT_NAME} = ?"
        val selectionArgs = arrayOf(CALENDAR_ACCOUNT_NAME)
        
        return try {
            contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val calendarId = cursor.getLong(0)
                    calendarId
                } else {
                    null
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 创建 SCU 课程日历
     * @return 日历 ID，如果创建失败返回 null
     */
    private fun createCalendar(): Long? {
        val values = android.content.ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, CALENDAR_ACCOUNT_NAME)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CALENDAR_ACCOUNT_TYPE)
            put(CalendarContract.Calendars.NAME, CALENDAR_NAME)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CALENDAR_DISPLAY_NAME)
            put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF2196F3.toInt()) // 蓝色
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, CALENDAR_ACCOUNT_NAME)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
        }
        
        return try {
            val uri = CalendarContract.Calendars.CONTENT_URI.asSyncAdapter(
                CALENDAR_ACCOUNT_NAME,
                CALENDAR_ACCOUNT_TYPE
            )
            val resultUri = contentResolver.insert(uri, values)
            resultUri?.lastPathSegment?.toLongOrNull()
        } catch (e: SecurityException) {
            e.printStackTrace()
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 删除 SCU 课程日历
     * @return 是否删除成功
     */
    fun deleteCalendar(): Boolean {
        val calendarId = findCalendar() ?: return false
        
        return try {
            val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
                .appendPath(calendarId.toString())
                .build()
            contentResolver.delete(uri, null, null) > 0
        } catch (e: SecurityException) {
            e.printStackTrace()
            false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    /**
     * 清除日历中的所有事件
     * @param calendarId 日历 ID
     * @return 删除的事件数量
     */
    fun clearCalendarEvents(calendarId: Long): Int {
        return try {
            val uri = CalendarContract.Events.CONTENT_URI
            val selection = "${CalendarContract.Events.CALENDAR_ID} = ?"
            val selectionArgs = arrayOf(calendarId.toString())
            contentResolver.delete(uri, selection, selectionArgs)
        } catch (e: SecurityException) {
            e.printStackTrace()
            0
        } catch (e: Exception) {
            e.printStackTrace()
            0
        }
    }
    
    /**
     * 添加课程事件到日历
     * @param calendarId 日历 ID
     * @param course 课程对象
     * @param firstWeekMonday 第一周周一的日期
     * @return 事件 ID 列表
     */
    fun addCourseEvent(
        calendarId: Long,
        course: Course,
        firstWeekMonday: java.time.LocalDate
    ): List<Long> {
        val eventIds = mutableListOf<Long>()
        
        // 根据课程校区判断是否为江安
        val isJiangAn = course.location.campus == "江安"
        Log.d("ScUAutoCalendarProvider", "course ${course.location.campus} is JA=${isJiangAn}")

        // 为每个上课周创建一个事件
        for (week in course.weeks) {
            val eventId = addSingleCourseEvent(calendarId, course, week, firstWeekMonday, isJiangAn)
            if (eventId != null) {
                eventIds.add(eventId)
            }
        }

        return eventIds
    }

    /**
     * 添加单个课程事件（某一周）
     */
    private fun addSingleCourseEvent(
        calendarId: Long,
        course: Course,
        week: Int,
        firstWeekMonday: java.time.LocalDate,
        isJiangAn: Boolean
    ): Long? {
        // 计算课程日期
        val courseDate = course.getDateOfWeek(week, firstWeekMonday)
        
        // 获取课程时间段
        val (startTime, endTime) = course.getSectionPeriod(isJiangAn)
        
        // 转换为 ZonedDateTime
        val zoneId = ZoneId.of(EVENT_TIMEZONE)
        val startDateTime = ZonedDateTime.of(
            courseDate.year, courseDate.monthValue, courseDate.dayOfMonth,
            startTime.hour, startTime.minute, startTime.second, 0,
            zoneId
        )
        val endDateTime = ZonedDateTime.of(
            courseDate.year, courseDate.monthValue, courseDate.dayOfMonth,
            endTime.hour, endTime.minute, endTime.second, 0,
            zoneId
        )
        
        // 转换为毫秒时间戳
        val startMillis = startDateTime.toInstant().toEpochMilli()
        val endMillis = endDateTime.toInstant().toEpochMilli()
        
        // 构建事件描述
        val weekProgress = course.weeks.indexOf(week) + 1
        val extraDesc = "本周是第 $week 周 | 课程进度 $weekProgress/${course.weeks.size} 节"
        val description = buildString {
            appendLine(extraDesc)
            appendLine(course.getDisplayDescription())
        }
        
        // 创建事件
        val values = android.content.ContentValues().apply {
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.TITLE, course.name)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.EVENT_LOCATION, course.location.toString())
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.EVENT_TIMEZONE, EVENT_TIMEZONE)
            put(CalendarContract.Events.DURATION, "PT${(endMillis - startMillis) / 1000}S")
            put(CalendarContract.Events.HAS_ALARM, 1)
            put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
            put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CONFIRMED)
        }
        
        return try {
            val uri = CalendarContract.Events.CONTENT_URI.asSyncAdapter(
                CALENDAR_ACCOUNT_NAME,
                CALENDAR_ACCOUNT_TYPE
            )
            val resultUri = contentResolver.insert(uri, values)
            resultUri?.lastPathSegment?.toLongOrNull()
        } catch (e: SecurityException) {
            e.printStackTrace()
            null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 批量添加课程到日历
     * @param calendarId 日历 ID
     * @param courses 课程列表
     * @param firstWeekMonday 第一周周一的日期
     * @return 添加成功的事件 ID 列表
     */
    fun addCoursesToCalendar(
        calendarId: Long,
        courses: List<Course>,
        firstWeekMonday: java.time.LocalDate
    ): List<Long> {
        // 先清除日历中的所有事件
        clearCalendarEvents(calendarId)

        val allEventIds = mutableListOf<Long>()

        // 添加所有课程
        for (course in courses) {
            val eventIds = addCourseEvent(calendarId, course, firstWeekMonday)
            allEventIds.addAll(eventIds)
        }

        return allEventIds
    }
}

/**
 * 将 URI 转换为同步适配器 URI
 */
private fun android.net.Uri.asSyncAdapter(account: String, accountType: String): android.net.Uri {
    return buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, account)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, accountType)
        .build()
}
