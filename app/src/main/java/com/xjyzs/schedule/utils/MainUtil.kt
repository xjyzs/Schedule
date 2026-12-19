package com.xjyzs.schedule.utils

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId

object StringJsonSerializer : Serializer<String> {
    override val defaultValue: String = ""

    override suspend fun readFrom(input: InputStream): String {
        return input.readBytes().toString(Charsets.UTF_8)
    }

    override suspend fun writeTo(t: String, output: OutputStream) {
        output.write(t.toByteArray(Charsets.UTF_8))
        output.flush()
    }
}

val Context.coursesDataStore: DataStore<String> by dataStore(
    fileName = "courses.json",
    serializer = StringJsonSerializer
)

val Context.examsDataStore: DataStore<String> by dataStore(
    fileName = "exams.json",
    serializer = StringJsonSerializer
)

fun buildAcademicRequest(url: String, authorization: String): Request {
    return Request.Builder()
        .url(url)
        .get()
        .addHeader(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/${Build.ID}; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36 XWEB/1160117 MMWEBSDK/20250201 MMWEBID/8832 MicroMessenger/8.0.60.2840(0x28003C40) WeChat/arm64 Weixin GPVersion/1 NetType/WIFI Language/zh_CN ABI/arm64 MiniProgramEnv/android"
        )
        .addHeader("Accept-Encoding", "gzip,compress,br,deflate")
        .addHeader("authorization", authorization)
        .addHeader("charset", "utf-8")
        .addHeader("x-client-version", "1.4.18")
        .addHeader("content-type", "application/json")
        .addHeader(
            "Referer", "https://servicewechat.com/wx3bf7324a6ede01d3/86/page-frame.html"
        )
        .build()
}

fun fetchToken(viewModel: MainViewModel): String {
    viewModel.isLoading = true
    val process = ProcessBuilder("su", "-M").start()
    val outputStream = process.outputStream
    val reader = BufferedReader(InputStreamReader(process.inputStream))
    outputStream.write("ls -t /data/user/0/com.tencent.mm/files/mmkv/; echo __END__\n".toByteArray())
    outputStream.flush()
    val files = reader.lineSequence().takeWhile { it != "__END__" }
        .filter { it.startsWith("AppBrandMMKVStorage") && !it.endsWith("crc") }.toList()
    if (files.isEmpty()) {
        throw Exception("请启动海大在线")
    }
    val re =
        Regex("""https://wx.dlmu.edu.cn/weapp/redirect\?clientid=.*?&token=(?<token>.*?)&go=https""")
    var token: String
    for (i in files) {
        outputStream.write("cat \"/data/user/0/com.tencent.mm/files/mmkv/$i\"; echo __END__\n".toByteArray())
        outputStream.flush()
        val str = readBytesUntil(process.inputStream, "__END__").toString(Charsets.US_ASCII)
        val matchResult = re.findAll(str)
        for (j in matchResult) {
            token = j.groups["token"]?.value ?: ""
            val jsonBase64 = token.split(".")[1]
            val jsonStr = String(Base64.decode(jsonBase64, Base64.DEFAULT))
            val jsonObject = Gson().fromJson(jsonStr, JsonObject::class.java)
            val expireTime = jsonObject.get("exp").asLong
            if (expireTime > System.currentTimeMillis() / 1000) {
                return "Bearer $token"
            }
        }
    }
    return "Bearer "
}

private fun readBytesUntil(ins: InputStream, marker: String): ByteArray {
    val markerBytes = marker.toByteArray()
    val mLen = markerBytes.size
    val buffer = ByteArrayOutputStream()
    val window = ArrayDeque<Byte>(mLen)

    while (true) {
        val b = ins.read()
        if (b == -1) break

        buffer.write(b)
        window.addLast(b.toByte())
        if (window.size > mLen) window.removeFirst()
        if (window.size == mLen) {
            var matched = true
            var i = 0
            for (wb in window) {
                if (wb != markerBytes[i]) {
                    matched = false
                    break
                }
                i++
            }
            if (matched) {
                val arr = buffer.toByteArray()
                return arr.copyOf(arr.size - mLen)
            }
        }
    }
    return buffer.toByteArray()
}

data class ParsedCourses(
    val semesterBeginAt: Long,
    val courses: List<JsonObject>
)

suspend fun parseCoursesData(
    str: String,
    context: Context,
    pref: SharedPreferences,
    isFromNetwork: Boolean
): ParsedCourses? {
    try {
        val gson = Gson()
        val jsonObject = gson.fromJson(str, JsonObject::class.java)
        if (jsonObject.get("code").asInt == 200) {
            if (isFromNetwork) {
                context.coursesDataStore.updateData { str }
                pref.edit {
                    putLong("lastRefresh", System.currentTimeMillis())
                }
            }
            val jsonObjectData = jsonObject.get("data").asJsonObject
            val semesterBeginAt = jsonObjectData.get("semesterBeginAt").asLong
            val localCourses = jsonObjectData.get("courses").asJsonArray.map { it.asJsonObject }
            return ParsedCourses(semesterBeginAt, localCourses)
        } else {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, jsonObject.get("msg").asString, Toast.LENGTH_SHORT).show()
            }
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, e.toString(), Toast.LENGTH_SHORT).show()
        }
    }
    return null
}

fun applyCoursesToViewModel(
    data: ParsedCourses,
    viewModel: MainViewModel,
    context: Context
) {
    viewModel.semesterBeginAt = data.semesterBeginAt
    if (Instant.ofEpochMilli(viewModel.semesterBeginAt)
            .atZone(ZoneId.systemDefault()).dayOfWeek.value != 1
    ) {
        Toast.makeText(context, "semesterBeginAt 获取失败！", Toast.LENGTH_SHORT).show()
    }
    if (!viewModel.weekModified) {
        val week =
            ((System.currentTimeMillis() - viewModel.semesterBeginAt) / 604800000 + 1).toInt()
        viewModel.week = week
        viewModel.defaultWeek = week
    }

    viewModel.courses.clear()
    viewModel.courses.addAll(data.courses)
}

suspend fun parseExamsData(
    str: String,
    context: Context,
    isFromNetwork: Boolean
): List<JsonObject>? {
    try {
        val gson = Gson()
        val jsonObject = gson.fromJson(str, JsonObject::class.java)
        if (jsonObject.get("code").asInt == 200) {
            if (isFromNetwork) {
                context.examsDataStore.updateData { str }
            }
            val dataArray = jsonObject.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
            return dataArray?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }
                ?: emptyList()
        } else {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, jsonObject.get("msg").asString, Toast.LENGTH_SHORT).show()
            }
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, e.toString(), Toast.LENGTH_SHORT).show()
        }
    }
    return null
}

fun applyExamsToViewModel(
    exams: List<JsonObject>,
    viewModel: MainViewModel
) {
    viewModel.exams.clear()
    viewModel.exams.addAll(exams)
}

fun parseTimeToMinutes(time: String): Int? {
    val parts = time.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    return hour * 60 + minute
}

fun computeExamInterval(
    startMin: Int,
    endMin: Int,
    sections: List<Pair<Int, Int>>,
    h: Float
): Pair<Float, Float> {
    val totalHeight = sections.size * h
    val duration = (endMin - startMin).coerceAtLeast(1)
    val height = maxOf(2f * h * duration / 95f, h * 2f / 3f).coerceAtMost(totalHeight)

    var top: Float? = null
    for (i in sections.indices) {
        val (secStart, secEnd) = sections[i]
        if (startMin == secStart) {
            top = i * h
            break
        }
        if (startMin in (secStart + 1) until secEnd) {
            val frac = (startMin - secStart).toFloat() / (secEnd - secStart)
            top = (i + frac) * h
            break
        }
        if (i < sections.lastIndex && startMin in secEnd until sections[i + 1].first) {
            val boundaryY = (i + 1) * h
            top = boundaryY - height / 2f
            break
        }
    }

    val resolvedTop = when {
        top != null -> top
        sections.isEmpty() || startMin < sections.first().first -> 0f
        else -> totalHeight - height
    }.coerceIn(0f, (totalHeight - height).coerceAtLeast(0f))

    return resolvedTop to (resolvedTop + height)
}

fun adjustCourseIntervalForExams(
    courseStart: Float,
    courseEnd: Float,
    examIntervals: List<Pair<Float, Float>>
): Pair<Float, Float>? {
    var top = courseStart
    var bottom = courseEnd
    for ((examTop, examBottom) in examIntervals.sortedBy { it.first }) {
        if (top < examBottom && bottom > examTop) {
            when {
                examTop <= top && examBottom >= bottom -> return null
                examTop <= top -> top = examBottom
                examBottom >= bottom -> bottom = examTop
                else -> {
                    val upperHeight = examTop - top
                    val lowerHeight = bottom - examBottom
                    if (upperHeight >= lowerHeight) bottom = examTop else top = examBottom
                }
            }
        }
    }
    return if (bottom - top > 1f) top to bottom else null
}

enum class SignificantLevel(val level: Int) {
    LOW(0), MEDIUM(1), HIGH(2)
}

data class IdResult(
    val semester: String? = null,
    val teacherId: String? = null,
    val significantLevel: SignificantLevel? = null,
)

fun parseId(id: String?): IdResult {
    if (id == null) return IdResult()

    val semesterRegex = Regex("""\d{4}-\d{4}-\d""")
    val match = semesterRegex.find(id) ?: return IdResult()

    val semester = match.value
    val prefix = id.substring(0, match.range.first)
    val suffix = id.substring(match.range.last + 1)

    val teacherId = if (suffix.length > 6) {
        suffix.dropLast(6)
    } else null


    val significantLevel = if (prefix.length > 6) {
        val taskCode = prefix.drop(6)
        when {
            taskCode.length <= 5 -> SignificantLevel.LOW
            taskCode[1] == '1' -> SignificantLevel.HIGH
            taskCode[2] == '2' -> SignificantLevel.MEDIUM
            else -> SignificantLevel.MEDIUM
        }
    } else null

    return IdResult(
        semester = semester, teacherId = teacherId, significantLevel = significantLevel
    )
}


@Composable
fun AnimatedExpandDialog(
    showDialog: Boolean,
    buttonRect: Rect,
    rootSize: IntSize,
    onDismissRequest: () -> Unit,
    titleText: String,
    confirmButton: @Composable (() -> Unit) = {},
    dismissButton: @Composable (() -> Unit) = {},
    text: @Composable (() -> Unit)
) {
    BackHandler(enabled = showDialog) {
        onDismissRequest()
    }

    val animationSpec = tween<Float>(durationMillis = 300, easing = FastOutSlowInEasing)
    val intOffsetAnimationSpec =
        tween<IntOffset>(durationMillis = 300, easing = FastOutSlowInEasing)

    AnimatedVisibility(
        visible = showDialog, enter = fadeIn(animationSpec), exit = fadeOut(animationSpec)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .pointerInput(Unit) {
                    detectTapGestures { onDismissRequest() }
                })
    }

    Box(
        modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = showDialog, enter = fadeIn(animationSpec) + scaleIn(
                initialScale = 0.1f, animationSpec = animationSpec
            ) + slideIn(
                animationSpec = intOffsetAnimationSpec, initialOffset = {
                    IntOffset(
                        x = (buttonRect.center.x - rootSize.width / 2f).toInt(),
                        y = (buttonRect.center.y - rootSize.height / 2f).toInt()
                    )
                }), exit = fadeOut(animationSpec) + scaleOut(
                targetScale = 0.1f, animationSpec = animationSpec
            ) + slideOut(
                animationSpec = intOffsetAnimationSpec, targetOffset = {
                    IntOffset(
                        x = (buttonRect.center.x - rootSize.width / 2f).toInt(),
                        y = (buttonRect.center.y - rootSize.height / 2f).toInt()
                    )
                })
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 360.dp)
                    .padding(all = 24.dp)
                    .pointerInput(Unit) { detectTapGestures { } },
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    text()
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End
                    ) {
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}


fun Modifier.clickToExpand(onClick: (Rect) -> Unit): Modifier = composed {
    var myRect by remember { mutableStateOf(Rect.Zero) }
    this
        .onGloballyPositioned { coordinates ->
            myRect = coordinates.boundsInRoot()
        }
        .clickable {
            onClick(myRect)
        }
}

@Composable
fun CourseDetailRow(key: String, value: String, isImportant: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$key ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isImportant) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

suspend fun uploadToken(authorization: String, serverUrl: String) {
    withContext(Dispatchers.IO) {
        val client = OkHttpClient()
        val formBody = FormBody.Builder().add("str", authorization).build()
        val request = Request.Builder().url(serverUrl + "upload").post(formBody).build()
        try {
            client.newCall(request).execute()
        } catch (_: Exception) {
        }

    }
}

suspend fun getTokenFromServer(serverUrl: String): String = withContext(Dispatchers.IO) {
    val client = OkHttpClient()
    val request = Request.Builder().url(serverUrl + "source").get().build()

    try {
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                response.body.string()
            } else {
                ""
            }
        }
    } catch (_: Exception) {
        ""
    }
}