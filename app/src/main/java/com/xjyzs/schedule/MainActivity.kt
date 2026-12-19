package com.xjyzs.schedule

import android.content.Context
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.xjyzs.schedule.ui.theme.ScheduleTheme
import com.xjyzs.schedule.utils.AnimatedExpandDialog
import com.xjyzs.schedule.utils.CourseDetailRow
import com.xjyzs.schedule.utils.CourseUiModel
import com.xjyzs.schedule.utils.ExamUiModel
import com.xjyzs.schedule.utils.MainViewModel
import com.xjyzs.schedule.utils.SignificantLevel
import com.xjyzs.schedule.utils.adjustCourseIntervalForExams
import com.xjyzs.schedule.utils.applyCoursesToViewModel
import com.xjyzs.schedule.utils.applyExamsToViewModel
import com.xjyzs.schedule.utils.buildAcademicRequest
import com.xjyzs.schedule.utils.clickToExpand
import com.xjyzs.schedule.utils.computeExamInterval
import com.xjyzs.schedule.utils.coursesDataStore
import com.xjyzs.schedule.utils.examsDataStore
import com.xjyzs.schedule.utils.fetchToken
import com.xjyzs.schedule.utils.getTokenFromServer
import com.xjyzs.schedule.utils.parseCoursesData
import com.xjyzs.schedule.utils.parseExamsData
import com.xjyzs.schedule.utils.parseId
import com.xjyzs.schedule.utils.parseTimeToMinutes
import com.xjyzs.schedule.utils.uploadToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            ScheduleTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MainUI(
                        modifier = Modifier.padding(innerPadding), viewModel
                    )
                }
            }
        }
    }
}


@Composable
fun MainUI(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    var buttonRect by remember { mutableStateOf(Rect.Zero) }
    var examButtonRect by remember { mutableStateOf(Rect.Zero) }
    var addButtonRect by remember { mutableStateOf(Rect.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var dialogExpanded by remember { mutableStateOf(false) }
    var examDialogExpanded by remember { mutableStateOf(false) }
    var rootDialogExpanded by remember { mutableStateOf(false) }

    var currentCourse by remember { mutableStateOf("") }
    var currentTeacher by remember { mutableStateOf("") }
    var currentClassroom by remember { mutableStateOf("") }
    var currentLabel by remember { mutableStateOf("") }
    var currentId by remember { mutableStateOf("") }
    var currentTeacherId by remember { mutableStateOf("") }
    var currentSemester by remember { mutableStateOf("") }
    var currentExam by remember { mutableStateOf<ExamUiModel?>(null) }

    var modifyExpanded by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf("") }
    var expireTime by remember { mutableLongStateOf(0) }
    var clientType by remember { mutableIntStateOf(0) }
    var serverUrl by remember { mutableStateOf("") }
    val context = LocalContext.current
    val pref = context.getSharedPreferences("main", Context.MODE_PRIVATE)
    var authorization by remember { mutableStateOf("") }
    var load by remember { mutableStateOf(false) }
    val formatter = DateTimeFormatter.ofPattern("MM-dd").withZone(ZoneId.systemDefault())
    val formatterFull =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
    val timeLst = listOf(
        "08:00\n08:45",
        "08:50\n09:35",
        "10:00\n10:45",
        "10:50\n11:35",
        "13:30\n14:15",
        "14:20\n15:05",
        "15:30\n16:15",
        "16:20\n17:05",
        "18:00\n18:45",
        "18:50\n19:35"
    )
    val h = 90
    val weekLst = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    fun getDetails(authorization: String) {
        try {
            val jsonBase64 = authorization.split(".")[1]
            val jsonStr = String(Base64.decode(jsonBase64, Base64.DEFAULT))
            val jsonObject = Gson().fromJson(jsonStr, JsonObject::class.java)
            id = jsonObject.get("jti").asString
            expireTime = jsonObject.get("exp").asLong
        } catch (_: Exception) {
            id = ""
            expireTime = 0
        }
    }
    LaunchedEffect(Unit) {
        if (!viewModel.localDataLoaded) {
            coroutineScope {
                val coursesDeferred = async(Dispatchers.IO) {
                    try {
                        val str = context.coursesDataStore.data.first()
                        if (str.isNotEmpty()) {
                            parseCoursesData(str, context, pref, isFromNetwork = false)
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                }
                val examsDeferred = async(Dispatchers.IO) {
                    try {
                        val examsStr = context.examsDataStore.data.first()
                        if (examsStr.isNotEmpty()) {
                            parseExamsData(examsStr, context, isFromNetwork = false)
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                }
                val parsedCourses = coursesDeferred.await()
                val parsedExams = examsDeferred.await()
                parsedCourses?.let { applyCoursesToViewModel(it, viewModel, context) }
                parsedExams?.let { applyExamsToViewModel(it, viewModel) }
                if (parsedCourses != null) {
                    viewModel.isLoading = false
                }
                viewModel.localDataLoaded = true
            }
        }
        // 服务端同步
        try {
            clientType = pref.getInt("clientType", 0)
            serverUrl = pref.getString("serverUrl", "") ?: ""
        } catch (_: Exception) {
        }

        viewModel.viewModelScope.launch(Dispatchers.IO) {
            authorization = pref.getString("authorization", "")!!
            getDetails(authorization)
            if (System.currentTimeMillis() > expireTime * 1000) { // 已过期
                if (clientType == 2) {
                    val serverAuthorization = getTokenFromServer(serverUrl)
                    if (serverAuthorization.length > 10) authorization = serverAuthorization
                } else {
                    try {
                        val newAuthorization = fetchToken(viewModel)
                        if (newAuthorization.length > 10) authorization = newAuthorization
                    } catch (e: Exception) {
                        if (e.message?.contains("denied") == true || e.message?.contains("run program \"su\"") == true) {
                            if (!pref.getBoolean("doNotShowRootDialog", false)) {
                                rootDialogExpanded = true
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    context, e.message, Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                    viewModel.isLoading = false
                }
                if (authorization != pref.getString("authorization", "")) {
                    pref.edit {
                        putString("authorization", authorization)
                    }
                    if (clientType == 1) uploadToken(authorization, serverUrl)
                }
                getDetails(authorization)
            }
            if (authorization.length <= 10) {
                viewModel.viewModelScope.launch(Dispatchers.Main) {
                    Toast.makeText(
                        context, "请点击右上角 + 按钮添加 authorization", Toast.LENGTH_SHORT
                    ).show()
                }
            }
            load = !load
        }
    }
    LaunchedEffect(load) {
        if (authorization.length > 10) {
            viewModel.isLoading = true
            val client = OkHttpClient()
            val courseRequest = buildAcademicRequest(
                "https://wx.dlmu.edu.cn/weapp/api/v1/academic/courseTake",
                authorization
            )
            val examRequest = buildAcademicRequest(
                "https://wx.dlmu.edu.cn/weapp/api/v1/academic/exams",
                authorization
            )
            viewModel.viewModelScope.launch(Dispatchers.IO) {
                val courseDeferred = async {
                    try {
                        client.newCall(courseRequest).execute().use { response ->
                            parseCoursesData(
                                response.body.string(),
                                context,
                                pref,
                                isFromNetwork = true
                            )
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                val examDeferred = async {
                    try {
                        client.newCall(examRequest).execute().use { response ->
                            parseExamsData(
                                response.body.string(),
                                context,
                                isFromNetwork = true
                            )
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                val parsedCourses = courseDeferred.await()
                val parsedExams = examDeferred.await()
                withContext(Dispatchers.Main) {
                    parsedCourses?.let { applyCoursesToViewModel(it, viewModel, context) }
                    parsedExams?.let { applyExamsToViewModel(it, viewModel) }
                    viewModel.isLoading = false
                }
            }
        } else {
            viewModel.isLoading = false
        }
    }
    // 获取屏幕尺寸
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootSize = it.size })
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconButton(onClick = {
            if (viewModel.week == viewModel.defaultWeek) modifyExpanded = true
            else viewModel.week = viewModel.defaultWeek
        }, modifier = Modifier.onGloballyPositioned { coordinates ->
            addButtonRect = coordinates.boundsInRoot()
        }) {
            if (viewModel.week == viewModel.defaultWeek) Icon(Icons.Default.Add, null)
            else Icon(Icons.AutoMirrored.Filled.KeyboardReturn, null)
        }
    }
    if (rootDialogExpanded) {
        AlertDialog(
            onDismissRequest = { rootDialogExpanded = false },
            title = { Text("「推荐」从海大在线自动获取 authorization") },
            text = {
                Column {
                    Text("该功能需要 root 权限")
                    Text("需要在 3 天内成功登录过海大在线")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pref.edit {
                        putBoolean(
                            "doNotShowRootDialog", true
                        )
                    }; rootDialogExpanded = false
                }) { Text("不再提示") }
            })
    }
    if (viewModel.localDataLoaded) {
        val pagerState = rememberPagerState(
            initialPage = (viewModel.week - 1).coerceAtLeast(0), pageCount = { 2147483647 }
        )
        LaunchedEffect(viewModel.week) {
            val targetPage = (viewModel.week - 1).coerceAtLeast(0)
            if (targetPage != pagerState.currentPage) {
                if (viewModel.enablePageSwitchAnimation) {
                    pagerState.animateScrollToPage(targetPage)
                } else {
                    pagerState.scrollToPage(targetPage)
                }
            }
        }
        LaunchedEffect(pagerState.currentPage) {
            if (viewModel.week != pagerState.currentPage + 1) {
                viewModel.weekModified = true
                viewModel.week = pagerState.currentPage + 1
            }
        }
        Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton({
                if (viewModel.week > 1) {
                    viewModel.enablePageSwitchAnimation =
                        true; viewModel.week -= 1; viewModel.weekModified = true
                }
            }) {
                Text("<上一周")
            }
            Spacer(Modifier.size(36.dp))
            Text("第 ${viewModel.week} 周", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.size(36.dp))
            TextButton({
                viewModel.enablePageSwitchAnimation =
                    true; viewModel.week += 1; viewModel.weekModified = true
            }) {
                Text("下一周>")
            }
            Spacer(Modifier.weight(1f))
        }
        Row {
            Spacer(Modifier.size(36.dp))
            var c = 0
            for (i in weekLst.indices) {
                val date =
                    formatter.format(Instant.ofEpochMilli(((viewModel.week - 1) * 604800000L + viewModel.semesterBeginAt + c)))
                Text(
                    "${weekLst[i]}\n${date}",
                    color = if (date == LocalDate.now()
                            .format(DateTimeFormatter.ofPattern("MM-dd"))
                    ) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                c += 86400000
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row {
                Column(
                    Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    var c = 1
                    for (i in timeLst) {
                        Box(
                            modifier = Modifier.height(h.dp), contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "$c\n$i",
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                        c += 1
                    }
                }


                val mergedCourses = remember(viewModel.courses.toList()) {
                    viewModel.courses.map { json ->
                        val id = json.get("id")?.takeIf { !it.isJsonNull }?.asString ?: ""
                        val parsed = parseId(id)
                        val name = json.get("name").asString
                        val classroom = json.get("classroom").asString
                        CourseUiModel(
                            name = name,
                            teacher = json.get("teacher").asString,
                            classroom = classroom,
                            weeks = json.get("weeks").asString.toIntOrNull() ?: 1,
                            label = json.get("label")?.takeIf { !it.isJsonNull }?.asString
                                ?: "获取失败",
                            weekStrategy = json.get("weekStrategy")
                                ?.takeIf { !it.isJsonNull }?.asInt ?: 2,
                            startSection = json.get("startSection").asInt,
                            endSection = json.get("endSection").asInt,
                            range = json.get("range").asString,
                            id = id,
                            teacherId = parsed.teacherId ?: "获取失败",
                            semester = parsed.semester ?: "获取失败",
                            significantLevel = parsed.significantLevel ?: SignificantLevel.MEDIUM,

                            displayText = "${name}@${classroom}".replace(
                                "（", "("
                            ).replace("）", ")").toCharArray().joinToString("\u200B"),
                            cardColor = when (parsed.significantLevel ?: SignificantLevel.MEDIUM) {
                                SignificantLevel.LOW -> Color(0xFFDDF4E8)
                                SignificantLevel.MEDIUM -> Color(0xFFFFE8D6)
                                SignificantLevel.HIGH -> Color(0xFFD6E4FF)
                            },
                            textColor = when (parsed.significantLevel ?: SignificantLevel.MEDIUM) {
                                SignificantLevel.LOW -> Color(0xFF4D7C59)
                                SignificantLevel.MEDIUM -> Color(0xFF9C5353)
                                SignificantLevel.HIGH -> Color(0xFF2E4A6E)
                            },

                            )
                    }.groupBy { course ->
                        // 是否为同一节课
                        "${course.name}_${course.classroom}_${course.weeks}_${course.startSection}_${course.endSection}_${course.range}"
                    }.values.map { duplicates ->
                        // 合并
                        val base = duplicates.first()
                        base.copy(
                            teacher = duplicates.map { it.teacher }.distinct().joinToString(", "),
                            teacherId = duplicates.map { it.teacherId }.distinct()
                                .joinToString(", ")
                        )
                    }
                }


                val timeSections = remember(timeLst) {
                    timeLst.mapNotNull { entry ->
                        val lines = entry.split("\n")
                        if (lines.size != 2) return@mapNotNull null
                        val start = parseTimeToMinutes(lines[0]) ?: return@mapNotNull null
                        val end = parseTimeToMinutes(lines[1]) ?: return@mapNotNull null
                        start to end
                    }
                }

                val examsByDate = remember(viewModel.exams.toList()) {
                    viewModel.exams.mapNotNull { json ->
                        try {
                            val date = json.get("date").asString
                            val localDate = LocalDate.parse(date)
                            val startTime = json.get("startTime").asString
                            val endTime = json.get("endTime").asString
                            val startMinutes = parseTimeToMinutes(startTime) ?: return@mapNotNull null
                            val endMinutes = parseTimeToMinutes(endTime) ?: return@mapNotNull null
                            val name = json.get("name").asString
                            val classroom = json.get("classroom").asString
                            val seat = json.get("seat")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            val credits = json.get("credits")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            val type = json.get("type")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            val status = json.get("status")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            ExamUiModel(
                                date = date,
                                localDate = localDate,
                                seat = seat,
                                credits = credits,
                                name = name,
                                startTime = startTime,
                                endTime = endTime,
                                startMinutes = startMinutes,
                                endMinutes = endMinutes,
                                classroom = classroom,
                                type = type,
                                status = status,
                                displayText = "${name}@${classroom} ${seat}"
                                    .replace("（", "(")
                                    .replace("）", ")")
                                    .toCharArray()
                                    .joinToString("\u200B"),
                                cardColor = Color(0xFFFADCE6),
                                textColor = Color(0xFF8C3B58)
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }.groupBy { it.localDate }
                }

                HorizontalPager(state = pagerState) { pageIndex ->
                    val weekCoursesByDay = remember(mergedCourses, pageIndex) {
                        mergedCourses.filter { i ->
                            i.range.getOrElse(pageIndex) { '0' } != '0' &&
                                (i.weekStrategy == 2 ||
                                    (i.weekStrategy == 1 && (pageIndex + 1) % 2 == 1) ||
                                    (i.weekStrategy == 0 && (pageIndex + 1) % 2 == 0))
                        }.groupBy { it.weeks }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(h.dp * timeLst.size)
                    ) {
                        for (dayIndex in 0..6) {
                            val dayDate = if (viewModel.semesterBeginAt > 0L) {
                                Instant.ofEpochMilli(
                                    pageIndex.toLong() * 604800000L +
                                        viewModel.semesterBeginAt +
                                        dayIndex * 86400000L
                                ).atZone(ZoneId.systemDefault()).toLocalDate()
                            } else null
                            val dayExams = dayDate?.let { examsByDate[it] }.orEmpty()
                            val placedExams = dayExams.map { exam ->
                                exam to computeExamInterval(
                                    exam.startMinutes,
                                    exam.endMinutes,
                                    timeSections,
                                    h.toFloat()
                                )
                            }
                            val examIntervals = placedExams.map { it.second }
                            val dayCourses = weekCoursesByDay[dayIndex + 1].orEmpty()

                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 1.dp)
                            ) {
                                dayCourses.forEach { i ->
                                    val adjusted = adjustCourseIntervalForExams(
                                        (i.startSection - 1) * h.toFloat(),
                                        i.endSection * h.toFloat(),
                                        examIntervals
                                    )
                                    if (adjusted != null) {
                                        val [top, bottom] = adjusted
                                        Box(
                                            Modifier
                                                .offset(y = (top + 0.5f).dp)
                                                .height((bottom - top - 1f).coerceAtLeast(0f).dp)
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(color = i.cardColor)
                                                .clickToExpand { rect ->
                                                    currentTeacher = i.teacher
                                                    currentCourse = i.name
                                                    currentClassroom = i.classroom
                                                    currentLabel = i.label
                                                    currentId = i.id
                                                    currentTeacherId = i.teacherId
                                                    currentSemester = i.semester
                                                    buttonRect = rect
                                                    dialogExpanded = true
                                                }
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Text(
                                                    i.displayText,
                                                    fontSize = 14.sp,
                                                    color = i.textColor,
                                                    lineHeight = 20.sp,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.Center,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        i.teacher,
                                                        fontSize = 14.sp,
                                                        color = i.textColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                placedExams.forEach { [exam, interval] ->
                                    val [top, bottom] = interval
                                    Box(
                                        Modifier
                                            .offset(y = (top + 0.5f).dp)
                                            .height((bottom - top - 1f).coerceAtLeast(0f).dp)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(color = exam.cardColor)
                                            .clickToExpand { rect ->
                                                currentExam = exam
                                                examButtonRect = rect
                                                examDialogExpanded = true
                                            }
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Text(
                                                exam.displayText,
                                                fontSize = 14.sp,
                                                color = exam.textColor,
                                                lineHeight = 20.sp,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    if (viewModel.isLoading) {
        Row(
            modifier
                .fillMaxWidth()
                .padding(96.dp), horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(Modifier.size(36.dp))
        }
    }
    AnimatedExpandDialog(dialogExpanded, buttonRect, rootSize, titleText = currentCourse, text = {
        SelectionContainer {
            Column {
                CourseDetailRow("教师", currentTeacher)
                CourseDetailRow("教室", currentClassroom)
                CourseDetailRow("上课周", currentLabel)
                CourseDetailRow("教师 ID", currentTeacherId, false)
                CourseDetailRow("学期", currentSemester, false)
                CourseDetailRow("ID", currentId, false)
            }
        }
    }, onDismissRequest = { dialogExpanded = false })

    AnimatedExpandDialog(
        examDialogExpanded,
        examButtonRect,
        rootSize,
        titleText = currentExam?.name ?: "",
        text = {
            currentExam?.let { exam ->
                SelectionContainer {
                    Column {
                        CourseDetailRow("教室", exam.classroom, true)
                        CourseDetailRow("座位号", exam.seat, true)
                        CourseDetailRow("学分", exam.credits, true)
                        CourseDetailRow("时间", "${exam.startTime} - ${exam.endTime}", true)
                        CourseDetailRow("日期", exam.date, false)
                        CourseDetailRow("类型", exam.type, false)
                        CourseDetailRow("状态", exam.status, false)
                    }
                }
            }
        },
        onDismissRequest = { examDialogExpanded = false })

    AnimatedExpandDialog(
        modifyExpanded,
        addButtonRect,
        rootSize,
        onDismissRequest = { modifyExpanded = false },
        titleText = "修改 authorization",
        text = {
            Column {
                OutlinedTextField(authorization, {
                    authorization = it
                    getDetails(authorization)
                }, placeholder = { Text("Bearer") })
                val options = listOf("None", "发送端", "接收端")
                SingleChoiceSegmentedButtonRow {
                    options.forEachIndexed { index, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index, count = options.size
                            ), onClick = {
                                if (clientType != index) {
                                    clientType = index
                                    pref.edit(commit = true) {
                                        putInt("clientType", clientType)
                                    }
                                }
                            }, selected = index == clientType, label = { Text(label) })
                    }
                }
                if (clientType != 0) {
                    OutlinedTextField(serverUrl, {
                        serverUrl = it
                        pref.edit {
                            putString("serverUrl", serverUrl)
                        }
                    }, placeholder = { Text("https://example.com/exp/") })
                }
                val lastRefreshTime = pref.getLong("lastRefresh", 0)
                if (lastRefreshTime > 0) {
                    Text(
                        "上次刷新: ${
                            formatterFull.format(
                                Instant.ofEpochMilli(lastRefreshTime)
                            )
                        }",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (id.isNotEmpty()) {
                    Text(
                        "账号: $id",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (expireTime > 0) {
                    Text(
                        "失效时间: ${formatterFull.format(Instant.ofEpochMilli(expireTime * 1000))}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton({
                pref.edit {
                    putString("authorization", authorization)
                    modifyExpanded = false
                    load = !load
                }
            }) { Text("确认") }
        },
        dismissButton = { TextButton({ modifyExpanded = false }) { Text("取消") } })
}
