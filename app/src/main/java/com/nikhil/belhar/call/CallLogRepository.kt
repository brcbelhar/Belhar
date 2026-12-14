package com.nikhil.belhar.call

import android.annotation.SuppressLint
import android.content.Context
import android.provider.CallLog.Calls
import android.util.Log
import com.nikhil.belhar.AppDatabase
import com.nikhil.belhar.Teacher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class CallLogRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private var lastFetchTime: Long = 0

    companion object {
        private const val TAG = "CallLogRepository"
        
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: CallLogRepository? = null

        fun getInstance(context: Context): CallLogRepository {
            return INSTANCE ?: synchronized(this) {
                val instance = CallLogRepository(context)
                INSTANCE = instance
                instance
            }
        }

        private val CACHE_DURATION = TimeUnit.MINUTES.toMillis(5)
    }

    private fun normalize(number: String): String {
        return number.filter { it.isDigit() }.takeLast(10)
    }

    suspend fun fetchAndCacheCallLogs(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - lastFetchTime < CACHE_DURATION) {
            return 
        }

        withContext(Dispatchers.IO) {
            try {
                val callDatabase = CallDatabase.getDatabase(appContext)
                val teacherDao = AppDatabase.getDatabase(appContext).teacherDao()
                val callLogDao = callDatabase.callLogDao()

                val latestTimestamp = if (force) 0L else callLogDao.getLatestCallTimestamp() ?: 0L
                // Fetch up to 7 days if empty, otherwise from latest
                val fetchSince = if (latestTimestamp == 0L) {
                    System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
                } else {
                    latestTimestamp - TimeUnit.MINUTES.toMillis(30) // Overlap to catch late system updates
                }
                
                val selection = "${Calls.DATE} > ?"
                val selectionArgs = arrayOf(fetchSince.toString())

                val cursor = appContext.contentResolver.query(
                    Calls.CONTENT_URI,
                    null,
                    selection,
                    selectionArgs,
                    "${Calls.DATE} DESC"
                )

                cursor?.use { currentCursor ->
                    val numberIdx = currentCursor.getColumnIndex(Calls.NUMBER)
                    val dateIdx = currentCursor.getColumnIndex(Calls.DATE)
                    val typeIdx = currentCursor.getColumnIndex(Calls.TYPE)
                    val durationIdx = currentCursor.getColumnIndex(Calls.DURATION)

                    while (currentCursor.moveToNext()) {
                        val rawNumber = currentCursor.getString(numberIdx) ?: continue
                        val date = currentCursor.getLong(dateIdx)
                        val type = currentCursor.getInt(typeIdx)
                        val duration = if (durationIdx != -1) currentCursor.getInt(durationIdx) else 0

                        val callType = when (type) {
                            Calls.OUTGOING_TYPE -> "OUTGOING"
                            Calls.INCOMING_TYPE -> "INCOMING"
                            Calls.MISSED_TYPE -> "MISSED"
                            Calls.REJECTED_TYPE -> "MISSED"
                            else -> continue
                        }

                        val normalized = normalize(rawNumber)
                        
                        // DE-DUPLICATION CHECK:
                        // Check if we already have a manual log for this call within a 15-second window
                        val timeWindow = 15000L
                        val existing = callLogDao.findSimilar(normalized, callType, date - timeWindow, date + timeWindow)
                        
                        if (existing == null) {
                            val teacher = teacherDao.getByMobile(normalized.toLongOrNull() ?: 0L)
                            if (teacher != null) {
                                callLogDao.insert(CallLog(
                                    teacherName = teacher.name,
                                    teacherMobile = normalized,
                                    callTime = date,
                                    schoolName = teacher.schoolName,
                                    udise = teacher.udise,
                                    headOfSchool = teacher.headOfSchool,
                                    callType = callType,
                                    teacherClass = teacher.teacherClass,
                                    teacherId = teacher.id,
                                    duration = duration
                                ))
                            }
                        }
                    }
                }
                lastFetchTime = System.currentTimeMillis()
                Log.d(TAG, "Call logs synced and de-duplicated")
                
                // Cleanup logs older than 30 days
                val thirtyDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
                callLogDao.deleteOlderThan(thirtyDaysAgo)
            } catch (e: Exception) {
                Log.e(TAG, "Sync failed", e)
            }
        }
    }

    suspend fun logCall(teacher: Teacher, type: String = "OUTGOING", timestamp: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.IO) {
            try {
                val callLogDao = CallDatabase.getDatabase(appContext).callLogDao()
                // Before manual log, check if it already exists (unlikely but safe)
                callLogDao.insert(CallLog(
                    teacherName = teacher.name,
                    teacherMobile = normalize(teacher.mobile.toString()),
                    callTime = timestamp,
                    schoolName = teacher.schoolName,
                    udise = teacher.udise,
                    headOfSchool = teacher.headOfSchool,
                    callType = type,
                    teacherClass = teacher.teacherClass,
                    teacherId = teacher.id
                ))
            } catch (e: Exception) {
                Log.e(TAG, "Manual log failed", e)
            }
        }
    }
}
