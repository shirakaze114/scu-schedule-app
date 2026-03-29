package com.kzk.scuscheduleparser.parser

import com.kzk.scuscheduleparser.model.Course
import com.kzk.scuscheduleparser.model.CourseData
import com.kzk.scuscheduleparser.model.toCourse
import org.json.JSONObject

/**
 * 课程表 JSON 解析器
 */
object CourseJsonParser {
    
    /**
     * 解析课程表 JSON 数据
     * @param jsonStr 课程表 JSON 字符串
     * @return 课程列表
     */
    fun parse(jsonStr: String): List<Course> {
        val courses = mutableListOf<Course>()
        val jsonObject = JSONObject(jsonStr)
        
        // 获取选课信息数组
        val xkxx = jsonObject.getJSONArray("xkxx")
        
        // 遍历所有选课记录
        for (i in 0 until xkxx.length()) {
            val xkItem = xkxx.getJSONObject(i)
            
            // 获取该记录中的所有课程
            val courseKeys = xkItem.keys()
            while (courseKeys.hasNext()) {
                val courseKey = courseKeys.next()
                val courseObj = xkItem.getJSONObject(courseKey)
                
                // 解析课程数据
                val courseData = parseCourseData(courseObj)
                
                // 处理多个 timeAndPlaceList 的情况
                if (courseData.timeAndPlaceList.size > 1) {
                    // 多个上课时间地点，拆分成多个课程
                    for (timeAndPlace in courseData.timeAndPlaceList) {
                        val singleCourseData = courseData.copy(timeAndPlaceList = listOf(timeAndPlace))
                        courses.add(singleCourseData.toCourse())
                    }
                } else if (courseData.timeAndPlaceList.isNotEmpty()) {
                    // 单个上课时间地点
                    courses.add(courseData.toCourse())
                }
            }
        }
        
        return courses
    }
    
    /**
     * 解析单个课程数据
     */
    private fun parseCourseData(courseObj: JSONObject): CourseData {
        // 解析 id 对象
        val idObj = courseObj.getJSONObject("id")
        val courseId = CourseData.CourseId(
            coureNumber = idObj.getString("coureNumber"),
            coureSequenceNumber = idObj.getString("coureSequenceNumber")
        )
        
        // 解析 timeAndPlaceList
        val timeAndPlaceList = mutableListOf<CourseData.TimeAndPlace>()
        val taplArray = courseObj.getJSONArray("timeAndPlaceList")
        for (i in 0 until taplArray.length()) {
            val taplObj = taplArray.getJSONObject(i)
            timeAndPlaceList.add(
                CourseData.TimeAndPlace(
                    coureNumber = taplObj.getString("coureNumber"),
                    coureSequenceNumber = taplObj.getString("coureSequenceNumber"),
                    coureName = taplObj.getString("coureName"),
                    campusName = taplObj.getString("campusName"),
                    teachingBuildingName = taplObj.getString("teachingBuildingName"),
                    classroomName = taplObj.getString("classroomName"),
                    classWeek = taplObj.getString("classWeek"),
                    classDay = taplObj.getInt("classDay"),
                    classSessions = taplObj.getInt("classSessions"),
                    continuingSession = taplObj.getInt("continuingSession"),
                    weekDescription = taplObj.getString("weekDescription")
                )
            )
        }
        
        return CourseData(
            id = courseId,
            courseName = courseObj.getString("courseName"),
            englishCourseName = courseObj.getString("englishCourseName"),
            attendClassTeacher = courseObj.getString("attendClassTeacher"),
            unit = courseObj.getDouble("unit"),
            coursePropertiesName = courseObj.getString("coursePropertiesName"),
            courseCategoryName = if (courseObj.has("courseCategoryName") && 
                !courseObj.isNull("courseCategoryName")) {
                courseObj.getString("courseCategoryName").takeIf { it.isNotBlank() }
            } else {
                null
            },
            selectCourseStatusName = courseObj.getString("selectCourseStatusName"),
            restrictedCondition = if (courseObj.has("restrictedCondition") && 
                !courseObj.isNull("restrictedCondition")) {
                courseObj.getString("restrictedCondition").takeIf { it.isNotBlank() }
            } else {
                null
            },
            timeAndPlaceList = timeAndPlaceList
        )
    }
}
