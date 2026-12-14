package com.nikhil.belhar.call

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CallLog as AndroidCallLog
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.nikhil.belhar.AppDatabase
import com.nikhil.belhar.R
import com.nikhil.belhar.Teacher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class CallReceiver : BroadcastReceiver() {

    companion object {
        private val job = SupervisorJob()
        private val scope = CoroutineScope(Dispatchers.Main + job)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        Log.d("CallReceiver", "onReceive: action=$action")

        scope.launch {
            try {
                if (action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
                    val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                    @Suppress("DEPRECATION")
                    val incomingNumber = if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                         intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    } else null
                    
                    Log.d("CallReceiver", "PHONE_STATE: state=$stateStr, number=${incomingNumber ?: "NULL"}")
                    handleStateChange(appContext, stateStr, incomingNumber)
                } else if (action == Intent.ACTION_NEW_OUTGOING_CALL) {
                    @Suppress("DEPRECATION")
                    val outgoingNumber = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)
                    Log.d("CallReceiver", "NEW_OUTGOING_CALL: number=${outgoingNumber ?: "NULL"}")
                    CallStateProcessor.processOutgoingCall(outgoingNumber)
                }
            } catch (e: Exception) {
                Log.e("CallReceiver", "Error in onReceive", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleStateChange(context: Context, stateStr: String?, incomingNumber: String?) {
        if (stateStr != null) {
            val state = when (stateStr) {
                TelephonyManager.EXTRA_STATE_RINGING -> TelephonyManager.CALL_STATE_RINGING
                TelephonyManager.EXTRA_STATE_OFFHOOK -> TelephonyManager.CALL_STATE_OFFHOOK
                TelephonyManager.EXTRA_STATE_IDLE -> TelephonyManager.CALL_STATE_IDLE
                else -> -1
            }
            if (state != -1) {
                CallStateProcessor.getInstance(context).processStateChange(state, incomingNumber)
            }
        }
    }
}

internal class CallStateProcessor private constructor(private val context: Context) {

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: CallStateProcessor? = null

        fun getInstance(context: Context): CallStateProcessor {
            return INSTANCE ?: synchronized(this) {
                val instance = CallStateProcessor(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }

        private var lastCallState: Int = -1
        private var lastCallTime: Long = 0
        private var currentIncomingNumber: String? = null
        private var currentOutgoingNumber: String? = null
        private var isCallLogged: Boolean = false
        private var isIncoming: Boolean = false
        private var isOutgoing: Boolean = false

        fun processOutgoingCall(number: String?) {
            if (number != null) {
                currentOutgoingNumber = number
                isOutgoing = true
                isIncoming = false
                Log.d("CallReceiver", "Outgoing call identified: $number")
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    suspend fun processStateChange(state: Int, incomingNumber: String?) {
        val previousNumber = currentIncomingNumber
        if (incomingNumber != null) {
            currentIncomingNumber = incomingNumber
        }
        
        // Priority to outgoing number if we know we are in an outgoing flow
        val numberToUse = if (isOutgoing) currentOutgoingNumber else currentIncomingNumber
        val currentTime = System.currentTimeMillis()

        // Filter redundant updates but allow updates if number finally arrives
        val isSameState = state == lastCallState
        val isTimeDebounced = (currentTime - lastCallTime) < 500
        val numberJustArrived = previousNumber == null && numberToUse != null

        if (isSameState && isTimeDebounced && !numberJustArrived) {
            return
        }
        
        lastCallState = state
        lastCallTime = currentTime

        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                isCallLogged = false
                isIncoming = true
                isOutgoing = false
                Log.d("CallReceiver", "RINGING: number=$numberToUse")
                
                var finalNumber = numberToUse
                if (finalNumber == null) {
                    finalNumber = getNumberFromCallLog(context)
                    currentIncomingNumber = finalNumber
                }
                
                showCallerId(context, finalNumber)
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                Log.d("CallReceiver", "OFFHOOK: isOutgoing=$isOutgoing, number=$numberToUse")
                
                // For Outgoing: Show ID when the call starts
                if (isOutgoing && numberToUse != null) {
                    showCallerId(context, numberToUse)
                }

                // Log received calls
                if (isIncoming && !isCallLogged && numberToUse != null) {
                    val teacher = findTeacherByNumber(context, numberToUse)
                    if (teacher != null) {
                        CallLogRepository.getInstance(context).logCall(teacher, "INCOMING")
                        isCallLogged = true
                    }
                }
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                Log.d("CallReceiver", "IDLE: cleaning up")
                context.stopService(Intent(context, CallerIdService::class.java))
                
                val wasIncoming = isIncoming
                cleanupState()

                if (wasIncoming) {
                    delay(1500)
                    checkLastCallForMissed(context)
                }
            }
        }
    }

    private fun cleanupState() {
        lastCallState = TelephonyManager.CALL_STATE_IDLE
        currentIncomingNumber = null
        currentOutgoingNumber = null
        isIncoming = false
        isOutgoing = false
        isCallLogged = false
    }

    private fun getNumberFromCallLog(context: Context): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        
        val projection = arrayOf(AndroidCallLog.Calls.NUMBER, AndroidCallLog.Calls.DATE)
        val sortOrder = "${AndroidCallLog.Calls.DATE} DESC"
        
        return try {
            context.contentResolver.query(
                AndroidCallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val number = cursor.getString(cursor.getColumnIndexOrThrow(AndroidCallLog.Calls.NUMBER))
                    val date = cursor.getLong(cursor.getColumnIndexOrThrow(AndroidCallLog.Calls.DATE))
                    if (System.currentTimeMillis() - date < 10000) number else null
                } else null
            }
        } catch (e: Exception) {
            Log.e("CallReceiver", "Error querying CallLog fallback", e)
            null
        }
    }



    private fun showCallerId(context: Context, phoneNumber: String?) {
        if (phoneNumber == null) return

        scope.launch {
            val teacher = findTeacherByNumber(context, phoneNumber)
            if (teacher != null) {
                Log.d("CallReceiver", "Teacher found: ${teacher.name}. Starting CallerIdService.")
                val serviceIntent = Intent(context, CallerIdService::class.java).apply {
                    putExtra("callerName", teacher.name)
                    putExtra("schoolName", teacher.schoolName)
                    putExtra("headOfSchool", if (teacher.headOfSchool) "YES" else "NO")
                    putExtra("mobileNumber", teacher.mobile.toString())
                }
                
                withContext(Dispatchers.Main) {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(serviceIntent)
                        } else {
                            context.startService(serviceIntent)
                        }
                    } catch (e: Exception) {
                        Log.e("CallReceiver", "Failed to start CallerIdService", e)
                    }
                }
            }
        }
    }

    private suspend fun findTeacherByNumber(context: Context, phoneNumber: String): Teacher? = withContext(Dispatchers.IO) {
        val teacherDao = AppDatabase.getDatabase(context).teacherDao()
        val digitsOnly = phoneNumber.filter { it.isDigit() }
        val normalizedNumber = digitsOnly.takeLast(10).toLongOrNull() ?: 0L
        teacherDao.getByMobile(normalizedNumber)
    }

    @SuppressLint("MissingPermission")
    private suspend fun checkLastCallForMissed(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val contentResolver = context.contentResolver
        val projection = arrayOf(
            AndroidCallLog.Calls.NUMBER,
            AndroidCallLog.Calls.TYPE,
            AndroidCallLog.Calls.DATE
        )
        val limitedUri = AndroidCallLog.Calls.CONTENT_URI.buildUpon()
            .appendQueryParameter("limit", "5")
            .build()
        
        withContext(Dispatchers.IO) {
            contentResolver.query(
                limitedUri,
                projection,
                null,
                null,
                AndroidCallLog.Calls.DATE + " DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getInt(c.getColumnIndexOrThrow(AndroidCallLog.Calls.TYPE))
                    val callDate = c.getLong(c.getColumnIndexOrThrow(AndroidCallLog.Calls.DATE))
                    val isRecent = (System.currentTimeMillis() - callDate) < 10000 

                    if ((type == AndroidCallLog.Calls.MISSED_TYPE || type == AndroidCallLog.Calls.REJECTED_TYPE) && isRecent) {
                        val number = c.getString(c.getColumnIndexOrThrow(AndroidCallLog.Calls.NUMBER))
                        val teacher = findTeacherByNumber(context, number)

                        if (teacher != null) {
                            CallLogRepository.getInstance(context).logCall(teacher, "MISSED", callDate)
                            showMissedCallNotification(context, teacher)
                            break
                        }
                    }
                }
            }
        }
    }

    private suspend fun showMissedCallNotification(context: Context, teacher: Teacher) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "MissedCallChannel"

        val channel = NotificationChannel(channelId, "Missed Calls", NotificationManager.IMPORTANCE_HIGH)
        notificationManager.createNotificationChannel(channel)

        val intent = Intent(context, LogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfTodayMillis = calendar.timeInMillis

        val normalizedNumber = teacher.mobile.toString().takeLast(10)
        val missedCalls = withContext(Dispatchers.IO) {
            CallDatabase.getDatabase(context).callLogDao().getMissedCalls(teacher.mobile.toString(), normalizedNumber, startOfTodayMillis)
        }
        val count = missedCalls.size

        val user = Person.Builder().setName(teacher.name).build()
        val messagingStyle = NotificationCompat.MessagingStyle(user)
            .setConversationTitle("Missed Calls")
            .setGroupConversation(false)

        for (call in missedCalls) {
            messagingStyle.addMessage("Missed call", call.callTime, user)
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (count > 1) "$count Missed Calls" else "Missed Call")
            .setContentText("${teacher.name} - ${teacher.schoolName}")
            .setStyle(messagingStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setNumber(count)
            .build()

        notificationManager.notify(teacher.mobile.hashCode(), notification)
    }
}
