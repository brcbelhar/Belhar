package com.nikhil.belhar.call

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nikhil.belhar.AppDatabase
import com.nikhil.belhar.TeacherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CallViewModel(application: Application) : AndroidViewModel(application) {
    private val callLogDao = CallDatabase.getDatabase(application).callLogDao()
    private val callLogRepository = CallLogRepository.getInstance(application)
    private val teacherRepository = TeacherRepository(application)
    private val teacherDao = AppDatabase.getDatabase(application).teacherDao()

    // CallerId related state
    var callerName by mutableStateOf("Unknown")
    var schoolName by mutableStateOf("Unknown")
    var headOfSchool by mutableStateOf("Not available")
    var mobileNumber by mutableStateOf("Unknown")

    fun updateCallerInfo(name: String?, school: String?, head: String?, mobile: String?) {
        callerName = name ?: "Unknown"
        schoolName = school ?: "Unknown"
        headOfSchool = head ?: "Not available"
        mobileNumber = mobile ?: "Unknown"
    }

    // CallLog related state
    private val _callTypeFilter = MutableStateFlow<String?>(null)
    val callTypeFilter: StateFlow<String?> = _callTypeFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val callLogs = combine(callLogDao.getAll(), _callTypeFilter, _searchQuery) { logs, typeFilter, query ->
        logs.filter { log ->
            (typeFilter == null || log.callType == typeFilter) &&
            (query.isEmpty() || log.teacherName.contains(query, ignoreCase = true) || log.teacherMobile.contains(query))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val stats = callLogs.map { logs ->
        val today = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        
        val todayLogs = logs.filter { it.callTime >= today }
        val total = todayLogs.size
        val missed = todayLogs.count { it.callType == "MISSED" }
        "Today: $total Calls | $missed Missed"
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "Today: 0 Calls | 0 Missed"
    )

    init {
        refreshLogs(force = false)
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun refreshLogs(force: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                callLogRepository.fetchAndCacheCallLogs(force)
            } catch (e: Exception) {
                android.util.Log.e("CallViewModel", "refreshLogs failed", e)
            }
        }
    }

    fun onCallTypeFilterChanged(type: String?) {
        _callTypeFilter.value = type
    }

    fun clearCallLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            callLogDao.deleteAll()
        }
    }

    fun deleteTeacher(teacherId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                teacherRepository.deleteTeacher(teacherId)
                refreshLogs(force = true)
            } catch (e: Exception) {
                android.util.Log.e("CallViewModel", "deleteTeacher failed", e)
            }
        }
    }
}
