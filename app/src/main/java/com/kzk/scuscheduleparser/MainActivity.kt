package com.kzk.scuscheduleparser

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Space
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.kzk.scuscheduleparser.ui.theme.SCUScheduleParserTheme
import java.io.IOException
import java.util.concurrent.TimeUnit
import com.kzk.scuscheduleparser.parser.CourseJsonParser
import com.kzk.scuscheduleparser.provider.ScUAutoCalendarProvider
import com.kzk.scuscheduleparser.model.Course
import com.kzk.scuscheduleparser.data.LocalDataManager
import com.kzk.scuscheduleparser.model.Semester
import com.kzk.scuscheduleparser.parser.SemesterHtmlParser

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SCUScheduleParserTheme {
                MainScreen()
            }
        }
    }
}

// 登录 URL 常量
const val LOGIN_URL = "http://zhjw.scu.edu.cn/login"
const val COURSE_API_URL = "http://zhjw.scu.edu.cn/student/courseSelect/thisSemesterCurriculum/ajaxStudentSchedule/callback"
const val SEMESTER_URL = "http://zhjw.scu.edu.cn/student/courseSelect/calendarSemesterCurriculum/index"

// 4 步走的主界面
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    // 定义当前在哪一步的状态 (0: 开始, 1: 登录，2: 设置，3: 确认)
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val titles = listOf("开始", "登录", "设置", "确认")
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // 数据持久化管理
    val localDataManager = remember { LocalDataManager(context) }

    // 登录状态 - 从持久化存储恢复
    var isLoggedIn by remember { mutableStateOf(localDataManager.isLoggedIn()) }
    var savedCookies by remember { mutableStateOf(localDataManager.getCookies()) }
    var loginTime by remember { mutableStateOf(localDataManager.getLoginTime()) }

    // 设置 - 第一周周一的日期 - 从持久化存储恢复
    var firstWeekMonday by remember { mutableStateOf(localDataManager.getFirstWeekMonday()) }

    // 设置 - 培养方案代码 - 从持久化存储恢复
    var planCode by remember { mutableStateOf(localDataManager.getPlanCode()) }

    // 设置 - 学期列表和选中的学期
    var semesterList by remember { mutableStateOf<List<Semester>>(localDataManager.getSemesterList()) }
    var selectedSemester by remember { mutableStateOf<Semester?>(localDataManager.getSelectedSemester()) }
    var isLoadingSemesters by remember { mutableStateOf(false) }
    var semestersError by remember { mutableStateOf<String?>(null) }

    // 课程数据
    var courseJson by remember { mutableStateOf<String?>(null) }
    var courses by remember { mutableStateOf<List<Course>>(emptyList()) }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("SCU 课程表解析") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary
                    )
                )
                // 4 步走导航栏 (TabRow)
                TabRow(selectedTabIndex = selectedTabIndex) {
                    titles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = {
                                // 如果尝试跳转到登录后的页面但未登录，提示需要先登录
                                if (index > 1 && !isLoggedIn) {
                                    Toast.makeText(context, "请先完成登录", Toast.LENGTH_SHORT).show()
                                } else {
                                    selectedTabIndex = index
                                }
                            },
                            text = { Text(text = title) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        // 根据不同的步骤显示不同的内容
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTabIndex) {
                0 -> IntroductionStep()
                1 -> LoginStep(
                    onLoginSuccess = { cookies ->
                        isLoggedIn = true
                        savedCookies = cookies
                        loginTime = System.currentTimeMillis()
                        // 持久化保存
                        localDataManager.saveCookies(cookies)
                        coroutineScope.launch {
                            selectedTabIndex = 2 // 登录成功后跳转到设置页
                        }
                    }
                )
                2 -> SettingsStep(
                    isLoggedIn = isLoggedIn,
                    firstWeekMonday = firstWeekMonday,
                    planCode = planCode ?: "",
                    semesterList = semesterList,
                    selectedSemester = selectedSemester,
                    isLoadingSemesters = isLoadingSemesters,
                    semestersError = semestersError,
                    onFirstWeekMondayChange = {
                        firstWeekMonday = it
                        // 持久化保存
                        localDataManager.saveFirstWeekMonday(it)
                    },
                    onPlanCodeChange = {
                        planCode = it
                        // 持久化保存
                        localDataManager.savePlanCode(it)
                    },
                    onSemesterSelected = { semester ->
                        selectedSemester = semester
                        planCode = semester.value
                        // 持久化保存
                        localDataManager.saveSelectedSemester(semester)
                    },
                    onFetchSemesters = { cookies, onSuccess, onError ->
                        isLoadingSemesters = true
                        semestersError = null
                        fetchSemesterList(
                            cookies = cookies,
                            onSuccess = { semesters ->
                                semesterList = semesters
                                isLoadingSemesters = false
                                // 如果还没有选中的学期，默认选中第一个
                                if (selectedSemester == null && semesters.isNotEmpty()) {
                                    val firstSemester = semesters.first()
                                    selectedSemester = firstSemester
                                    planCode = firstSemester.value
                                    localDataManager.saveSelectedSemester(firstSemester)
                                }
                                onSuccess(semesters)
                            },
                            onError = { error ->
                                isLoadingSemesters = false
                                semestersError = error
                                onError(error)
                            }
                        )
                    },
                    cookies = savedCookies
                )
                3 -> ConfirmStep(
                    isLoggedIn = isLoggedIn,
                    cookies = savedCookies,
                    loginTime = loginTime,
                    firstWeekMonday = firstWeekMonday,
                    courses = courses,
                    planCode = planCode,
                    onFetchCourse = { cookies, pCode, onSuccess, onError ->
                        fetchCourseData(cookies, pCode, onSuccess, onError)
                    },
                    onCoursesFetched = { jsonStr ->
                        courseJson = jsonStr
                        courses = CourseJsonParser.parse(jsonStr)
                    }
                )
            }
        }
    }
}

// 第 0 页：Introduction 介绍页
@Composable
fun IntroductionStep() {
    val context = LocalContext.current
    val calendarProvider = remember { ScUAutoCalendarProvider(context) }

    // 权限请求 Launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.WRITE_CALENDAR] == true) {
            val calendarId = calendarProvider.findCalendar()
            if (calendarId != null) {
                val count = calendarProvider.clearCalendarEvents(calendarId)
                Toast.makeText(context, "已从系统日历清除 $count 个课程事件", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "欢迎使用 SCU 课程表解析",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "这是一个帮助你导入课程表的工具",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 功能介绍卡片
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "功能特点",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• 一键登录教务系统(不知道为什么不能用统一身份验证 issues welcome)",
                    fontSize = 14.sp
                )
                Text(
                    text = "• 自动解析课程表",
                    fontSize = 14.sp
                )
//                Text(
//                    text = "• 导出为多种格式",
//                    fontSize = 14.sp
//                )
                Text(
                    text = "• 全 Vibe Coding, 作者无基础...",
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "项目地址: https://github.com/shirakaze114/scu-schedule-app",
                    fontSize = 10.sp,
                    modifier = Modifier.clickable {
                        val url = "https://github.com/shirakaze114/scu-schedule-app"
                        val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                        context.startActivity(intent)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "点击上方「登录」按钮开始使用",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

        OutlinedButton(
            onClick = {
                val writePermission = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR)
                if (writePermission == PackageManager.PERMISSION_GRANTED) {
                    val calendarId = calendarProvider.findCalendar()
                    if (calendarId != null) {
                        val count = calendarProvider.clearCalendarEvents(calendarId)
                        Toast.makeText(context, "已从系统日历清除 $count 个课程事件", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "未找到已创建的日历", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_CALENDAR,
                            Manifest.permission.WRITE_CALENDAR
                        )
                    )
                }
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("清除已导出的日历事件")
        }
    }
}

// 第 1 页：登录页
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun LoginStep(onLoginSuccess: (String) -> Unit) {
    var loginStatus by remember { mutableStateOf("正在加载登录页面...") }
    var isLoading by remember { mutableStateOf(true) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 状态提示
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Text(
                text = loginStatus,
                modifier = Modifier.padding(12.dp),
                fontSize = 14.sp
            )
        }

        // WebView 显示登录页面
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    // 基本设置
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT

                    // 接受第三方 Cookie（统一身份验证需要）
                    CookieManager.getInstance().acceptThirdPartyCookies(this)

                    // 设置 WebViewClient
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            // 所有 URL 都在 WebView 内加载，不要交给外部浏览器
                            return false
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            isLoading = true
                            loginStatus = "正在加载：${url?.take(60)}..."
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                            loginStatus = "请在下方完成登录 不知道为什么不能用统一身份验证..."

                            // 检查是否登录成功 - 检测特定元素（参考 selenium_courses.py）
                            view?.evaluateJavascript(
                                """(function() {
                                    var loginIndicator = document.querySelector('small.span_bbzx[style*="font-weight:700;font-family:微软雅黑"]');
                                    return loginIndicator ? 'logged_in' : 'not_logged_in';
                                })()""",
                            ) { result ->
                                if (result == "\"logged_in\"") {
                                    loginStatus = "检测到登录成功标识，登录成功！"

                                    // 获取 cookies 并构造 cookie header
                                    val cookieManager = CookieManager.getInstance()
                                    val cookies = cookieManager.getCookie("http://zhjw.scu.edu.cn")

                                    if (cookies != null && cookies.isNotEmpty()) {
                                        // 构造类似 requests 的 Cookie header
                                        onLoginSuccess(cookies)
                                    } else {
                                        loginStatus = "获取 Cookie 失败，请重试"
                                    }
                                }
                            }
                        }

                        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                loginStatus = "加载失败：${error?.description}"
                                println("WebView Error: ${error?.description}")
                            }
                        }

                        override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            println("HTTP Error ${errorResponse?.statusCode}: ${request?.url}")
                        }
                    }

                    // 设置 WebChromeClient
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            if (newProgress < 100) {
                                loginStatus = "加载进度：$newProgress%"
                            }
                        }

                        override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                            consoleMessage?.let {
                                println("Console [${it.messageLevel()}] ${it.message()}")
                            }
                            return true
                        }

                        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                            result?.confirm()
                            return true
                        }

                        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                            result?.confirm()
                            return true
                        }
                    }

                    // 禁用缩放
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false

                    // 加载登录页面
                    loadUrl(LOGIN_URL)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        )
    }
}

// 第 2 页：设置页
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsStep(
    isLoggedIn: Boolean,
    firstWeekMonday: LocalDate?,
    planCode: String,
    semesterList: List<Semester>,
    selectedSemester: Semester?,
    isLoadingSemesters: Boolean,
    semestersError: String?,
    onFirstWeekMondayChange: (LocalDate) -> Unit,
    onPlanCodeChange: (String) -> Unit,
    onSemesterSelected: (Semester) -> Unit,
    onFetchSemesters: (String, (List<Semester>) -> Unit, (String) -> Unit) -> Unit,
    cookies: String?
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var semesterDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isLoggedIn) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "请先登录",
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            return
        }

        Text(
            text = "设置",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 获取学期列表按钮/加载状态
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "学期列表",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (isLoadingSemesters) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "正在获取学期列表...",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (semestersError != null) {
                    Text(
                        text = "加载失败：$semestersError",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            cookies?.let { c ->
                                onFetchSemesters(c, {}, {})
                            }
                        }
                    ) {
                        Text("重试")
                    }
                } else if (semesterList.isEmpty()) {
                    Text(
                        text = "点击按钮获取学期列表",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            cookies?.let { c ->
                                onFetchSemesters(c, {}, {})
                            }
                        }
                    ) {
                        Text("获取学期列表")
                    }
                } else {
                    // 学期选择下拉框
                    ExposedDropdownMenuBox(
                        expanded = semesterDropdownExpanded,
                        onExpandedChange = { semesterDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedSemester?.displayName ?: "请选择学期",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            label = { Text("选择学期") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = semesterDropdownExpanded) }
                        )
                        ExposedDropdownMenu(
                            expanded = semesterDropdownExpanded,
                            onDismissRequest = { semesterDropdownExpanded = false }
                        ) {
                            semesterList.forEach { semester ->
                                DropdownMenuItem(
                                    text = { Text(semester.displayName) },
                                    onClick = {
                                        onSemesterSelected(semester)
                                        semesterDropdownExpanded = false
                                    },
                                    leadingIcon = {
                                        if (semester.value == selectedSemester?.value) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "当前选中：${selectedSemester?.value ?: "未选择"}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 第一周周一的日期卡片
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            onClick = { showDatePicker = true }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "请设置第一周周一的日期",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = firstWeekMonday?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: "点击设置",
                    fontSize = 14.sp,
                    color = if (firstWeekMonday != null)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showDatePicker) {
            DatePickerDialog(
                initialDate = firstWeekMonday ?: LocalDate.now(),
                onDateSelected = {
                    onFirstWeekMondayChange(it)
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false }
            )
        }
    }
}

// 日期选择对话框
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDate by remember { mutableStateOf(initialDate) }
    var year by remember { mutableIntStateOf(selectedDate.year) }
    var month by remember { mutableIntStateOf(selectedDate.monthValue) }
    var day by remember { mutableIntStateOf(selectedDate.dayOfMonth) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "选择第一周周一的日期",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 简化的日期选择器 - 使用三个下拉框
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // 年份选择
                    ExposedDropdownMenuBox(
                        expanded = false,
                        onExpandedChange = {}
                    ) {
                        OutlinedTextField(
                            value = "$year 年",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier.width(100.dp).menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                    }

                    // 月份选择
                    var monthExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = monthExpanded,
                        onExpandedChange = { monthExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = "$month 月",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .width(80.dp)
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = monthExpanded,
                            onDismissRequest = { monthExpanded = false }
                        ) {
                            (1..12).forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("$m 月") },
                                    onClick = {
                                        month = m
                                        monthExpanded = false
                                        // 更新日期
                                        try {
                                            selectedDate = LocalDate.of(year, month, day)
                                        } catch (_: Exception) {
                                            // 日期无效，调整到该月最后一天
                                            selectedDate = LocalDate.of(year, month, 1).minusDays(1)
                                            day = selectedDate.dayOfMonth
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // 日选择
                    var dayExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = dayExpanded,
                        onExpandedChange = { dayExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = "$day 日",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .width(80.dp)
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = dayExpanded,
                            onDismissRequest = { dayExpanded = false }
                        ) {
                            (1..31).forEach { d ->
                                DropdownMenuItem(
                                    text = { Text("$d 日") },
                                    onClick = {
                                        day = d
                                        dayExpanded = false
                                        // 更新日期
                                        try {
                                            selectedDate = LocalDate.of(year, month, day)
                                        } catch (_: Exception) {
                                            // 日期无效，保持原值
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        try {
                            val date = LocalDate.of(year, month, day)
                            onDateSelected(date)
                        } catch (_: Exception) {
                            // 日期无效
                        }
                    }) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

// 第 3 页：确认页
@Composable
fun ConfirmStep(
    isLoggedIn: Boolean,
    cookies: String?,
    loginTime: Long?,
    firstWeekMonday: LocalDate?,
    courses: List<Course>,
    planCode: String?,
    onFetchCourse: (String, String?, (String) -> Unit, (String) -> Unit) -> Unit,
    onCoursesFetched: (String) -> Unit
) {
    var showCookieDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCourseListDialog by remember { mutableStateOf(false) }

    // 日历导出相关
    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportSuccess by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val calendarProvider = remember { ScUAutoCalendarProvider(context) }
    val coroutineScope = rememberCoroutineScope()

    // 请求日历权限
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val readGranted = permissions[Manifest.permission.READ_CALENDAR] ?: false
        val writeGranted = permissions[Manifest.permission.WRITE_CALENDAR] ?: false
        if (readGranted && writeGranted) {
            // 权限已授予，开始导出
            exportToCalendar(calendarProvider, firstWeekMonday, courses) { success, message ->
                exportSuccess = success
                exportMessage = message
                isExporting = false
                showExportDialog = true
            }
        } else {
            exportSuccess = false
            exportMessage = "需要日历权限才能导出课程表"
            isExporting = false
            showExportDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isLoggedIn) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "请先登录",
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            return
        }

        Text(
            text = "确认",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 登录状态卡片
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "登录状态",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✓ 已登录",
                        fontSize = 14.sp,
                        color = Color.Green
                    )
                    TextButton(onClick = { showCookieDialog = true }) {
                        Text("查看 Cookie 详情")
                    }
                }
                if (loginTime != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA)
                    Text(
                        text = "登录时间：${formatter.format(java.util.Date(loginTime))}",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 第一周周一日期卡片
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "第一周周一日期",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = firstWeekMonday?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: "未设置",
                    fontSize = 14.sp,
                    color = if (firstWeekMonday != null)
                        MaterialTheme.colorScheme.onSurface
                    else
                        MaterialTheme.colorScheme.error
                )
            }
        }

//        if (cookies != null) {
//            Spacer(modifier = Modifier.height(16.dp))
//
//            Card(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(vertical = 8.dp),
//                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
//            ) {
//                Column(
//                    modifier = Modifier.padding(16.dp)
//                ) {
//                    Text(
//                        text = "Cookie 信息",
//                        fontSize = 18.sp,
//                        fontWeight = FontWeight.Bold
//                    )
//                    Spacer(modifier = Modifier.height(8.dp))
//                    Text(
//                        text = "Cookie 长度：${cookies.length} 字符",
//                        fontSize = 14.sp,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//            }
//        }

        Spacer(modifier = Modifier.height(24.dp))

        if (errorMessage != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = "错误：$errorMessage",
                    modifier = Modifier.padding(12.dp),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(
            onClick = {
                if (cookies != null) {
                    isLoading = true
                    errorMessage = null
                    onFetchCourse(
                        cookies,
                        planCode,
                        { result ->
                            onCoursesFetched(result)
                            isLoading = false
                            coroutineScope.launch {
                                Toast.makeText(context, "解析课程成功！", Toast.LENGTH_SHORT).show()
                            }
                        },
                        { error ->
                            errorMessage = error
                            isLoading = false
                        }
                    )
                }
            },
            enabled = cookies != null && !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(if (isLoading) "请求中..." else "开始解析课程表")
        }

        // 导出到日历按钮
        if (courses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))

            // 课程列表卡片 - 点击显示详情
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                onClick = { showCourseListDialog = true }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "已解析 ${courses.size} 门课程",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "点击查看课程详情",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (firstWeekMonday == null) {
                        errorMessage = "请先设置第一周周一的日期"
                        return@Button
                    }
                    // 检查日历权限
                    val readPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_CALENDAR
                    )
                    val writePermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_CALENDAR
                    )

                    if (readPermission == PackageManager.PERMISSION_GRANTED &&
                        writePermission == PackageManager.PERMISSION_GRANTED
                    ) {
                        // 已有权限，直接导出
                        isExporting = true
                        exportToCalendar(calendarProvider, firstWeekMonday, courses) { success, message ->
                            exportSuccess = success
                            exportMessage = message
                            isExporting = false
                            showExportDialog = true
                        }
                    } else {
                        // 请求权限
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    }
                },
                enabled = firstWeekMonday != null && !isExporting
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("导出中...")
                } else {
                    Text("导出到系统日历")
                }
            }
        }

        // Cookie 详情对话框
        if (showCookieDialog && cookies != null) {
            CookieDetailDialog(
                cookies = cookies,
                onDismiss = { showCookieDialog = false }
            )
        }

        // 课程列表对话框
        if (showCourseListDialog && courses.isNotEmpty()) {
            CourseListDialog(
                courses = courses,
                onDismiss = { showCourseListDialog = false }
            )
        }

        // 导出结果对话框
        if (showExportDialog) {
            ExportResultDialog(
                success = exportSuccess,
                message = exportMessage,
                onDismiss = { showExportDialog = false }
            )
        }
    }
}

// Cookie 详情对话框
@Composable
fun CookieDetailDialog(
    cookies: String,
    onDismiss: () -> Unit
) {
    var showCopiedMessage by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Cookie 详情",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Cookie 内容（可滚动）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(
                            Color.LightGray.copy(alpha = 0.3f),
                            MaterialTheme.shapes.small
                        )
                        .padding(8.dp)
                ) {
                    Text(
                        text = cookies,
                        fontSize = 12.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        // 复制到剪贴板
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Cookie", cookies)
                        clipboard.setPrimaryClip(clip)
                        showCopiedMessage = true
                    }) {
                        Text("复制")
                    }
                }

                if (showCopiedMessage) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "已复制到剪贴板",
                        fontSize = 12.sp,
                        color = Color.Green
                    )
                }
            }
        }
    }
}

//// JSON 结果对话框
//@Composable
//fun JsonResultDialog(
//    jsonContent: String,
//    onDismiss: () -> Unit
//) {
//    var showCopiedMessage by remember { mutableStateOf(false) }
//    val context = LocalContext.current
//
//    Dialog(onDismissRequest = onDismiss) {
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(16.dp),
//            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
//        ) {
//            Column(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(16.dp)
//            ) {
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.SpaceBetween,
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Text(
//                        text = "课程表 JSON 数据",
//                        fontSize = 18.sp,
//                        fontWeight = FontWeight.Bold
//                    )
//                    IconButton(onClick = {
//                        // 复制到剪贴板
//                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
//                        val clip = ClipData.newPlainText("CourseJSON", jsonContent)
//                        clipboard.setPrimaryClip(clip)
//                        showCopiedMessage = true
//                    }) {
//                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy JSON")
//                    }
//                }
//
//                Spacer(modifier = Modifier.height(16.dp))
//
//                // JSON 内容（可滚动）
//                Box(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .height(300.dp)
//                        .background(
//                            Color.LightGray.copy(alpha = 0.3f),
//                            MaterialTheme.shapes.small
//                        )
//                        .padding(8.dp)
//                ) {
//                    Text(
//                        text = jsonContent,
//                        fontSize = 12.sp,
//                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
//                        modifier = Modifier.verticalScroll(rememberScrollState())
//                    )
//                }
//
//                Spacer(modifier = Modifier.height(16.dp))
//
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.End
//                ) {
//                    if (showCopiedMessage) {
//                        Text(
//                            text = "✓ 已复制",
//                            fontSize = 14.sp,
//                            color = Color.Green,
//                            modifier = Modifier.padding(end = 8.dp)
//                        )
//                    }
//                    Button(onClick = onDismiss) {
//                        Text("关闭")
//                    }
//                }
//            }
//        }
//    }
//}

// 导出结果对话框
@Composable
fun ExportResultDialog(
    success: Boolean,
    message: String?,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (success) "✓ 导出成功" else "✗ 导出失败",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (success) Color.Green else MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (message != null) {
                    Text(
                        text = message,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = onDismiss) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

// 课程列表对话框
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseListDialog(
    courses: List<Course>,
    onDismiss: () -> Unit
) {
    // 按课程号排序
    val sortedCourses = remember(courses) {
        courses.sortedBy { it.courseId }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,  // 🚨 关键：禁用平台默认宽度限制
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxHeight(0.9f)
                .fillMaxWidth(0.9f)
                .padding(0.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // 标题栏 - 带返回按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
//                        IconButton(onClick = onDismiss) {
//                            Icon(
//                                Icons.AutoMirrored.Filled.ArrowBack,
//                                contentDescription = "返回",
//                                tint = MaterialTheme.colorScheme.onSurface
//                            )
//                        }
                        Text(
                            text = "课程列表（共 ${sortedCourses.size     } 门）",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // 右上角关闭按钮
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "关闭",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 表头
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.shapes.small
                        )
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "课程号",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "课程名",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1.5f)
                    )
                    Text(
                        text = "地点",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "时间",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 课程列表（可滚动）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    sortedCourses.forEachIndexed { index, course ->
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Start  // 改为从左开始排列
                            ) {
                                Text(
                                    text = course.courseId,
                                    fontSize = 10.sp,  // 调大一点，更易读
                                    modifier = Modifier.widthIn(max = 60.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.width(12.dp))  // 增加间距

                                Text(
                                    text = course.name,
                                    fontSize = 12.sp,  // 名称最重要，字体调大
                                    modifier = Modifier.weight(1.2f),  // 名称列用权重占剩余空间（避免过长挤压）
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = course.location.toString(),
                                    fontSize = 10.sp,
                                    modifier = Modifier.widthIn(max = 80.dp),  // 固定宽度范围
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = "${course.weekDescription} / 星期${getWeekdayChinese(course.weekday)} / ${course.sections[0]}-${course.sections.last()}节",
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(0.9f),  // 时间信息用较小权重
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index < sortedCourses.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            }
                        }
                    }
                }

//                // 底部统计信息
//                Spacer(modifier = Modifier.height(8.dp))
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.SpaceBetween,
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Text(
//                        text = "共 ${sortedCourses.size} 门课程",
//                        fontSize = 14.sp,
//                        fontWeight = FontWeight.Medium,
//                        color = MaterialTheme.colorScheme.primary
//                    )
//                    Button(onClick = onDismiss) {
//                        Icon(
//                            Icons.AutoMirrored.Filled.ArrowBack,
//                            contentDescription = null,
//                            modifier = Modifier.size(18.dp)
//                        )
//                        Spacer(modifier = Modifier.width(4.dp))
//                        Text("返回")
//                    }
//                }
            }
        }
    }
}

// 将星期数字转换为中文
private fun getWeekdayChinese(weekday: Int): String {
    return when (weekday) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> "?"
    }
}

// 导出到日历的辅助函数
private fun exportToCalendar(
    calendarProvider: ScUAutoCalendarProvider,
    firstWeekMonday: LocalDate?,
    courses: List<Course>,
    onResult: (Boolean, String) -> Unit
) {
    if (firstWeekMonday == null) {
        onResult(false, "请先设置第一周周一的日期")
        return
    }
    
    if (courses.isEmpty()) {
        onResult(false, "没有可导出的课程")
        return
    }
    
    // 查找或创建日历
    val calendarId = calendarProvider.findOrCreateCalendar()
    if (calendarId == null) {
        onResult(false, "无法创建或找到日历")
        return
    }
    
    // 添加所有课程到日历
    val eventIds = calendarProvider.addCoursesToCalendar(
        calendarId = calendarId,
        courses = courses,
        firstWeekMonday = firstWeekMonday
    )
    
    if (eventIds.isNotEmpty()) {
        onResult(true, "成功导出 ${eventIds.size} 个课程事件到\"${ScUAutoCalendarProvider.CALENDAR_DISPLAY_NAME}\"")
    } else {
        onResult(false, "导出失败，未能添加任何事件")
    }
}

// 获取学期列表的函数
fun fetchSemesterList(
    cookies: String,
    onSuccess: (List<Semester>) -> Unit,
    onError: (String) -> Unit
) {
    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val request = Request.Builder()
        .url(SEMESTER_URL)
        .get()
        .addHeader("Cookie", cookies)
        .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
        .build()

    client.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            onError("请求失败：${e.message}")
        }

        override fun onResponse(call: Call, response: Response) {
            response.use { resp ->
                if (!resp.isSuccessful) {
                    onError("请求失败：HTTP ${resp.code}")
                    return
                }

                val responseBody = resp.body?.string()
                if (responseBody?.contains("欢迎登录四川大学教务管理系统") == true) {
                    onError("请重新登陆")
                    return
                }

                if (responseBody != null) {
                    try {
                        val semesters = SemesterHtmlParser.parse(responseBody)
                        if (semesters.isNotEmpty()) {
                            onSuccess(semesters)
                        } else {
                            onError("未找到学期选项，请检查页面结构是否变化")
                        }
                    } catch (e: Exception) {
                        onError("解析失败：${e.message}")
                    }
                } else {
                    onError("响应体为空")
                }
            }
        }
    })
}

// 获取课程数据的函数（使用 POST 方法）
fun fetchCourseData(
    cookies: String,
    planCode: String?,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // 构建请求体
    val requestBody = if (!planCode.isNullOrEmpty()) {
        // 如果有 planCode，使用 POST 方法传递
        "planCode=$planCode".toRequestBody(
            "application/x-www-form-urlencoded".toMediaType()
        )
    } else {
        // 没有 planCode，使用空请求体
        "".toRequestBody("application/x-www-form-urlencoded".toMediaType())
    }

    val request = Request.Builder()
        .url(COURSE_API_URL)
        .post(requestBody)
        .addHeader("Cookie", cookies)
        .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
        .addHeader("Content-Type", "application/x-www-form-urlencoded")
        .build()

    client.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            onError("请求失败：${e.message}")
        }

        override fun onResponse(call: Call, response: Response) {
            response.use { resp ->
                if (!resp.isSuccessful) {
                    onError("请求失败：HTTP ${resp.code}")
                    return
                }

                val responseBody = resp.body?.string()
                if (responseBody?.contains("欢迎登录四川大学教务管理系统") == true ) {
                    onError("请重新登陆")
                    return
                }
                if (responseBody != null) {
                    onSuccess(responseBody)
                } else {
                    onError("响应体为空")
                }
            }
        }
    })
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    SCUScheduleParserTheme {
        MainScreen()
    }
}
