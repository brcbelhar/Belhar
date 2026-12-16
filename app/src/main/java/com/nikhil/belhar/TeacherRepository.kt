package com.nikhil.belhar

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface AppUpdateStatus {
    object Idle : AppUpdateStatus
    object Checking : AppUpdateStatus
    data class ForceUpdateRequired(val info: AppUpdateInfo) : AppUpdateStatus
    data class OptionalUpdateAvailable(val info: AppUpdateInfo) : AppUpdateStatus
    object UpToDate : AppUpdateStatus
    data class Error(val message: String) : AppUpdateStatus
}

class TeacherRepository(
    private val context: Context,
    private val teacherDao: TeacherDao = AppDatabase.getDatabase(context).teacherDao(),
    private val schoolDao: SchoolDao = AppDatabase.getDatabase(context).schoolDao(),
    private val clusterDao: ClusterDao = AppDatabase.getDatabase(context).clusterDao(),
    private var apiService: BelharApiService = Api.service,
    private val gitHubVersionService: GitHubVersionService = GitHubApi.service
) {
    private var securityCode: String = context.getSharedPreferences("belhar_prefs", Context.MODE_PRIVATE).getString("security_code", "")?.trim() ?: ""

    fun updateSecurityCode(code: String) {
        securityCode = code.trim()
    }

    private fun logError(tag: String, msg: String, tr: Throwable? = null) {
        try {
            Log.e(tag, msg, tr)
        } catch (e: Throwable) {
            // Safe fallback for unmocked Android Log in JVM unit tests
        }
    }

    suspend fun reloadTeachers() = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            throw Exception("No internet connection")
        }

        try {
            val oldTeachers = teacherDao.getAll().first()
            val pinnedTeacherKeys = oldTeachers.filter { it.isPinned }.map { "${it.id}_${it.udise}" }.toSet()
            
            val teacherList = mutableListOf<Teacher>()

            val response = apiService.fetchTeachers()
            if (response.RESULT == "SUCCESS") {
                val teachers = response.ALL_DATA.mapNotNull { item ->
                    parseTeacherItem(item, pinnedTeacherKeys)
                }
                teacherList.addAll(teachers)
            } else {
                logError("TeacherRepository", "API Result was not SUCCESS: ${response.MESSAGE}")
            }

            try {
                val exclamationResponse = apiService.fetchExclamationTeachers()
                if (exclamationResponse.RESULT == "SUCCESS") {
                    val exclamationTeachers = exclamationResponse.ALL_DATA.mapNotNull { item ->
                        parseTeacherItem(item, pinnedTeacherKeys, isExclamationSheet = true)
                    }
                    teacherList.addAll(exclamationTeachers)
                }
            } catch (e: Exception) {
                logError("TeacherRepository", "Exclamation teacher reload failed: ${e.message}", e)
            }

            try {
                val privateResponse = apiService.fetchPrivateTeachers()
                if (privateResponse.RESULT == "SUCCESS") {
                    val privateTeachers = privateResponse.ALL_DATA.mapNotNull { item ->
                        parseTeacherItem(item, pinnedTeacherKeys, isPrivateSheet = true)
                    }
                    teacherList.addAll(privateTeachers)
                }
            } catch (e: Exception) {
                logError("TeacherRepository", "Private teacher reload failed: ${e.message}", e)
            }

            if (teacherList.isNotEmpty() || response.RESULT == "SUCCESS") {
                teacherDao.deleteAll()
                teacherDao.insertAll(teacherList)
            } else {
                val currentTeachers = teacherDao.getAll().first()
                if (currentTeachers.isEmpty()) {
                    throw Exception(response.MESSAGE ?: "Failed to fetch data")
                }
            }
        } catch (e: Exception) {
            logError("TeacherRepository", "Reload failed: ${e.message}", e)
            val currentTeachers = teacherDao.getAll().first()
            if (currentTeachers.isEmpty()) {
                throw e
            }
        }
    }

    private fun parseTeacherItem(
        item: List<Any>,
        pinnedTeacherKeys: Set<String>,
        isPrivateSheet: Boolean = false,
        isExclamationSheet: Boolean = false
    ): Teacher? {
        if (item.size >= 8) {
            val mobile = Api.formatId(item[3]).filter { it.isDigit() }.toLongOrNull() ?: 0L
            val udise = Api.formatId(item[5])
            
            val headOfSchoolStr = item[7].toString().trim()
            val isHos = headOfSchoolStr.contains("HEAD", ignoreCase = true) || headOfSchoolStr.equals("YES", ignoreCase = true)
            val isFullHead = headOfSchoolStr.equals("HEAD", ignoreCase = true)
            
            val teacherId = Api.formatId(item[1])
            if (teacherId.isEmpty() || teacherId.equals("id", ignoreCase = true)) return null
            val rawClass = item[6].toString().trim()
            val teacherClass = when {
                isExclamationSheet -> {
                    val baseClass = if (rawClass.isBlank()) "!Teacher" else if (rawClass.startsWith("!Teacher", ignoreCase = true)) rawClass else "!Teacher:$rawClass"
                    if (headOfSchoolStr.contains("clerk", ignoreCase = true) && !baseClass.contains("clerk", ignoreCase = true)) {
                        "$baseClass:clerk"
                    } else {
                        baseClass
                    }
                }
                isPrivateSheet && (rawClass.isBlank() || rawClass.equals("Private", ignoreCase = true)) -> "Private"
                else -> rawClass
            }
            
            return Teacher(
                id = teacherId,
                name = item[2].toString(),
                mobile = mobile,
                schoolName = item[4].toString(),
                udise = udise,
                teacherClass = teacherClass,
                headOfSchool = isHos,
                isFullHead = isFullHead,
                isPinned = pinnedTeacherKeys.contains("${teacherId}_${udise}")
            )
        }
        return null
    }

    suspend fun reloadSchools() = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            throw Exception("No internet connection")
        }

        try {
            val response = apiService.fetchSchools()
            if (response.RESULT == "SUCCESS") {
                val schools = response.ALL_DATA.mapNotNull { item ->
                    if (item.size >= 3) {
                        val udise = Api.formatId(item[0])
                        if (udise.isEmpty() || udise.equals("udise", ignoreCase = true)) return@mapNotNull null
                        val code = if (item.size >= 4) Api.formatId(item[3]) else ""
                        val cluster = if (item.size >= 5) item[4].toString() else ""
                        val lat = if (item.size >= 6) item[5].toString().toDoubleOrNull() ?: 0.0 else 0.0
                        val lng = if (item.size >= 7) item[6].toString().toDoubleOrNull() ?: 0.0 else 0.0
                        School(
                            udise = udise,
                            schoolName = item[1].toString(),
                            schoolType = item[2].toString(),
                            clusterCode = code,
                            clusterName = cluster,
                            latitude = lat,
                            longitude = lng
                        )
                    } else null
                }.toMutableList()

                try {
                    val privateResponse = apiService.fetchPrivateSchools()
                    if (privateResponse.RESULT == "SUCCESS") {
                        val privateSchools = privateResponse.ALL_DATA.mapNotNull { item ->
                            if (item.size >= 2) {
                                val udise = Api.formatId(item[0])
                                if (udise.isEmpty() || udise.equals("udise", ignoreCase = true)) return@mapNotNull null
                                val rawType = if (item.size >= 3) item[2].toString().trim() else ""
                                val schoolType = if (rawType.isBlank()) "PRIVATE" else rawType
                                val code = if (item.size >= 4) Api.formatId(item[3]) else ""
                                val cluster = if (item.size >= 5) item[4].toString() else ""
                                val lat = if (item.size >= 6) item[5].toString().toDoubleOrNull() ?: 0.0 else 0.0
                                val lng = if (item.size >= 7) item[6].toString().toDoubleOrNull() ?: 0.0 else 0.0
                                School(
                                    udise = udise,
                                    schoolName = item[1].toString(),
                                    schoolType = schoolType,
                                    clusterCode = code,
                                    clusterName = cluster,
                                    latitude = lat,
                                    longitude = lng
                                )
                            } else null
                        }
                        schools.addAll(privateSchools)
                    }
                } catch (e: Exception) {
                    logError("TeacherRepository", "Private school reload failed: ${e.message}", e)
                }

                schoolDao.deleteAll()
                schoolDao.insertAll(schools)
            } else {
                logError("TeacherRepository", "API Result was not SUCCESS: ${response.MESSAGE}")
                throw Exception(response.MESSAGE ?: "Failed to fetch school data")
            }
        } catch (e: Exception) {
            logError("TeacherRepository", "School reload failed: ${e.message}", e)
            throw e
        }
    }

    suspend fun fetchPrivateSchools(): List<School> = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            throw Exception("No internet connection")
        }
        val response = apiService.fetchPrivateSchools()
        if (response.RESULT == "SUCCESS") {
            response.ALL_DATA.mapNotNull { item ->
                if (item.size >= 2) {
                    val udise = Api.formatId(item[0])
                    if (udise.isEmpty() || udise.equals("udise", ignoreCase = true)) return@mapNotNull null
                    val rawType = if (item.size >= 3) item[2].toString().trim() else ""
                    val schoolType = if (rawType.isBlank()) "PRIVATE" else rawType
                    val code = if (item.size >= 4) Api.formatId(item[3]) else ""
                    val cluster = if (item.size >= 5) item[4].toString() else ""
                    val lat = if (item.size >= 6) item[5].toString().toDoubleOrNull() ?: 0.0 else 0.0
                    val lng = if (item.size >= 7) item[6].toString().toDoubleOrNull() ?: 0.0 else 0.0
                    School(
                        udise = udise,
                        schoolName = item[1].toString(),
                        schoolType = schoolType,
                        clusterCode = code,
                        clusterName = cluster,
                        latitude = lat,
                        longitude = lng
                    )
                } else null
            }
        } else {
            throw Exception(response.MESSAGE ?: "Failed to fetch private schools")
        }
    }

    suspend fun reloadClusters() = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            throw Exception("No internet connection")
        }

        try {
            val response = apiService.fetchClusters()
            if (response.RESULT == "SUCCESS") {
                val clusters = response.ALL_DATA.mapNotNull { item ->
                    if (item.isNotEmpty()) {
                        val code = Api.formatId(item[0])
                        val name = if (item.size >= 2) item[1].toString() else code
                        val rawUdise = if (item.size >= 3) item[2] else null
                        val udiseFormatted = Api.formatId(rawUdise)
                        val type = if (item.size >= 3 && udiseFormatted.isEmpty()) item[2].toString() else ""
                        if (code.isNotEmpty()) Cluster(
                            clusterCode = code,
                            clusterName = name,
                            clusterType = type,
                            taggedUdise = udiseFormatted
                        ) else null
                    } else null
                }
                clusterDao.deleteAll()
                clusterDao.insertAll(clusters)
            } else {
                logError("TeacherRepository", "API Result was not SUCCESS: ${response.MESSAGE}")
                throw Exception(response.MESSAGE ?: "Failed to fetch cluster data")
            }
        } catch (e: Exception) {
            logError("TeacherRepository", "Cluster reload failed: ${e.message}", e)
            throw e
        }
    }

    suspend fun addTeacher(name: String, mobile: Long, school: String, udise: String, type: String, head: Boolean) =
        addTeacher(name, mobile, school, udise, type, if (head) "HEAD" else "Teacher")

    suspend fun addTeacher(name: String, mobile: Long, school: String, udise: String, type: String, headStr: String) = withContext(Dispatchers.IO) {
        val cleanUdise = Api.formatId(udise)
        val isHos = headStr.contains("HEAD", ignoreCase = true) || headStr.equals("YES", ignoreCase = true)
        val isFullHead = headStr.equals("HEAD", ignoreCase = true)
        if (isHos) {
            ensureSingleHeadOfSchool(cleanUdise, null)
        }
        val isPrivate = type.equals("Private", ignoreCase = true)
        val isNotTeacher = type.startsWith("!Teacher", ignoreCase = true) || type.contains("!Teacher", ignoreCase = true)
        val apiType = when {
            isPrivate -> ""
            isNotTeacher -> type.removePrefix("!Teacher:").removePrefix("!Teacher").removePrefix(":").trim()
            else -> type
        }
        val apiHeadStr = if (!isNotTeacher && (headStr.equals("NO", ignoreCase = true) || headStr.isBlank())) "Teacher" else headStr
        val response = if (isNotTeacher) {
            apiService.addNotTeacher(securityCode, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        } else if (isPrivate) {
            apiService.addPrivateTeacher(securityCode, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        } else {
            apiService.addTeacher(securityCode, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        }
        if (response.RESULT == "SUCCESS") {
            // Update local DB immediately
            val newId = Api.formatId(response.ID)
            if (newId.isNotEmpty()) {
                val localType = if (isNotTeacher && headStr.contains("clerk", ignoreCase = true) && !type.contains("clerk", ignoreCase = true)) "$type:clerk" else type
                teacherDao.insertAll(listOf(Teacher(
                    id = newId,
                    name = name,
                    mobile = mobile,
                    schoolName = school,
                    udise = cleanUdise,
                    teacherClass = localType,
                    headOfSchool = isHos,
                    isFullHead = isFullHead,
                    isPinned = false
                )))
            }
            try {
                reloadTeachers()
            } catch (e: Exception) {
                logError("TeacherRepository", "Failed to reload teachers after add: ${e.message}", e)
            }
        } else {
            throw Exception(response.MESSAGE ?: "Failed to add staff")
        }
    }

    suspend fun updateTeacher(id: String, name: String, mobile: Long, school: String, udise: String, type: String, head: Boolean) =
        updateTeacher(id, name, mobile, school, udise, type, if (head) "HEAD" else "Teacher")

    suspend fun updateTeacher(id: String, name: String, mobile: Long, school: String, udise: String, type: String, headStr: String) = withContext(Dispatchers.IO) {
        val cleanUdise = Api.formatId(udise)
        val isHos = headStr.contains("HEAD", ignoreCase = true) || headStr.equals("YES", ignoreCase = true)
        val isFullHead = headStr.equals("HEAD", ignoreCase = true)
        if (isHos) {
            ensureSingleHeadOfSchool(cleanUdise, id)
        }
        val isPrivate = type.equals("Private", ignoreCase = true)
        val isNotTeacher = type.startsWith("!Teacher", ignoreCase = true) || type.contains("!Teacher", ignoreCase = true)
        val apiType = when {
            isPrivate -> ""
            isNotTeacher -> type.removePrefix("!Teacher:").removePrefix("!Teacher").removePrefix(":").trim()
            else -> type
        }
        val apiHeadStr = if (!isNotTeacher && (headStr.equals("NO", ignoreCase = true) || headStr.isBlank())) "Teacher" else headStr
        val response = if (isNotTeacher) {
            apiService.updateNotTeacher(securityCode, id, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        } else if (isPrivate) {
            apiService.updatePrivateTeacher(securityCode, id, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        } else {
            apiService.updateTeacher(securityCode, id, name, mobile, school, cleanUdise, apiType, apiHeadStr)
        }
        if (response.RESULT == "SUCCESS") {
            // Update local DB immediately with upsert (delete stale UDISE primary key if changed)
            val existing = teacherDao.getById(id, cleanUdise) ?: teacherDao.getById(id)
            if (existing != null && existing.udise != cleanUdise) {
                teacherDao.deleteById(existing.id, existing.udise)
            }
            val localType = if (isNotTeacher && headStr.contains("clerk", ignoreCase = true) && !type.contains("clerk", ignoreCase = true)) "$type:clerk" else type
            val updatedTeacher = Teacher(
                id = id,
                name = name,
                mobile = mobile,
                schoolName = school,
                udise = cleanUdise,
                teacherClass = localType,
                headOfSchool = isHos,
                isFullHead = isFullHead,
                isPinned = existing?.isPinned ?: false
            )
            teacherDao.insertAll(listOf(updatedTeacher))

            try {
                reloadTeachers()
            } catch (e: Exception) {
                logError("TeacherRepository", "Failed to reload teachers after update: ${e.message}", e)
            }
        } else {
            throw Exception(response.MESSAGE ?: "Failed to update staff")
        }
    }

    private suspend fun ensureSingleHeadOfSchool(udise: String, currentTeacherId: String?) = withContext(Dispatchers.IO) {
        val teachersInSchool = teacherDao.getByUdise(udise)
        teachersInSchool.forEach { existingTeacher ->
            if (existingTeacher.headOfSchool && existingTeacher.id != currentTeacherId) {
                try {
                    // Update server
                    val isPrivate = existingTeacher.teacherClass.equals("Private", ignoreCase = true)
                    val isNotTeacher = existingTeacher.teacherClass.startsWith("!Teacher", ignoreCase = true) || existingTeacher.teacherClass.contains("!Teacher", ignoreCase = true)
                    val apiType = when {
                        isPrivate -> ""
                        isNotTeacher -> existingTeacher.teacherClass.removePrefix("!Teacher:").removePrefix("!Teacher").removePrefix(":").trim()
                        else -> existingTeacher.teacherClass
                    }
                    if (isNotTeacher) {
                        val notTeacherHead = if (existingTeacher.teacherClass.contains("clerk", ignoreCase = true)) "Clerk" else "Shiksha Sevak"
                        apiService.updateNotTeacher(
                            code = securityCode,
                            id = existingTeacher.id,
                            name = existingTeacher.name,
                            mobile = existingTeacher.mobile,
                            school = existingTeacher.schoolName,
                            udise = existingTeacher.udise,
                            type = apiType,
                            head = notTeacherHead
                        )
                    } else if (isPrivate) {
                        apiService.updatePrivateTeacher(
                            code = securityCode,
                            id = existingTeacher.id,
                            name = existingTeacher.name,
                            mobile = existingTeacher.mobile,
                            school = existingTeacher.schoolName,
                            udise = existingTeacher.udise,
                            type = apiType,
                            head = "Teacher"
                        )
                    } else {
                        apiService.updateTeacher(
                            code = securityCode,
                            id = existingTeacher.id,
                            name = existingTeacher.name,
                            mobile = existingTeacher.mobile,
                            school = existingTeacher.schoolName,
                            udise = existingTeacher.udise,
                            type = apiType,
                            head = "Teacher"
                        )
                    }
                    // Update local
                    teacherDao.update(existingTeacher.copy(headOfSchool = false, isFullHead = false))
                } catch (e: Exception) {
                    logError("TeacherRepository", "Failed to clear HM for ${existingTeacher.name}", e)
                }
            }
        }
    }

    suspend fun deleteTeacher(id: String, udise: String = "") = withContext(Dispatchers.IO) {
        val existing = if (udise.isNotEmpty()) teacherDao.getById(id, udise) ?: teacherDao.getById(id) else teacherDao.getById(id)
        val isPrivate = existing?.teacherClass?.equals("Private", ignoreCase = true) == true
        val isNotTeacher = existing?.teacherClass?.startsWith("!Teacher", ignoreCase = true) == true || existing?.teacherClass?.contains("!Teacher", ignoreCase = true) == true
        val response = if (isNotTeacher) {
            apiService.deleteNotTeacher(securityCode, id)
        } else if (isPrivate) {
            apiService.deletePrivateTeacher(securityCode, id)
        } else {
            apiService.deleteTeacher(securityCode, id)
        }
        if (response.RESULT == "SUCCESS") {
            if (udise.isNotEmpty()) {
                teacherDao.deleteById(id, udise)
            } else {
                teacherDao.deleteById(id)
            }
            try {
                reloadTeachers()
            } catch (e: Exception) {
                logError("TeacherRepository", "Failed to reload teachers after delete: ${e.message}", e)
            }
        } else {
            throw Exception(response.MESSAGE ?: "Failed to delete staff")
        }
    }

    suspend fun updateCluster(clusterCode: String, taggedUdise: String) = withContext(Dispatchers.IO) {
        val response = apiService.updateCluster(
            securityCode = securityCode,
            clusterCode = clusterCode,
            taggedUdise = taggedUdise
        )
        if (response.RESULT == "SUCCESS") {
            reloadClusters()
        } else {
            throw Exception(response.MESSAGE ?: "Failed to update cluster")
        }
    }

    suspend fun verifySecurityCode(codeToTest: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            return@withContext Result.failure(Exception("No internet connection"))
        }
        val cleanCode = codeToTest.trim()
        if (cleanCode.isEmpty()) {
            return@withContext Result.failure(Exception("Security code cannot be empty"))
        }
        try {
            val response = apiService.updateCluster(
                securityCode = cleanCode,
                clusterCode = "VERIFY_CHECK",
                taggedUdise = ""
            )
            val msg = response.MESSAGE ?: ""
            if (msg.contains("INVALID SECURITY CODE", ignoreCase = true)) {
                Result.success(false)
            } else {
                Result.success(true)
            }
        } catch (e: Exception) {
            val errorMsg = e.message ?: ""
            if (errorMsg.contains("INVALID SECURITY CODE", ignoreCase = true)) {
                Result.success(false)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getTeacherById(id: String, udise: String = ""): Teacher? = withContext(Dispatchers.IO) {
        if (udise.isNotEmpty()) {
            teacherDao.getById(id, udise) ?: teacherDao.getById(id)
        } else {
            teacherDao.getById(id)
        }
    }

    fun getAllTeachers() = teacherDao.getAll()

    fun getAllSchools() = schoolDao.getAll()

    fun getAllClusters() = clusterDao.getAll()

    suspend fun updateLocalTeacher(teacher: Teacher) = withContext(Dispatchers.IO) {
        teacherDao.update(teacher)
    }

    suspend fun checkAppUpdate(installedVersionCode: Int): AppUpdateStatus = withContext(Dispatchers.IO) {
        if (!NetworkUtils.isNetworkAvailable(context)) {
            return@withContext AppUpdateStatus.Idle
        }
        return@withContext try {
            val config = try {
                gitHubVersionService.fetchVersionConfigMaster()
            } catch (e: Exception) {
                try {
                    gitHubVersionService.fetchVersionConfigMain()
                } catch (e2: Exception) {
                    throw e
                }
            }
            val latestCode = config.latestVersionCode
            val minCode = config.minVersionCode
            val isForce = config.forceUpdate || (installedVersionCode < minCode)

            val info = AppUpdateInfo(
                latestVersionCode = if (latestCode > 0) latestCode else installedVersionCode,
                latestVersionName = config.latestVersionName,
                minRequiredVersionCode = minCode,
                forceUpdate = isForce,
                apkUrl = config.apkUrl.ifEmpty { "https://raw.githubusercontent.com/brcbelhar/Belhar/master/update/app-release.apk" },
                updateTitle = config.updateTitle ?: if (isForce) "Mandatory App Update Required" else "New App Update Available",
                updateMessage = config.updateMessage ?: if (isForce) "A required update (v${config.latestVersionName}) is available. Please update to continue using Belhar." else "A new version (v${config.latestVersionName}) of Belhar is available. Would you like to update now?",
                releaseNotes = config.releaseNotes ?: ""
            )

            when {
                installedVersionCode < minCode || (installedVersionCode < info.latestVersionCode && info.forceUpdate) -> {
                    AppUpdateStatus.ForceUpdateRequired(info)
                }
                installedVersionCode < info.latestVersionCode -> {
                    AppUpdateStatus.OptionalUpdateAvailable(info)
                }
                else -> {
                    AppUpdateStatus.UpToDate
                }
            }
        } catch (e: Exception) {
            logError("TeacherRepository", "GitHub version check failed: ${e.message}", e)
            val msg = e.message ?: ""
            val userMsg = if (msg.contains("404", ignoreCase = true)) {
                "Repository file not found on GitHub. (Ensure version.json is pushed to GitHub & Repository is Public)"
            } else {
                msg
            }
            AppUpdateStatus.Error(userMsg)
        }
    }
}
