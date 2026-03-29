package com.kzk.scuscheduleparser.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * 课程数据类
 * 基于 schedule-parser 项目的 course.py 和 course_data.json 结构
 */
data class Course(
    val courseId: String,                    // 课程号_课序号
    val name: String,                        // 课程名称
    val englishName: String,                 // 英文名称
    val teacher: String,                     // 教师
    val credit: Double,                      // 学分
    val coursePropertiesName: String,        // 课程属性
    val courseCategoryName: String?,         // 课程类别
    val selectCourseStatusName: String,      // 选课状态
    val location: Location,                  // 上课地点
    val weeks: List<Int>,                    // 上课周数列表
    val weekday: Int,                        // 上课星期 (1-7)
    val sections: List<Int>,                 // 上课节数
    val restrictedCondition: String?,        // 选课限制
    val weekDescription: String,             // 周数描述 (如 "1-16 周")
    val classWeek: String,                   // 二进制周数表示
    val description: String                  // 完整描述
) {
    /**
     * 上课地点
     */
    data class Location(
        val campus: String,                  // 校区
        val building: String,                // 教学楼
        val classroom: String                // 教室
    ) {
        override fun toString(): String {
            return "$campus / $building / $classroom"
        }
    }

    /**
     * 获取课程描述（用于显示）
     */
    fun getDisplayDescription(): String {
        return buildString {
            appendLine("课程号_课序号：$courseId")
            appendLine("课程名称：$name")
            appendLine("英文名称：$englishName")
            appendLine("教师：$teacher")
            appendLine("学分：$credit")
            appendLine("课程属性：$coursePropertiesName")
            if (courseCategoryName != null) {
                appendLine("课程类别：$courseCategoryName")
            }
            appendLine("选课状态：$selectCourseStatusName")
            appendLine("上课地点：$location")
            appendLine("上课周数：$weekDescription")
            appendLine("上课星期：星期${getWeekdayChinese()}")
            appendLine("上课节数：${sections.joinToString(", ")}")
            if (restrictedCondition != null && restrictedCondition.isNotBlank()) {
                appendLine("选课限制：$restrictedCondition")
            }
        }
    }

    /**
     * 将星期数字转换为中文
     */
    private fun getWeekdayChinese(): String {
        return when (weekday) {
            1 -> "一"
            2 -> "二"
            3 -> "三"
            4 -> "四"
            5 -> "五"
            6 -> "六"
            7 -> "日"
            else -> "未知"
        }
    }

    /**
     * 获取某周的具体日期
     */
    fun getDateOfWeek(week: Int, firstWeekMonday: LocalDate): LocalDate {
        val targetWeek = firstWeekMonday.plusWeeks((week - 1).toLong())
        return targetWeek.plusDays((weekday - 1).toLong())
    }

    /**
     * 获取课程节次对应的时间段
     * @param isJiangAn 是否为江安校区
     * @return Pair(开始时间，结束时间)
     */
    fun getSectionPeriod(isJiangAn: Boolean): Pair<LocalTime, LocalTime> {
        val timeTable = if (isJiangAn) {
            TIME_TABLE_JIANGAN
        } else {
            TIME_TABLE_HUAXI
        }

        val startSection = sections.first()
        val endSection = sections.last()

        val startTime = timeTable[startSection]?.first ?: LocalTime.MIDNIGHT
        val endTime = timeTable[endSection]?.second ?: LocalTime.MIDNIGHT

        return Pair(startTime, endTime)
    }

    companion object {
        /**
         * 江安校区作息时间表
         * 格式：节次 -> Pair(开始时间，结束时间)
         */
        private val TIME_TABLE_JIANGAN = mapOf(
            1 to Pair(LocalTime.of(8, 15), LocalTime.of(9, 0)),
            2 to Pair(LocalTime.of(9, 10), LocalTime.of(9, 55)),
            3 to Pair(LocalTime.of(10, 15), LocalTime.of(11, 0)),
            4 to Pair(LocalTime.of(11, 10), LocalTime.of(11, 55)),
            5 to Pair(LocalTime.of(13, 50), LocalTime.of(14, 35)),
            6 to Pair(LocalTime.of(14, 45), LocalTime.of(15, 30)),
            7 to Pair(LocalTime.of(15, 40), LocalTime.of(16, 25)),
            8 to Pair(LocalTime.of(16, 45), LocalTime.of(17, 30)),
            9 to Pair(LocalTime.of(17, 40), LocalTime.of(18, 25)),
            10 to Pair(LocalTime.of(19, 20), LocalTime.of(20, 5)),
            11 to Pair(LocalTime.of(20, 15), LocalTime.of(21, 0)),
            12 to Pair(LocalTime.of(21, 10), LocalTime.of(21, 55))
        )

        /**
         * 华西校区作息时间表
         * 格式：节次 -> Pair(开始时间，结束时间)
         */
        private val TIME_TABLE_HUAXI = mapOf(
            1 to Pair(LocalTime.of(8, 0), LocalTime.of(8, 45)),
            2 to Pair(LocalTime.of(8, 55), LocalTime.of(9, 40)),
            3 to Pair(LocalTime.of(10, 0), LocalTime.of(10, 45)),
            4 to Pair(LocalTime.of(10, 55), LocalTime.of(11, 40)),
            5 to Pair(LocalTime.of(14, 0), LocalTime.of(14, 45)),
            6 to Pair(LocalTime.of(14, 55), LocalTime.of(15, 40)),
            7 to Pair(LocalTime.of(15, 50), LocalTime.of(16, 35)),
            8 to Pair(LocalTime.of(16, 55), LocalTime.of(17, 40)),
            9 to Pair(LocalTime.of(17, 50), LocalTime.of(18, 35)),
            10 to Pair(LocalTime.of(19, 30), LocalTime.of(20, 15)),
            11 to Pair(LocalTime.of(20, 25), LocalTime.of(21, 10)),
            12 to Pair(LocalTime.of(21, 20), LocalTime.of(22, 5))
        )
    }
}

/**
 * 课程原始数据类（用于解析 JSON）
 */
data class CourseData(
    val id: CourseId,
    val courseName: String,
    val englishCourseName: String,
    val attendClassTeacher: String,
    val unit: Double,
    val coursePropertiesName: String,
    val courseCategoryName: String?,
    val selectCourseStatusName: String,
    val restrictedCondition: String?,
    val timeAndPlaceList: List<TimeAndPlace>
) {
    data class CourseId(
        val coureNumber: String,
        val coureSequenceNumber: String
    )

    data class TimeAndPlace(
        val coureNumber: String,
        val coureSequenceNumber: String,
        val coureName: String,
        val campusName: String,
        val teachingBuildingName: String,
        val classroomName: String,
        val classWeek: String,           // 二进制周数
        val classDay: Int,               // 星期
        val classSessions: Int,          // 起始节次
        val continuingSession: Int,      // 连续节数
        val weekDescription: String      // 周数描述
    )
}

/**
 * 将 CourseData 转换为 Course
 */
fun CourseData.toCourse(): Course {
    val timeAndPlace = timeAndPlaceList.first()

    // 解析二进制周数
    val weeks = mutableListOf<Int>()
    for (i in timeAndPlace.classWeek.indices) {
        if (timeAndPlace.classWeek[i] == '1') {
            weeks.add(i + 1)
        }
    }

    // 解析节次
    val sections = mutableListOf<Int>()
    for (i in 0 until timeAndPlace.continuingSession) {
        sections.add(timeAndPlace.classSessions + i)
    }

    // 构建课程 ID
    val courseId = "${timeAndPlace.coureNumber}_${timeAndPlace.coureSequenceNumber}"

    // 构建地点
    val location = Course.Location(
        campus = timeAndPlace.campusName,
        building = timeAndPlace.teachingBuildingName,
        classroom = timeAndPlace.classroomName
    )

    // 构建描述
    val description = buildString {
        appendLine("课程号_课序号：$courseId")
        appendLine("课程名称：$courseName")
        appendLine("英文名称：$englishCourseName")
        appendLine("教师：$attendClassTeacher")
        appendLine("学分：$unit")
        appendLine("课程属性：$coursePropertiesName")
        if (courseCategoryName != null) {
            appendLine("课程类别：$courseCategoryName")
        }
        appendLine("选课状态：$selectCourseStatusName")
        appendLine("上课地点：$location")
        appendLine("上课周数：${timeAndPlace.weekDescription}")
        appendLine("上课星期：星期${getWeekdayChinese(timeAndPlace.classDay)}")
        appendLine("上课节数：${sections.joinToString(", ")}")
        if (restrictedCondition != null && restrictedCondition.isNotBlank()) {
            appendLine("选课限制：$restrictedCondition")
        }
    }

    return Course(
        courseId = courseId,
        name = timeAndPlace.coureName,
        englishName = englishCourseName,
        teacher = attendClassTeacher,
        credit = unit,
        coursePropertiesName = coursePropertiesName,
        courseCategoryName = courseCategoryName,
        selectCourseStatusName = selectCourseStatusName,
        location = location,
        weeks = weeks,
        weekday = timeAndPlace.classDay,
        sections = sections,
        restrictedCondition = restrictedCondition,
        weekDescription = timeAndPlace.weekDescription,
        classWeek = timeAndPlace.classWeek,
        description = description
    )
}

private fun getWeekdayChinese(weekday: Int): String {
    return when (weekday) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> "未知"
    }
}
