package com.nikhil.belhar

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TeacherListUiState {
    object Idle : TeacherListUiState
    object Loading : TeacherListUiState
    data class Error(val message: String) : TeacherListUiState
}

sealed interface OperationState {
    object Idle : OperationState
    data class Loading(val action: String) : OperationState
    data class Success(val action: String, val message: String) : OperationState
    data class Error(val action: String, val message: String) : OperationState
}

data class TeacherListItemData(
    val teacher: Teacher? = null,
    val emptySchool: School? = null,
    val callType: String? = null,
    val callTime: Long? = null
) {
    val itemId: String
        get() = teacher?.let { "${it.id}_${it.udise}" } ?: "empty_school_${emptySchool?.udise ?: ""}"
}

enum class SortOrder {
    ALPHABETICAL
}

private fun matchesTeacherClass(actualClass: String, filterClass: String): Boolean {
    val actual = actualClass.trim().lowercase().removePrefix("!teacher:").removePrefix("!teacher")
    val target = filterClass.trim().lowercase()
    if (target.isEmpty()) return true
    if (actual.isEmpty()) return false
    if (actual == target || actual.contains(target)) return true

    return when (target) {
        "primary" -> actual.contains("p.s") || actual.contains("ps") || actual.contains("pratmik") || actual.contains("1-5") || actual.contains("1 to 5")
        "middle" -> actual.contains("m.s") || actual.contains("ms") || actual.contains("madhyamik") || actual.contains("6-8") || actual.contains("6 to 8")
        "high" -> actual.contains("h.s") || actual.contains("hs") || actual.contains("uchcha") || actual.contains("9-10") || actual.contains("10-12")
        "private" -> actual.contains("private")
        else -> false
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TeacherRepository(application)
    private val sharedPrefs = application.getSharedPreferences("belhar_prefs", Context.MODE_PRIVATE)

    private val _appUpdateStatus = MutableStateFlow<AppUpdateStatus>(AppUpdateStatus.Idle)
    val appUpdateStatus: StateFlow<AppUpdateStatus> = _appUpdateStatus.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()

    private val _uiState = MutableStateFlow<TeacherListUiState>(TeacherListUiState.Idle)
    val uiState: StateFlow<TeacherListUiState> = _uiState.asStateFlow()

    private val _operationState = MutableStateFlow<OperationState>(OperationState.Idle)
    val operationState: StateFlow<OperationState> = _operationState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _teacherClassFilter = MutableStateFlow<List<String>>(emptyList())
    val teacherClassFilter: StateFlow<List<String>> = _teacherClassFilter.asStateFlow()

    private val _doubleHmHtFilter = MutableStateFlow(false)
    private val _duplicateContactFilter = MutableStateFlow(false)
    private val _withoutHmHtFilter = MutableStateFlow(false)

    private val _showPinnedOnly = MutableStateFlow(false)
    val showPinnedOnly: StateFlow<Boolean> = _showPinnedOnly.asStateFlow()

    private val _showHeadOnly = MutableStateFlow(true)
    val showHeadOnly: StateFlow<Boolean> = _showHeadOnly.asStateFlow()

    private val _showCrcOnly = MutableStateFlow(false)
    val showCrcOnly: StateFlow<Boolean> = _showCrcOnly.asStateFlow()

    private val _showTeacherOnly = MutableStateFlow(false)
    val showTeacherOnly: StateFlow<Boolean> = _showTeacherOnly.asStateFlow()

    private val _showAll = MutableStateFlow(false)
    val showAll: StateFlow<Boolean> = _showAll.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.ALPHABETICAL)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _selectedTeacherIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedTeacherIds: StateFlow<Set<String>> = _selectedTeacherIds.asStateFlow()

    private val _bulkWhatsAppMessage = MutableStateFlow("")
    val bulkWhatsAppMessage: StateFlow<String> = _bulkWhatsAppMessage.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val allTeachersFromDb = repository.getAllTeachers()
    private val allSchoolsFromDb = repository.getAllSchools()
    private val allClustersFromDb = repository.getAllClusters()

    val allTeachers: StateFlow<List<Teacher>> = allTeachersFromDb
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val schools: StateFlow<List<School>> = allSchoolsFromDb
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val clusters: StateFlow<List<Cluster>> = allClustersFromDb
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val taggedUdises: StateFlow<Set<String>> = clusters
        .map { list ->
            list.mapNotNull { c ->
                c.taggedUdise.ifEmpty { Api.formatId(c.clusterType) }.takeIf { it.isNotEmpty() }
            }.toSet()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptySet()
        )

    val clustersMap: StateFlow<Map<String, Cluster>> = clusters
        .map { list -> list.filter { it.taggedUdise.isNotEmpty() }.associateBy { it.taggedUdise } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyMap()
        )

    private data class SearchAndClassFilter(
        val query: String,
        val teacherClasses: List<String>
    )

    private data class ToggleFilters(
        val doubleHmHt: Boolean,
        val duplicateContact: Boolean,
        val withoutHmHt: Boolean,
        val showPinnedOnly: Boolean,
        val showHeadOnly: Boolean,
        val showCrcOnly: Boolean,
        val showTeacherOnly: Boolean
    )

    private data class FilterState(
        val query: String,
        val teacherClasses: List<String>,
        val doubleHmHt: Boolean,
        val duplicateContact: Boolean,
        val withoutHmHt: Boolean,
        val showPinnedOnly: Boolean,
        val showHeadOnly: Boolean,
        val showCrcOnly: Boolean,
        val showTeacherOnly: Boolean
    )

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private val searchAndClassFilter = combine(
        _searchQuery.debounce(300L).onStart { emit(_searchQuery.value) }.distinctUntilChanged(),
        _teacherClassFilter
    ) { query, teacherClasses ->
        SearchAndClassFilter(query, teacherClasses)
    }

    private val toggleFilters = combine(
        _doubleHmHtFilter,
        _duplicateContactFilter,
        _withoutHmHtFilter,
        _showPinnedOnly,
        _showHeadOnly,
        _showCrcOnly,
        _showTeacherOnly
    ) { flows: Array<Boolean> ->
        ToggleFilters(
            doubleHmHt = flows[0],
            duplicateContact = flows[1],
            withoutHmHt = flows[2],
            showPinnedOnly = flows[3],
            showHeadOnly = flows[4],
            showCrcOnly = flows[5],
            showTeacherOnly = flows[6]
        )
    }

    private val filterStateFlow: Flow<FilterState> = combine(
        searchAndClassFilter,
        toggleFilters
    ) { sc, tf ->
        FilterState(
            query = sc.query,
            teacherClasses = sc.teacherClasses,
            doubleHmHt = tf.doubleHmHt,
            duplicateContact = tf.duplicateContact,
            withoutHmHt = tf.withoutHmHt,
            showPinnedOnly = tf.showPinnedOnly,
            showHeadOnly = tf.showHeadOnly,
            showCrcOnly = tf.showCrcOnly,
            showTeacherOnly = tf.showTeacherOnly
        )
    }

    val filteredTeachers: StateFlow<List<TeacherListItemData>> = combine(
        allTeachersFromDb,
        filterStateFlow,
        taggedUdises,
        allSchoolsFromDb
    ) { allTeachers, filter, taggedSet, allSchools ->
        var filtered = allTeachers.asSequence()

        if (filter.query.isNotBlank()) {
            val query = filter.query.trim()
            val queryFormatted = Api.formatId(query)

            val clusterCodeSchoolUdises = allSchools.filter { school ->
                school.clusterCode.equals(query, ignoreCase = true) ||
                        school.clusterCode.contains(query, ignoreCase = true)
            }.map { it.udise }.toSet()

            filtered = filtered.filter { teacher ->
                teacher.name.contains(query, ignoreCase = true) ||
                        teacher.mobile.toString().contains(query, ignoreCase = true) ||
                        teacher.udise.contains(query, ignoreCase = true) ||
                        (queryFormatted.isNotEmpty() && teacher.udise.contains(queryFormatted, ignoreCase = true)) ||
                        teacher.schoolName.contains(query, ignoreCase = true) ||
                        (clusterCodeSchoolUdises.isNotEmpty() && clusterCodeSchoolUdises.contains(teacher.udise))
            }
        }
        
        val resultList: List<TeacherListItemData> = if (filter.withoutHmHt) {
            val schoolsWithHms = allTeachers
                .filter { it.headOfSchool }
                .map { it.udise }
                .toSet()

            var teacherListWithoutHms = filtered.filter { it.udise !in schoolsWithHms }
            if (filter.teacherClasses.isNotEmpty()) {
                teacherListWithoutHms = teacherListWithoutHms.filter { teacher ->
                    filter.teacherClasses.any { filterClass ->
                        matchesTeacherClass(teacher.teacherClass, filterClass)
                    }
                }
            }
            val teacherItems = teacherListWithoutHms.map { TeacherListItemData(teacher = it) }.toList()

            teacherItems.sortedWith(
                compareBy { item ->
                    item.teacher?.udise ?: ""
                }
            )
        } else {
            if (filter.showCrcOnly) {
                filtered = filtered.filter { teacher ->
                    teacher.headOfSchool && teacher.udise.isNotEmpty() && teacher.udise in taggedSet && !teacher.teacherClass.startsWith("!Teacher", ignoreCase = true)
                }
            } else if (filter.showTeacherOnly) {
                filtered = filtered.filter { teacher ->
                    teacher.teacherClass.startsWith("!Teacher", ignoreCase = true)
                }
            } else if (filter.showPinnedOnly) {
                filtered = filtered.filter { it.isPinned }
            } else if (filter.showHeadOnly) {
                filtered = filtered.filter { it.headOfSchool && !it.teacherClass.startsWith("!Teacher", ignoreCase = true) }
            } else {
                // showAll: include all staff/teachers from all three sheets!
            }

            if (filter.teacherClasses.isNotEmpty()) {
                filtered = filtered.filter { teacher ->
                    filter.teacherClasses.any { filterClass ->
                        matchesTeacherClass(teacher.teacherClass, filterClass)
                    }
                }
            }

            if (filter.doubleHmHt) {
                val schoolsWithMultipleHms = allTeachers
                    .filter { it.headOfSchool }
                    .groupingBy { it.udise }
                    .eachCount()
                    .filter { it.value > 1 }
                    .keys
                filtered = filtered.filter { it.udise in schoolsWithMultipleHms && it.headOfSchool }
            }

            if (filter.duplicateContact) {
                val mobileCounts = allTeachers.groupingBy { it.mobile }.eachCount()
                val duplicateMobiles = mobileCounts.filter { it.value > 1 }.keys
                filtered = filtered.filter { it.mobile in duplicateMobiles }
            }

            val sortedList = when {
                filter.doubleHmHt -> filtered.sortedBy { it.udise }
                filter.duplicateContact -> filtered.sortedBy { it.mobile }
                else -> filtered.sortedWith(
                    compareByDescending<Teacher> { it.isPinned }
                        .thenBy { it.name }
                )
            }
            val teacherItems = sortedList.map { TeacherListItemData(teacher = it) }.toList()

            teacherItems
        }

        resultList
    }
    .flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Lazily,
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onUdiseClicked(udise: String) {
        _searchQuery.value = udise
        onShowAllChanged(true)
    }

    fun onTeacherClassToggled(teacherClass: String) {
        val currentFilter = _teacherClassFilter.value.toMutableList()
        if (currentFilter.contains(teacherClass)) {
            currentFilter.remove(teacherClass)
        } else {
            currentFilter.add(teacherClass)
        }
        _teacherClassFilter.value = currentFilter
        if (!_showPinnedOnly.value && !_showHeadOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value &&
            !_doubleHmHtFilter.value && !_duplicateContactFilter.value && !_withoutHmHtFilter.value) {
            _showAll.value = true
        }
    }

    fun onDoubleHmHtFilterChanged(isDouble: Boolean) {
        _doubleHmHtFilter.value = isDouble
        if (isDouble) {
            _withoutHmHtFilter.value = false
            _duplicateContactFilter.value = false
            _showHeadOnly.value = false
            _showPinnedOnly.value = false
            _showCrcOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
        } else if (!_showHeadOnly.value && !_showPinnedOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onDuplicateContactFilterChanged(isDuplicate: Boolean) {
        _duplicateContactFilter.value = isDuplicate
        if (isDuplicate) {
            _withoutHmHtFilter.value = false
            _doubleHmHtFilter.value = false
            _showHeadOnly.value = false
            _showPinnedOnly.value = false
            _showCrcOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
        } else if (!_showHeadOnly.value && !_showPinnedOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onWithoutHmHtFilterChanged(isWithout: Boolean) {
        _withoutHmHtFilter.value = isWithout
        if (isWithout) {
            _doubleHmHtFilter.value = false
            _duplicateContactFilter.value = false
            _showHeadOnly.value = false
            _showPinnedOnly.value = false
            _showCrcOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
        } else if (!_showHeadOnly.value && !_showPinnedOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onShowAllChanged(showAll: Boolean) {
        _showAll.value = true
        _showPinnedOnly.value = false
        _showHeadOnly.value = false
        _showCrcOnly.value = false
        _showTeacherOnly.value = false
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
    }

    fun onShowPinnedOnlyChanged(showPinnedOnly: Boolean) {
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
        _showPinnedOnly.value = showPinnedOnly
        if (showPinnedOnly) {
            _showHeadOnly.value = false
            _showCrcOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
        } else if (!_showHeadOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onShowHeadOnlyChanged(showHeadOnly: Boolean) {
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
        _showHeadOnly.value = showHeadOnly
        if (showHeadOnly) {
            _showPinnedOnly.value = false
            _showCrcOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
        } else if (!_showPinnedOnly.value && !_showCrcOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onShowCrcOnlyChanged(showCrcOnly: Boolean) {
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
        _showCrcOnly.value = showCrcOnly
        if (showCrcOnly) {
            _searchQuery.value = ""
            _showHeadOnly.value = false
            _showPinnedOnly.value = false
            _showTeacherOnly.value = false
            _showAll.value = false
            _teacherClassFilter.value = emptyList()
        } else if (!_showHeadOnly.value && !_showPinnedOnly.value && !_showTeacherOnly.value) {
            _showAll.value = true
        }
    }

    fun onShowTeacherOnlyChanged(showTeacherOnly: Boolean) {
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
        _showTeacherOnly.value = showTeacherOnly
        if (showTeacherOnly) {
            _showHeadOnly.value = false
            _showPinnedOnly.value = false
            _showCrcOnly.value = false
            _showAll.value = false
        } else if (!_showHeadOnly.value && !_showPinnedOnly.value && !_showCrcOnly.value) {
            _showAll.value = true
        }
    }

    fun resetFilters() {
        _searchQuery.value = ""
        _teacherClassFilter.value = emptyList()
        _doubleHmHtFilter.value = false
        _duplicateContactFilter.value = false
        _withoutHmHtFilter.value = false
        _showPinnedOnly.value = false
        _showHeadOnly.value = true
        _showCrcOnly.value = false
        _showTeacherOnly.value = false
        _showAll.value = false
        _sortOrder.value = SortOrder.ALPHABETICAL
    }

    fun togglePin(teacher: Teacher) {
        viewModelScope.launch {
            repository.updateLocalTeacher(teacher.copy(isPinned = !teacher.isPinned))
        }
    }

    fun clearOperationState() {
        _operationState.value = OperationState.Idle
    }

    fun addTeacher(name: String, mobile: String, school: String, udise: String, type: String, head: Boolean) =
        addTeacher(name, mobile, school, udise, type, if (head) "HEAD" else "NO")

    fun addTeacher(name: String, mobile: String, school: String, udise: String, type: String, headStr: String) {
        _operationState.value = OperationState.Loading("Add Staff")
        viewModelScope.launch {
            try {
                val mobileLong = mobile.filter { it.isDigit() }.toLongOrNull() ?: 0L
                repository.addTeacher(name, mobileLong, school, udise, type, headStr)
                _operationState.value = OperationState.Success("Add Staff", "Staff added successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Add Staff", e.message ?: "Failed to add staff")
            }
        }
    }

    fun updateTeacher(id: String, name: String, mobile: String, school: String, udise: String, type: String, head: Boolean) =
        updateTeacher(id, name, mobile, school, udise, type, if (head) "HEAD" else "NO")

    fun updateTeacher(id: String, name: String, mobile: String, school: String, udise: String, type: String, headStr: String) {
        _operationState.value = OperationState.Loading("Update Staff")
        viewModelScope.launch {
            try {
                val mobileLong = mobile.filter { it.isDigit() }.toLongOrNull() ?: 0L
                repository.updateTeacher(id, name, mobileLong, school, udise, type, headStr)
                _operationState.value = OperationState.Success("Update Staff", "Staff updated successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Update Staff", e.message ?: "Failed to update staff")
            }
        }
    }

    fun deleteTeacher(id: String) {
        _operationState.value = OperationState.Loading("Delete Staff")
        viewModelScope.launch {
            try {
                repository.deleteTeacher(id)
                _operationState.value = OperationState.Success("Delete Staff", "Staff deleted successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Delete Staff", e.message ?: "Failed to delete staff")
            }
        }
    }

    fun updateCluster(clusterCode: String, taggedUdise: String) {
        _operationState.value = OperationState.Loading("Update Cluster")
        viewModelScope.launch {
            try {
                repository.updateCluster(clusterCode, taggedUdise)
                _operationState.value = OperationState.Success("Update Cluster", "Cluster updated successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Update Cluster", e.message ?: "Failed to update cluster")
            }
        }
    }

    suspend fun getTeacher(id: String): Teacher? {
        return repository.getTeacherById(id)
    }

    fun checkForUpdates(isManualCheck: Boolean = false) {
        viewModelScope.launch {
            if (isManualCheck) {
                _appUpdateStatus.value = AppUpdateStatus.Checking
            }
            val currentVersionCode = getInstalledVersionCode()
            val status = repository.checkAppUpdate(currentVersionCode)
            _appUpdateStatus.value = status
        }
    }

    fun startApkDownload(context: Context, apkUrl: String) {
        viewModelScope.launch {
            _isDownloading.value = true
            _downloadProgress.value = 0
            _downloadError.value = null

            val result = AppUpdateDownloader.downloadAndInstallApk(context, apkUrl) { progress ->
                _downloadProgress.value = progress
            }

            _isDownloading.value = false
            result.onFailure { error ->
                _downloadError.value = error.message ?: "Download failed"
            }
        }
    }

    fun dismissOptionalUpdate() {
        if (_appUpdateStatus.value is AppUpdateStatus.OptionalUpdateAvailable) {
            _appUpdateStatus.value = AppUpdateStatus.Idle
        }
    }

    fun getInstalledVersionCode(): Int {
        return try {
            val pInfo = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
        } catch (e: Exception) {
            1
        }
    }

    fun getInstalledVersionName(): String {
        return try {
            val pInfo = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
            pInfo.versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }
    }

    fun initialLoad() {
        viewModelScope.launch {
            checkForUpdates(isManualCheck = false)
            try {
                repository.reloadTeachers()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Initial load failed: ${e.message}")
            }
            try {
                if (schools.value.isEmpty()) {
                    repository.reloadSchools()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Initial school load failed: ${e.message}")
            }
            try {
                if (clusters.value.isEmpty()) {
                    repository.reloadClusters()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Initial cluster load failed: ${e.message}")
            }
        }
    }

    fun reloadAll() {
        viewModelScope.launch {
            try {
                _operationState.value = OperationState.Loading("Reload All")
                _uiState.value = TeacherListUiState.Loading
                repository.reloadTeachers()
                repository.reloadSchools()
                repository.reloadClusters()
                _uiState.value = TeacherListUiState.Idle
                _operationState.value = OperationState.Success("Reload All", "All data refreshed successfully")
            } catch (e: Exception) {
                _uiState.value = TeacherListUiState.Idle
                _operationState.value = OperationState.Error("Reload All", e.message ?: "Failed to reload data")
            }
        }
    }

    fun reloadTeachers() {
        viewModelScope.launch {
            try {
                _operationState.value = OperationState.Loading("Reload Staff")
                _uiState.value = TeacherListUiState.Loading
                repository.reloadTeachers()
                _uiState.value = TeacherListUiState.Idle
                _operationState.value = OperationState.Success("Reload Staff", "Data refreshed successfully")
            } catch (e: Exception) {
                _uiState.value = TeacherListUiState.Idle
                _operationState.value = OperationState.Error("Reload Staff", e.message ?: "Failed to reload staff")
            }
        }
    }

    fun reloadSchools() {
        viewModelScope.launch {
            try {
                _operationState.value = OperationState.Loading("Reload School")
                repository.reloadSchools()
                _operationState.value = OperationState.Success("Reload School", "School data refreshed successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Reload School", e.message ?: "Failed to reload schools")
            }
        }
    }

    private val _privateSchools = MutableStateFlow<List<School>>(emptyList())
    val privateSchools: StateFlow<List<School>> = _privateSchools.asStateFlow()

    private val _privateSchoolLoading = MutableStateFlow(false)
    val privateSchoolLoading: StateFlow<Boolean> = _privateSchoolLoading.asStateFlow()

    private val _privateSchoolError = MutableStateFlow<String?>(null)
    val privateSchoolError: StateFlow<String?> = _privateSchoolError.asStateFlow()

    fun loadPrivateSchools() {
        viewModelScope.launch {
            _privateSchoolLoading.value = true
            _privateSchoolError.value = null
            try {
                val list = repository.fetchPrivateSchools()
                _privateSchools.value = list
            } catch (e: Exception) {
                _privateSchoolError.value = e.message ?: "Failed to load private schools"
            } finally {
                _privateSchoolLoading.value = false
            }
        }
    }

    fun reloadClusters() {
        viewModelScope.launch {
            try {
                _operationState.value = OperationState.Loading("Reload Cluster")
                repository.reloadClusters()
                _operationState.value = OperationState.Success("Reload Cluster", "Cluster data refreshed successfully")
            } catch (e: Exception) {
                _operationState.value = OperationState.Error("Reload Cluster", e.message ?: "Failed to reload clusters")
            }
        }
    }

    fun toggleTeacherSelection(id: String) {
        val current = _selectedTeacherIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        _selectedTeacherIds.value = current
    }

    fun selectAllTeachers(ids: List<String>) {
        val current = _selectedTeacherIds.value.toMutableSet()
        current.addAll(ids)
        _selectedTeacherIds.value = current
    }

    fun deselectAllTeachers() {
        _selectedTeacherIds.value = emptySet()
    }

    fun removeSelectedTeacher(id: String) {
        val current = _selectedTeacherIds.value.toMutableSet()
        current.remove(id)
        _selectedTeacherIds.value = current
    }

    fun setSelectionMode(enabled: Boolean) {
        _isSelectionMode.value = enabled
    }

    fun setBulkWhatsAppMessage(message: String) {
        _bulkWhatsAppMessage.value = message
    }

    fun getSecurityCode(): String {
        return sharedPrefs.getString("security_code", "") ?: ""
    }

    fun saveSecurityCode(code: String) {
        val cleanCode = code.trim()
        sharedPrefs.edit { putString("security_code", cleanCode) }
        repository.updateSecurityCode(cleanCode)
    }

    fun verifySecurityCode(code: String, onResult: (Boolean, String) -> Unit) {
        val cleanCode = code.trim()
        viewModelScope.launch {
            val result = repository.verifySecurityCode(cleanCode)
            result.fold(
                onSuccess = { isValid ->
                    if (isValid) {
                        saveSecurityCode(cleanCode)
                        onResult(true, "Security code verified and saved successfully!")
                    } else {
                        onResult(false, "Invalid security code!")
                    }
                },
                onFailure = { error ->
                    onResult(false, error.message ?: "Verification failed")
                }
            )
        }
    }
}
