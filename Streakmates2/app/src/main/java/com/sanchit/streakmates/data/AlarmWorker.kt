package com.sanchit.streakmates.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.sanchit.streakmates.R

object AlarmPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable { stopAll() }

    fun start(context: Context) {
        stopAll()
        val appCtx = context.applicationContext

        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            mediaPlayer = MediaPlayer().apply {
                setDataSource(appCtx, alarmUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
        }

        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0, 600, 400, 600, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }

        handler.postDelayed(autoStopRunnable, 60_000L)
    }

    fun stop(context: Context? = null, notifId: Int = -1) {
        stopAll()
        if (context != null && notifId != -1) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.cancel(notifId)
        }
    }

    private fun stopAll() {
        handler.removeCallbacks(autoStopRunnable)
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }
}

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TRIGGER = "com.sanchit.streakmates.TRIGGER_GOAL_ALARM"
        const val ACTION_DISMISS = "com.sanchit.streakmates.DISMISS_GOAL_ALARM"
        const val ACTION_SNOOZE = "com.sanchit.streakmates.SNOOZE_GOAL_ALARM"
        const val ACTION_LOG_ONE = "com.sanchit.streakmates.LOG_ONE_GOAL"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra("notifId", 1001)

        if (intent.action == ACTION_LOG_ONE) {
            AlarmPlayer.stop(context, notifId)
            val taskId = intent.getStringExtra("taskId") ?: return
            val groupCode = intent.getStringExtra("groupCode") ?: return
            val pendingResult = goAsync()
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("groups").document(groupCode)
                .collection("tasks").document(taskId)
                .update(
                    "done",
                    com.google.firebase.firestore.FieldValue.increment(1)
                )
                .addOnCompleteListener { pendingResult.finish() }
            return
        }
        if (intent.action == ACTION_DISMISS) {
            AlarmPlayer.stop(context, notifId)
            intent.getStringExtra("taskId")?.takeIf { it.isNotBlank() }?.let {
                AlarmHelper.cancelReminder(context, it)
            }
            return
        }

        if (intent.action == ACTION_SNOOZE) {
            AlarmPlayer.stop(context, notifId)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(notifId)
            val taskId = intent.getStringExtra("taskId").orEmpty()
            if (taskId.isNotBlank()) {
                AlarmHelper.snoozeReminder(
                    context = context,
                    taskId = taskId,
                    taskTitle = intent.getStringExtra("taskTitle") ?: "Goal deadline",
                    groupCode = intent.getStringExtra("groupCode").orEmpty(),
                    minutes = 10
                )
            }
            return
        }

        val title = intent.getStringExtra("taskTitle") ?: "Goal deadline"
        val minsLeft = intent.getIntExtra("minutesBefore", 60)
        val taskId = intent.getStringExtra("taskId").orEmpty()
        val groupCode = intent.getStringExtra("groupCode").orEmpty()
        if (taskId.isNotBlank()) {
            context.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE).edit()
                .remove("snooze:$taskId")
                .apply()
        }

        val label = when {
            minsLeft <= 1 -> "1 minute"
            minsLeft >= 60 && minsLeft % 60 == 0 -> {
                val hrs = minsLeft / 60
                if (hrs == 1) "1 hour" else "$hrs hours"
            }
            minsLeft > 60 -> "${minsLeft / 60} hr ${minsLeft % 60} min"
            else -> "$minsLeft minutes"
        }

        AlarmPlayer.start(context)
        showAlarmNotification(
            context = context,
            notifId = notifId,
            header = "$label left - keep your streak alive",
            body = "Finish \"$title\" before the deadline or get a punishment.",
            taskTitle = title,
            taskId = taskId,
            groupCode = groupCode
        )
    }

    private fun showAlarmNotification(
        context: Context,
        notifId: Int,
        header: String,
        body: String,
        taskTitle: String,
        taskId: String,
        groupCode: String
    ) {
        val channelId = "streakmates_goal_alarm_v2"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Goal Deadline Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarms for upcoming Streakmates goal deadlines"
                enableVibration(true)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("dismiss_alarm_id", notifId)
            putExtra("alarm_header", header)
            putExtra("alarm_body", body)
            putExtra("taskTitle", taskTitle)
            putExtra("taskId", taskId)
            putExtra("groupCode", groupCode)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra("notifId", notifId)
            putExtra("taskId", taskId)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notifId + 50_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("notifId", notifId)
            putExtra("taskId", taskId)
            putExtra("taskTitle", taskTitle)
            putExtra("groupCode", groupCode)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 150_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val logOnePending = if (taskId.isNotBlank() && groupCode.isNotBlank()) {
            val logOneIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_LOG_ONE
                putExtra("notifId", notifId)
                putExtra("taskId", taskId)
                putExtra("groupCode", groupCode)
            }
            PendingIntent.getBroadcast(
                context,
                notifId + 100_000,
                logOneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null
        val appIconBitmap = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(appIconBitmap)
            .setContentTitle(header)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)

        if (logOnePending != null) {
            builder.addAction(R.mipmap.ic_launcher, "Log +1", logOnePending)
        }
        builder.addAction(R.mipmap.ic_launcher, "Snooze 10 min", snoozePending)

        val notification = builder
            .addAction(R.mipmap.ic_launcher, "Stop alarm", dismissPending)
            .build()

        manager.notify(notifId, notification)
    }
}


