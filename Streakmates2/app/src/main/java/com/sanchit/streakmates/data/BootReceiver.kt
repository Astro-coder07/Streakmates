package com.sanchit.streakmates.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE)
        val storedValues = prefs.all.toMap()
        for ((taskId, value) in storedValues) {
            if (taskId.startsWith("snooze:")) {
                val snoozedTaskId = taskId.removePrefix("snooze:")
                val triggerAt = value as? Long ?: continue
                val parts = prefs.getString(snoozedTaskId, null)?.split("|") ?: continue
                if (parts.size >= 3 && triggerAt > System.currentTimeMillis()) {
                    AlarmHelper.scheduleSnoozeAt(
                        context = context,
                        taskId = snoozedTaskId,
                        taskTitle = parts[0],
                        groupCode = parts.getOrElse(3) { "" },
                        triggerAt = triggerAt
                    )
                } else if (triggerAt <= System.currentTimeMillis()) {
                    prefs.edit().remove(taskId).apply()
                }
                continue
            }

            val parts = (value as? String)?.split("|") ?: continue
            if (parts.size >= 3) {
                val title = parts[0]
                val due = parts[1]
                val mins = parts[2].toIntOrNull() ?: continue
                val groupCode = parts.getOrElse(3) { "" }
                AlarmHelper.scheduleReminder(
                    context = context,
                    taskId = taskId,
                    taskTitle = title,
                    dueDate = due,
                    minutesBefore = mins,
                    groupCode = groupCode
                )
            }
        }
    }
}
