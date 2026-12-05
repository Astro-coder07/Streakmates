package com.sanchit.streakmates.data

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object AccountabilityEngine {

    private val AUTO_PUNISHMENTS = listOf(
        "Solve 5 extra problems",
        "Treat the group to chai",
        "Explain a core topic to the group",
        "Do 30 pushups on video call",
        "Write clean editorial notes for today's POTD"
    )

    private fun todayDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayDate(): String {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    /** Assigns a punishment automatically when a user's goal passes its deadline incomplete. */
    suspend fun processOverdueGoals(
        db: FirebaseFirestore,
        groupCode: String,
        me: Me,
        tasks: List<GoalTask>
    ) {
        val nowMs = System.currentTimeMillis()
        val myOverdue = tasks.filter { task ->
            task.uid == me.uid &&
                    !task.autoPunished &&
                    task.done < task.total &&
                    task.due.isNotBlank() &&
                    (AlarmHelper.dueDateToMillis(task.due) ?: Long.MAX_VALUE) < nowMs
        }
        if (myOverdue.isEmpty()) return

        val gDoc = db.collection("groups").document(groupCode)
        for (task in myOverdue) {
            val penalty = AUTO_PUNISHMENTS.random()
            try {
                gDoc.collection("tasks").document(task.id)
                    .update("autoPunished", true).await()

                gDoc.collection("punishments").add(
                    mapOf(
                        "by" to "system",
                        "from" to "Auto-Judge",
                        "uid" to me.uid,
                        "to" to me.username,
                        "text" to "$penalty (missed:${task.title})",
                        "status" to "pending",
                        "proof" to "",
                        "created" to FieldValue.serverTimestamp()
                    )
                ).await()

                gDoc.collection("messages").add(
                    mapOf(
                        "by" to "system",
                        "uid" to "system",
                        "name" to "SYSTEM",
                        "text" to "${me.username} missed \"${task.title}\" and received an automatic punishment: $penalty.",
                        "ts" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
            }
        }
    }

    /** Increments active CODE goals (icon == 0) when new problems are solved on CF/LC. */
    suspend fun syncCodingDelta(
        context: Context,
        db: FirebaseFirestore,
        groupCode: String,
        uid: String,
        totalSolvedNow: Int,
        tasks: List<GoalTask>
    ) {
        if (totalSolvedNow <= 0) return
        val prefs = context.getSharedPreferences("sm_coding_sync", Context.MODE_PRIVATE)
        val key = "solved_$uid"
        val previous = prefs.getInt(key, -1)
        prefs.edit().putInt(key, totalSolvedNow).apply()

        if (previous < 0 || totalSolvedNow <= previous) return
        val delta = totalSolvedNow - previous

        val activeCodeGoals = tasks.filter { it.uid == uid && it.icon == 0 && it.done < it.total }
        if (activeCodeGoals.isEmpty()) return

        val target = activeCodeGoals.first()
        val updatedDone = (target.done + delta).coerceAtMost(target.total)
        try {
            db.collection("groups").document(groupCode)
                .collection("tasks").document(target.id)
                .update("done", updatedDone).await()
            if (updatedDone >= target.total) {
                AlarmHelper.cancelReminder(context, target.id)
            }
        } catch (_: Exception) {
        }
    }

    /** Updates consecutive day streaks and awards/consumes Freeze Tokens. */
    suspend fun evaluateDailyStreak(
        db: FirebaseFirestore,
        uid: String,
        tasks: List<GoalTask>
    ) {
        val myTasks = tasks.filter { it.uid == uid }
        if (myTasks.isEmpty()) return

        val today = todayDate()
        val yesterday = yesterdayDate()
        val allDone = myTasks.all { it.done >= it.total }

        try {
            val uDoc = db.collection("users").document(uid)
            val snap = uDoc.get().await()
            val lastDate = snap.getString("lastStreakDate") ?: ""
            var streak = (snap.getLong("streakDays") ?: 0L).toInt()
            var freezes = (snap.getLong("freezeTokens") ?: 0L).toInt()

            if (lastDate.isNotEmpty() && lastDate < yesterday && lastDate != today) {
                if (freezes > 0) {
                    freezes -= 1
                } else {
                    streak = 0
                }
            }

            if (allDone && lastDate != today) {
                streak += 1
                if (streak % 7 == 0) {
                    freezes += 1
                }
                uDoc.update(
                    mapOf(
                        "streakDays" to streak,
                        "freezeTokens" to freezes,
                        "lastStreakDate" to today
                    )
                ).await()
            } else if (lastDate.isNotEmpty() && lastDate < yesterday) {
                uDoc.update(
                    mapOf(
                        "streakDays" to streak,
                        "freezeTokens" to freezes,
                        "lastStreakDate" to yesterday
                    )
                ).await()
            }
        } catch (_: Exception) {
        }
    }
}