package com.sanchit.streakmates.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

object AlarmHelper {

    fun dueDateToMillis(dueText: String): Long? {
        val clean = dueText.trim()
        if (clean.isEmpty()) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                isLenient = false
            }
            val dateTime = if (clean.contains(" ")) clean else "$clean 23:59"
            fmt.parse(dateTime)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun scheduleReminder(
        context: Context,
        taskId: String,
        taskTitle: String,
        dueDate: String,
        minutesBefore: Int,
        groupCode: String = ""
    ) {
        if (minutesBefore <= 0) {
            cancelReminder(context, taskId)
            return
        }

        val now = System.currentTimeMillis()
        val deadlineMs = dueDateToMillis(dueDate) ?: return
        if (deadlineMs <= now) return

        val alertMs = deadlineMs - TimeUnit.MINUTES.toMillis(minutesBefore.toLong())
        val triggerAt = if (alertMs > now) alertMs else now + 2000L
        val remainingMins = if (alertMs > now) {
            minutesBefore
        } else {
            TimeUnit.MILLISECONDS.toMinutes(deadlineMs - now).toInt().coerceAtLeast(1)
        }

        val requestCode = taskId.hashCode()
        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER
            putExtra("taskTitle", taskTitle)
            putExtra("minutesBefore", remainingMins)
            putExtra("notifId", requestCode)
            putExtra("taskId", taskId)
            putExtra("groupCode", groupCode)
        }

        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }

        if (exactAllowed) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }

        context.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE).edit()
            .putString(taskId, "$taskTitle|$dueDate|$minutesBefore|$groupCode")
            .apply()
    }

    fun snoozeReminder(
        context: Context,
        taskId: String,
        taskTitle: String,
        groupCode: String,
        minutes: Int = 10
    ) {
        val triggerAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutes.toLong())
        scheduleSnoozeAt(context, taskId, taskTitle, groupCode, triggerAt)
        context.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE).edit()
            .putLong("snooze:$taskId", triggerAt)
            .apply()
    }

    fun scheduleSnoozeAt(
        context: Context,
        taskId: String,
        taskTitle: String,
        groupCode: String,
        triggerAt: Long
    ) {
        if (triggerAt <= System.currentTimeMillis()) return

        val requestCode = taskId.hashCode()
        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER
            putExtra("taskTitle", taskTitle)
            putExtra("minutesBefore", 10)
            putExtra("notifId", requestCode)
            putExtra("taskId", taskId)
            putExtra("groupCode", groupCode)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
        if (exactAllowed) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancelReminder(context: Context, taskId: String) {
        val requestCode = taskId.hashCode()
        val cancelIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            cancelIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            manager.cancel(pending)
            pending.cancel()
        }
        AlarmPlayer.stop(context, requestCode)

        context.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE).edit()
            .remove(taskId)
            .remove("snooze:$taskId")
            .apply()
    }

}

