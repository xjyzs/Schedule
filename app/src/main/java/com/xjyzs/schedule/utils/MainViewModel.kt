package com.xjyzs.schedule.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import com.google.gson.JsonObject
import java.time.LocalDate

class MainViewModel : ViewModel() {
    var isLoading by mutableStateOf(true)
    var localDataLoaded by mutableStateOf(false)
    val courses = mutableStateListOf<JsonObject>()
    val exams = mutableStateListOf<JsonObject>()
    var semesterBeginAt by mutableLongStateOf(0)
    var week by mutableIntStateOf(1)
    var defaultWeek by mutableIntStateOf(1)
    var weekModified by mutableStateOf(false)
    var enablePageSwitchAnimation by mutableStateOf(false)
}

data class CourseUiModel(
    val name: String,
    val teacher: String,
    val classroom: String,
    val weeks: Int,
    val label: String,
    val weekStrategy: Int,
    val startSection: Int,
    val endSection: Int,
    val range: String,
    val id: String,
    val teacherId: String,
    val semester: String,
    val significantLevel: SignificantLevel,

    val displayText: String,
    val cardColor: Color,
    val textColor: Color
)

data class ExamUiModel(
    val date: String,
    val localDate: LocalDate,
    val seat: String,
    val credits: String,
    val name: String,
    val startTime: String,
    val endTime: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val classroom: String,
    val type: String,
    val status: String,

    val displayText: String,
    val cardColor: Color,
    val textColor: Color
)