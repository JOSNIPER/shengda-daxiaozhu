package cc.ccwu.johan.daxiaozhu

import cc.ccwu.johan.daxiaozhu.data.CourseSlot
import cc.ccwu.johan.daxiaozhu.data.CxCourse
import cc.ccwu.johan.daxiaozhu.data.ScheduleUtils
import cc.ccwu.johan.daxiaozhu.net.ChaoxingClient
import cc.ccwu.johan.daxiaozhu.net.CryptoUtils
import cc.ccwu.johan.daxiaozhu.net.KingoClient
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class CoreParserAndCryptoTest {

    @Test
    fun parseKbtHtml_extractsProfileCoursesEvenOddWeeksAndSlots() {
        val sampleHtml = """
            <html><body>
              <table>
                <tr>
                  <td>学号：202601010001</td>
                  <td>姓名：测试同学</td>
                  <td>所在班级：2026级软件工程本科2班</td>
                  <td>课程门数：2</td>
                </tr>
              </table>
              <table id="mytable">
                <tr>
                  <td>节次</td><td>星期一</td><td>星期二</td><td>星期三</td>
                  <td>星期四</td><td>星期五</td><td>星期六</td><td>星期日</td>
                </tr>
                <tr>
                  <td rowspan="2">上午</td><td>一</td>
                  <td>
                    <div style="padding-bottom:5px;">
                      面向对象程序设计<br>
                      张老师<br>
                      1-4,6-16 双[1-2]<br>
                      资-305（计算机教室二十）
                    </div>
                  </td>
                  <td><div class="div_nokb"></div></td>
                  <td>
                    <div style="padding-bottom:5px;">
                      大学英语<br>
                      王老师<br>
                      1-8 单[3-4]<br>
                      外语楼 201
                    </div>
                  </td>
                  <td></td><td></td><td></td><td></td>
                </tr>
              </table>
            </body></html>
        """.trimIndent()

        val parsed = KingoClient.parseKbtHtml(sampleHtml, "fallback")
        assertEquals("测试同学", parsed.profile.name)
        assertEquals("202601010001", parsed.profile.studentId)
        assertEquals("2026级软件工程本科2班", parsed.profile.className)
        assertEquals("软件工程", parsed.profile.major)
        assertEquals(2026, parsed.profile.enrolledYear)

        assertEquals(2, parsed.courses.size)

        val oop = parsed.courses[0]
        assertEquals("面向对象程序设计", oop.name)
        assertEquals("张老师", oop.teacher)
        assertEquals("资-305（计算机教室二十）", oop.room)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), oop.weeks)
        assertEquals(listOf(CourseSlot(0, 0), CourseSlot(0, 1)), oop.slots)

        val eng = parsed.courses[1]
        assertEquals("大学英语", eng.name)
        assertEquals(listOf(1, 3, 5, 7), eng.weeks)
        assertEquals(listOf(CourseSlot(2, 2), CourseSlot(2, 3)), eng.slots)
        assertEquals(16, parsed.maxWeek)
        assertEquals(10, parsed.unitCount)
    }

    @Test
    fun parseGradesHtml_extractsTermCodeAndScores() {
        val sampleHtml = """
            <html><body><table>
              <tr><td colspan="12">学年学期：2025-2026学年第一学期</td></tr>
              <tr>
                <td>1</td><td>[01238111]专业认知</td><td>2.0</td><td>32</td>
                <td>必修</td><td>初修</td><td>考试</td><td>92</td>
                <td>2.0</td><td>4.2</td><td>8.4</td><td></td>
              </tr>
            </table></body></html>
        """.trimIndent()

        val grades = KingoClient.parseGradesHtml(sampleHtml)
        assertEquals(1, grades.size)
        val g = grades[0]
        assertEquals("2025-2026学年第一学期", g.term)
        assertEquals("01238111", g.code)
        assertEquals("专业认知", g.name)
        assertEquals("2.0", g.credit)
        assertEquals("初修", g.examType)
        assertEquals("92", g.score)
        assertEquals("4.2", g.gpa)
    }

    @Test
    fun parseDoubleJson_handlesNestedAndTopLevelEncodedStrings() {
        val nested = KingoClient.parseDoubleJson("""{"status":"200","result":"{\"xn\":\"2026\",\"xqM\":\"0\"}"}""")
        assertNotNull(nested)
        assertEquals("2026", nested!!.getJSONObject("result").getString("xn"))

        val topLevel = KingoClient.parseDoubleJson(""""{\"xn\":\"2026\",\"xqM\":\"1\"}"""")
        assertNotNull(topLevel)
        assertEquals("2026", topLevel!!.getString("xn"))
        assertEquals("1", topLevel.getString("xqM"))
    }

    @Test
    fun chaoxingParsers_handleJsonAndHtml() {
        val json = JSONObject(
            """
            {
              "channelList": [
                {
                  "cpi": "998877",
                  "content": {
                    "id": "12345",
                    "createdate": 1700000000000,
                    "course": { "data": [ { "id": "67890", "name": "高等数学" } ] }
                  }
                }
              ]
            }
            """.trimIndent()
        )
        val jsonCourses = ChaoxingClient.parseCoursesJson(json)
        assertEquals(1, jsonCourses.size)
        assertEquals("67890", jsonCourses[0].courseId)
        assertEquals("12345", jsonCourses[0].classId)
        assertEquals("998877", jsonCourses[0].cpi)
        assertEquals("高等数学", jsonCourses[0].title)

        val html = """<ul><li courseid="111" clazzid="222"><span class="course-name">离散数学</span></li></ul>"""
        val htmlCourses = ChaoxingClient.parseCoursesHtml(html)
        assertEquals(1, htmlCourses.size)
        assertEquals("111", htmlCourses[0].courseId)
        assertEquals("222", htmlCourses[0].classId)
        assertEquals("离散数学", htmlCourses[0].title)

        val workHtml = """
            <div class="bottomList"><ul>
              <li aria-label="第一次编程作业;未交" data="https://mooc1.chaoxing.com/mooc2/work/dowork?workId=1">
                <div class="right-content"><p class="overHidden2">第一次编程作业</p><p class="status">未交</p></div>
                <div class="time">剩余 5 小时</div>
              </li>
              <li aria-label="期中测验;已完成" data="/mooc2/work/view?workId=2">
                <div class="right-content"><p class="overHidden2">期中测验</p><p class="status">已完成</p></div>
              </li>
            </ul></div>
        """.trimIndent()
        val works = ChaoxingClient.parseWorksHtml(workHtml, "高等数学", "https://fallback")
        assertEquals(2, works.size)
        assertEquals("第一次编程作业", works[0].title)
        assertEquals("urgent", works[0].bucket)
        assertEquals("https://mooc1.chaoxing.com/mooc2/work/dowork?workId=1", works[0].url)
        assertEquals("done", works[1].bucket)
        assertEquals("https://mooc1.chaoxing.com/mooc2/work/view?workId=2", works[1].url)
    }

    @Test
    fun cryptoAndScheduleUtils_workDeterministically() {
        val enc = CryptoUtils.casRsaHex("test123456")
        assertTrue(enc.length >= 64)
        assertTrue(enc.all { it in '0'..'9' || it in 'a'..'f' })

        val mayFirst = Calendar.getInstance().apply { set(2026, Calendar.MAY, 1, 8, 0, 0) }
        val novFirst = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 1, 8, 0, 0) }
        assertEquals("14:40", ScheduleUtils.timesFor("auto", mayFirst)[4].first)
        assertEquals("14:10", ScheduleUtils.timesFor("auto", novFirst)[4].first)
        assertEquals("第1-2节", ScheduleUtils.periodsText(listOf(0, 1)))
    }
}
