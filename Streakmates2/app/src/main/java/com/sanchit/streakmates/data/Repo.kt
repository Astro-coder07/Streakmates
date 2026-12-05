package com.sanchit.streakmates.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class Phase { LOADING, OUT, IN }

data class Me(
    val uid: String,
    val username: String,
    val codes: List<String>,
    val active: String,
    val avatarId: Int = 0,
    val streakDays: Int = 0,
    val freezeTokens: Int = 0
)

data class Member(
    val uid: String,
    val username: String,
    val cf: String = "",
    val cc: String = "",
    val lc: String = "",
    val avatarId: Int = 0,
    val streakDays: Int = 0,
    val freezeTokens: Int = 0,
    val focusingTask: String = ""
)

data class GoalTask(
    val id: String,
    val uid: String,
    val title: String,
    val total: Int,
    val done: Int,
    val due: String = "",
    val icon: Int = 0,
    val remindBeforeMins: Int = 0,
    val autoPunished: Boolean = false
)

data class Punishment(
    val id: String,
    val by: String,
    val from: String,
    val uid: String,
    val to: String,
    val text: String,
    val status: String = "pending",
    val proof: String = ""
)

data class ChatMsg(
    val id: String,
    val uid: String,
    val name: String,
    val text: String,
    val ts: Timestamp? = null
)

data class ScheduleItem(
    val id: String,
    val planId: String,
    val goal: String,
    val minutes: Int,
    val day: Int,
    val task: String,
    val done: Boolean = false,
    val createdSec: Long = Long.MAX_VALUE
)

object Repo {
    private const val AI_MODEL = "gemini-3.5-flash-lite"
    private const val AI_FALLBACK_MODEL = "gemini-3.8-flash"

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var started = false

    val phase = MutableStateFlow(Phase.LOADING)
    val me = MutableStateFlow<Me?>(null)
    val groupNames = MutableStateFlow(emptyMap<String, String>())
    val members = MutableStateFlow<List<Member>>(emptyList())
    val tasks = MutableStateFlow<List<GoalTask>>(emptyList())
    val punishments = MutableStateFlow<List<Punishment>>(emptyList())
    val messages = MutableStateFlow<List<ChatMsg>>(emptyList())
    val schedules = MutableStateFlow<List<ScheduleItem>>(emptyList())

    private var memReg: ListenerRegistration? = null
    private var legacyMemReg: ListenerRegistration? = null
    private var groupCodesMemberSnapshot: List<Member>? = null
    private var legacyMemberSnapshot: List<Member>? = null
    private var taskReg: ListenerRegistration? = null
    private var punReg: ListenerRegistration? = null
    private var msgReg: ListenerRegistration? = null
    private var schedReg: ListenerRegistration? = null

    private suspend fun <T> soft(block: suspend () -> T): T? =
        try { block() } catch (_: Exception) { null }

    private suspend fun attempt(block: suspend () -> String?): String? =
        try { block() } catch (e: Exception) { e.localizedMessage ?: "Something went wrong." }

    private fun localReminderMinutes(taskId: String): Int =
        appContext?.getSharedPreferences("sm_alarms", Context.MODE_PRIVATE)
            ?.getString(taskId, null)
            ?.split('|')
            ?.getOrNull(2)
            ?.toIntOrNull()
            ?: 0

    fun init(context: Context? = null) {
        if (context != null) appContext = context.applicationContext
        if (started) return
        started = true

        auth.addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            if (user == null) {
                clearListeners()
                me.value = null
                groupNames.value = emptyMap()
                members.value = emptyList()
                tasks.value = emptyList()
                punishments.value = emptyList()
                messages.value = emptyList()
                schedules.value = emptyList()
                phase.value = Phase.OUT
            } else {
                scope.launch {
                    try {
                        boot(user.uid)
                    } catch (_: Exception) {
                        phase.value = Phase.OUT
                    }
                }
            }
        }
    }

    private fun memberFromDocument(d: DocumentSnapshot): Member = Member(
        uid = d.id,
        username = d.getString("username") ?: "",
        cf = d.getString("cf") ?: "",
        cc = d.getString("cc") ?: "",
        lc = d.getString("lc") ?: "",
        avatarId = (d.getLong("avatarId") ?: 0L).toInt(),
        streakDays = (d.getLong("streakDays") ?: 0L).toInt(),
        freezeTokens = (d.getLong("freezeTokens") ?: 0L).toInt(),
        focusingTask = d.getString("focusingTask") ?: ""
    )

    private fun publishGroupMembers(code: String, currentUid: String) {
        if (me.value?.active != code) return
        val combined = (groupCodesMemberSnapshot.orEmpty() + legacyMemberSnapshot.orEmpty())
            .associateBy { it.uid }
            .values
            .sortedWith(
                compareBy<Member> { if (it.uid == currentUid) 0 else 1 }
                    .thenBy { it.username.trim().lowercase(Locale.US) }
            )
            .toList()
        members.value = combined
        val self = combined.find { it.uid == currentUid }
        if (self != null) {
            me.value = me.value?.copy(
                avatarId = self.avatarId,
                streakDays = self.streakDays,
                freezeTokens = self.freezeTokens
            )
        }
        scope.launch { syncWidgetState() }
    }

    private fun clearListeners() {
        memReg?.remove(); memReg = null
        legacyMemReg?.remove(); legacyMemReg = null
        groupCodesMemberSnapshot = null
        legacyMemberSnapshot = null
        taskReg?.remove(); taskReg = null
        punReg?.remove(); punReg = null
        msgReg?.remove(); msgReg = null
        schedReg?.remove(); schedReg = null
    }

    private suspend fun boot(uid: String) {
        val userDoc = db.collection("users").document(uid)
        val snap = soft { userDoc.get(Source.CACHE).await() }?.takeIf { it.exists() }
            ?: userDoc.get().await()
        if (!snap.exists()) {
            auth.signOut()
            return
        }

        val codes = ((snap.get("groupCodes") as? List<*>)?.filterIsInstance<String>() ?: emptyList()).toMutableList()
        val gc = snap.getString("groupCode")
        if (!gc.isNullOrEmpty() && gc !in codes) {
            codes.add(gc)
            scope.launch { soft { userDoc.update("groupCodes", FieldValue.arrayUnion(gc)).await() } }
        }
        if (codes.isEmpty()) {
            auth.signOut()
            return
        }

        val first = if (gc != null && gc in codes) gc else codes[0]
        me.value = Me(
            uid = uid,
            username = snap.getString("username") ?: "",
            codes = codes,
            active = first,
            avatarId = (snap.getLong("avatarId") ?: 0L).toInt(),
            streakDays = (snap.getLong("streakDays") ?: 0L).toInt(),
            freezeTokens = (snap.getLong("freezeTokens") ?: 0L).toInt()
        )

        scope.launch {
            groupNames.value = codes.associateWith { c ->
                soft { db.collection("groups").document(c).get().await().getString("name") } ?: c
            }
            syncWidgetState()
        }

        schedReg?.remove()
        schedReg = userDoc.collection("schedules")
            .addSnapshotListener { s, _ ->
                if (s != null) {
                    schedules.value = s.documents.map { d ->
                        ScheduleItem(
                            id = d.id,
                            planId = d.getString("planId") ?: d.id,
                            goal = d.getString("goal") ?: "",
                            minutes = (d.getLong("minutes") ?: 60L).toInt(),
                            day = (d.getLong("day") ?: 1L).toInt(),
                            task = d.getString("task") ?: "",
                            done = d.getBoolean("done") ?: false,
                            createdSec = d.getTimestamp("created")?.seconds ?: Long.MAX_VALUE
                        )
                    }
                }
            }

        enterGroup(first)
    }

    private fun enterGroup(code: String) {
        val cur = me.value ?: return
        me.value = cur.copy(active = code)

        memReg?.remove()
        legacyMemReg?.remove()
        groupCodesMemberSnapshot = null
        legacyMemberSnapshot = null
        members.value = emptyList()
        taskReg?.remove()
        punReg?.remove()
        msgReg?.remove()

        val gDoc = db.collection("groups").document(code)
        val users = db.collection("users")

        memReg = users.whereArrayContains("groupCodes", code)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && me.value?.active == code) {
                    groupCodesMemberSnapshot = snapshot.documents.map(::memberFromDocument)
                    publishGroupMembers(code, cur.uid)
                }
            }

        legacyMemReg = users.whereEqualTo("groupCode", code)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && me.value?.active == code) {
                    legacyMemberSnapshot = snapshot.documents.map(::memberFromDocument)
                    publishGroupMembers(code, cur.uid)
                }
            }

        taskReg = gDoc.collection("tasks")
            .addSnapshotListener { s, _ ->
                if (s != null) {
                    val list = s.documents.map { d ->
                        GoalTask(
                            id = d.id,
                            uid = d.getString("uid") ?: "",
                            title = d.getString("title") ?: "",
                            total = (d.getLong("total") ?: 1L).toInt(),
                            done = (d.getLong("done") ?: 0L).toInt(),
                            due = d.getString("due") ?: "",
                            icon = (d.getLong("icon") ?: 0L).toInt(),
                            remindBeforeMins = (d.getLong("remindBeforeMins") ?: localReminderMinutes(d.id).toLong()).toInt(),
                            autoPunished = d.getBoolean("autoPunished") ?: false
                        )
                    }
                    tasks.value = list
                    val activeMe = me.value
                    if (activeMe != null) {
                        scope.launch {
                            AccountabilityEngine.processOverdueGoals(db, code, activeMe, list)
                            AccountabilityEngine.evaluateDailyStreak(db, activeMe.uid, list)
                            syncWidgetState()
                        }
                    }
                }
            }

        punReg = gDoc.collection("punishments")
            .orderBy("created", Query.Direction.DESCENDING)
            .addSnapshotListener { s, _ ->
                if (s != null) {
                    punishments.value = s.documents.map { d ->
                        Punishment(
                            id = d.id,
                            by = d.getString("by") ?: "",
                            from = d.getString("from") ?: "",
                            uid = d.getString("uid") ?: "",
                            to = d.getString("to") ?: "",
                            text = d.getString("text") ?: "",
                            status = d.getString("status") ?: "pending",
                            proof = d.getString("proof") ?: ""
                        )
                    }
                }
            }

        msgReg = gDoc.collection("messages")
            .orderBy("ts", Query.Direction.ASCENDING)
            .limitToLast(100)
            .addSnapshotListener { s, _ ->
                if (s != null) {
                    messages.value = s.documents.map { d ->
                        ChatMsg(
                            id = d.id,
                            uid = d.getString("uid") ?: d.getString("by") ?: "",
                            name = d.getString("name") ?: "",
                            text = d.getString("text") ?: "",
                            ts = d.getTimestamp("ts")
                        )
                    }
                }
            }

        phase.value = Phase.IN
    }

    private suspend fun syncWidgetState() {
        val ctx = appContext ?: return
        val m = me.value ?: return
        val allTasks = tasks.value
        val tot = allTasks.sumOf { it.total }
        val dn = allTasks.sumOf { minOf(it.done, it.total) }
        val pct = if (tot > 0) ((dn * 100f) / tot).toInt().coerceIn(0, 100) else 0
        val nextGoal = allTasks
            .filter { it.uid == m.uid && it.done < it.total }
            .minByOrNull { it.due.ifEmpty { "9" } }
            ?.title ?: "All goals on track"

        ctx.getSharedPreferences("sm_widget", Context.MODE_PRIVATE).edit()
            .putString("groupName", groupNames.value[m.active] ?: m.active)
            .putInt("groupPct", pct)
            .putString("nextGoal", nextGoal)
            .putInt("streakDays", m.streakDays)
            .apply()
    }

    /* ==================== AUTH ==================== */

    suspend fun signIn(email: String, password: String): String? = attempt {
        val e = email.trim()
        if (e.isEmpty() || password.isEmpty()) return@attempt "Enter email and password."
        auth.signInWithEmailAndPassword(e, password).await()
        null
    }

    suspend fun signUp(
        username: String,
        email: String,
        password: String,
        createNewGroup: Boolean,
        groupInput: String,
        cf: String = "",
        cc: String = "",
        lc: String = ""
    ): String? = attempt {
        val u = username.trim()
        val e = email.trim()
        val g = groupInput.trim()
        if (u.isEmpty() || e.isEmpty() || password.length < 6) {
            return@attempt "Fill all fields (password 6+ chars)."
        }
        if (g.isEmpty()) {
            return@attempt if (createNewGroup) "Enter a group name." else "Enter a group code."
        }

        val code = if (createNewGroup) {
            generateGroupCode()
        } else {
            val upper = g.uppercase(Locale.US)
            val snap = db.collection("groups").document(upper).get().await()
            if (!snap.exists()) return@attempt "Group code not found."
            upper
        }

        val res = auth.createUserWithEmailAndPassword(e, password).await()
        val uid = res.user?.uid ?: return@attempt "Account creation failed."

        if (createNewGroup) {
            db.collection("groups").document(code).set(
                mapOf(
                    "name" to g,
                    "owner" to uid,
                    "created" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        db.collection("users").document(uid).set(
            mapOf(
                "username" to u,
                "email" to e,
                "groupCode" to code,
                "groupCodes" to listOf(code),
                "cf" to cf.trim(),
                "cc" to cc.trim(),
                "lc" to lc.trim(),
                "avatarId" to 0,
                "streakDays" to 0,
                "freezeTokens" to 0,
                "focusingTask" to ""
            ),
            SetOptions.merge()
        ).await()

        boot(uid)
        null
    }

    fun logout() {
        auth.signOut()
    }

    private fun generateGroupCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }

    /* ==================== GROUPS & PROFILE ==================== */

    suspend fun switchGroup(code: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        if (code == m.active) return@attempt null
        db.collection("users").document(m.uid).update("groupCode", code).await()
        enterGroup(code)
        null
    }

    suspend fun joinGroup(rawCode: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val code = rawCode.trim().uppercase(Locale.US)
        if (code.isEmpty()) return@attempt "Enter a group code."
        val gSnap = db.collection("groups").document(code).get().await()
        if (!gSnap.exists()) return@attempt "Group not found."

        val updatedCodes = (m.codes + code).distinct()
        db.collection("users").document(m.uid).update(
            mapOf(
                "groupCodes" to FieldValue.arrayUnion(code),
                "groupCode" to code
            )
        ).await()

        me.value = m.copy(codes = updatedCodes, active = code)
        groupNames.value = groupNames.value + (code to (gSnap.getString("name") ?: code))
        enterGroup(code)
        null
    }

    suspend fun createGroup(rawName: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val name = rawName.trim()
        if (name.isEmpty()) return@attempt "Enter a group name."
        val code = generateGroupCode()

        db.collection("groups").document(code).set(
            mapOf(
                "name" to name,
                "owner" to m.uid,
                "created" to FieldValue.serverTimestamp()
            )
        ).await()

        val updatedCodes = (m.codes + code).distinct()
        db.collection("users").document(m.uid).update(
            mapOf(
                "groupCodes" to FieldValue.arrayUnion(code),
                "groupCode" to code
            )
        ).await()

        me.value = m.copy(codes = updatedCodes, active = code)
        groupNames.value = groupNames.value + (code to name)
        enterGroup(code)
        null
    }

    suspend fun leaveGroup(code: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        if (m.codes.size <= 1) return@attempt "You must stay in at least one group."
        val remaining = m.codes.filter { it != code }
        val nextActive = if (m.active == code) remaining.first() else m.active

        db.collection("users").document(m.uid).update(
            mapOf(
                "groupCodes" to FieldValue.arrayRemove(code),
                "groupCode" to nextActive
            )
        ).await()

        me.value = m.copy(codes = remaining, active = nextActive)
        if (m.active == code) enterGroup(nextActive)
        null
    }

    suspend fun updateAvatar(avatarId: Int) {
        val m = me.value ?: return
        soft {
            db.collection("users").document(m.uid).update("avatarId", avatarId).await()
            me.value = m.copy(avatarId = avatarId)
        }
    }

    suspend fun setFocusingTask(taskTitle: String) {
        val m = me.value ?: return
        soft {
            db.collection("users").document(m.uid).update("focusingTask", taskTitle).await()
        }
    }

    suspend fun syncCodingProgress(context: Context, uid: String, totalSolvedNow: Int) {
        appContext = context.applicationContext
        val m = me.value ?: return
        if (uid != m.uid) return
        AccountabilityEngine.syncCodingDelta(
            context = context,
            db = db,
            groupCode = m.active,
            uid = uid,
            totalSolvedNow = totalSolvedNow,
            tasks = tasks.value
        )
    }

    /* ==================== GOALS & TASKS ==================== */

    suspend fun addTask(
        context: Context,
        title: String,
        total: Int,
        due: String,
        icon: Int,
        remindBeforeMins: Int,
        dueTime: String = "23:59"
    ): String? = attempt {
        appContext = context.applicationContext
        val m = me.value ?: return@attempt "Not signed in."
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@attempt "Enter a goal title."
        if (total <= 0) return@attempt "Goal value must be at least 1."

        val datePart = due.trim().substringBefore(' ')
        val timePart = if (due.trim().contains(' ')) {
            due.trim().substringAfter(' ').trim()
        } else {
            dueTime.trim()
        }
        val reminderDateTime = if (datePart.isBlank()) "" else "$datePart $timePart"
        if (remindBeforeMins > 0 && reminderDateTime.isNotBlank() &&
            AlarmHelper.dueDateToMillis(reminderDateTime) == null
        ) {
            return@attempt "Check the due date (YYYY-MM-DD) and time (HH:mm)."
        }

        val docRef = db.collection("groups").document(m.active)
            .collection("tasks").document()

        docRef.set(
            mapOf(
                "uid" to m.uid,
                "title" to cleanTitle,
                "total" to total,
                "done" to 0,
                "due" to due.trim().substringBefore(' '),
                "icon" to icon,
                "autoPunished" to false,
                "created" to FieldValue.serverTimestamp()
            )
        ).await()

        if (remindBeforeMins > 0 && reminderDateTime.isNotBlank()) {
            AlarmHelper.scheduleReminder(
                context = context,
                taskId = docRef.id,
                taskTitle = cleanTitle,
                dueDate = reminderDateTime,
                minutesBefore = remindBeforeMins,
                groupCode = m.active
            )
        } else {
            AlarmHelper.cancelReminder(context, docRef.id)
        }
        null
    }

    suspend fun incTask(task: GoalTask, context: Context) {
        appContext = context.applicationContext
        val m = me.value ?: return
        val nextDone = (task.done + 1).coerceAtMost(task.total)
        soft {
            db.collection("groups").document(m.active)
                .collection("tasks").document(task.id)
                .update("done", nextDone).await()
            if (nextDone >= task.total) {
                AlarmHelper.cancelReminder(context, task.id)
            }
        }
    }

    suspend fun finishTask(context: Context, task: GoalTask) {
        appContext = context.applicationContext
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("tasks").document(task.id)
                .update("done", task.total).await()
            AlarmHelper.cancelReminder(context, task.id)
        }
    }

    suspend fun deleteTask(context: Context, taskId: String) {
        appContext = context.applicationContext
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("tasks").document(taskId)
                .delete().await()
            AlarmHelper.cancelReminder(context, taskId)
        }
    }

    /* ==================== PUNISHMENTS ==================== */

    suspend fun addPunishment(target: Member, text: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val clean = text.trim()
        if (clean.isEmpty()) return@attempt "Enter a punishment."

        db.collection("groups").document(m.active)
            .collection("punishments").add(
                mapOf(
                    "by" to m.uid,
                    "from" to m.username,
                    "uid" to target.uid,
                    "to" to target.username,
                    "text" to clean,
                    "status" to "pending",
                    "proof" to "",
                    "created" to FieldValue.serverTimestamp()
                )
            ).await()
        null
    }

    suspend fun markPunishmentDone(id: String) {
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("punishments").document(id)
                .update("status", "done").await()
        }
    }

    suspend fun submitPunishmentProof(id: String, proofText: String) {
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("punishments").document(id)
                .update(
                    mapOf(
                        "status" to "submitted",
                        "proof" to proofText.trim()
                    )
                ).await()
        }
    }

    suspend fun verifyPunishment(id: String) {
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("punishments").document(id)
                .update("status", "done").await()
        }
    }

    suspend fun deletePunishment(id: String) {
        val m = me.value ?: return
        soft {
            db.collection("groups").document(m.active)
                .collection("punishments").document(id)
                .delete().await()
        }
    }

    /* ==================== CHAT ==================== */

    suspend fun sendMessage(text: String) {
        val m = me.value ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        soft {
            db.collection("groups").document(m.active)
                .collection("messages").add(
                    mapOf(
                        "by" to m.uid,
                        "uid" to m.uid,
                        "name" to m.username,
                        "text" to clean,
                        "ts" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    /* ==================== AI PLANNER & RECAPS ==================== */

    private suspend fun generateAiContent(prompt: String): String {
        val backend = GenerativeBackend.googleAI()
        return try {
            Firebase.ai(backend = backend).generativeModel(AI_MODEL)
                .generateContent(prompt).text.orEmpty()
        } catch (_: Exception) {
            Firebase.ai(backend = backend).generativeModel(AI_FALLBACK_MODEL)
                .generateContent(prompt).text.orEmpty()
        }
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val cleaned = raw
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val slice = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        return JSONObject(slice)
    }

    suspend fun generateAiPlan(goalPrompt: String, minutesPerDay: Int, days: Int): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val goal = goalPrompt.trim()
        if (goal.isEmpty()) return@attempt "Enter a goal first."
        if (minutesPerDay <= 0) return@attempt "Enter daily minutes."
        if (days !in 1..30) return@attempt "Days must be between 1 and 30."

        val prompt = """
              Break down the study goal "$goal" into a $days-day plan with $minutesPerDay minutes per day.
              Keep each task concrete, actionable, and concise (no emojis).
              Return ONLY valid JSON with no markdown backticks:
              {"tasks":[{"day":1,"task":"..."}]}
          """.trimIndent()

        val raw = generateAiContent(prompt)
        val arr = extractJsonObject(raw).getJSONArray("tasks")
        val planId = UUID.randomUUID().toString()
        val schedCol = db.collection("users").document(m.uid).collection("schedules")

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val taskText = obj.optString("task", "").trim()
            if (taskText.isNotEmpty()) {
                schedCol.add(
                    mapOf(
                        "planId" to planId,
                        "goal" to goal,
                        "minutes" to minutesPerDay,
                        "day" to obj.optInt("day", i + 1),
                        "task" to taskText,
                        "done" to false,
                        "created" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        null
    }

    suspend fun rebalanceAiPlan(planId: String): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val planItems = schedules.value.filter { it.planId == planId }.sortedBy { it.day }
        val unfinished = planItems.filter { !it.done }
        if (unfinished.isEmpty()) return@attempt "All tasks in this plan are already done."

        val head = planItems.first()
        val remainingDays = unfinished.size
        val summary = unfinished.joinToString("; ") { "Day ${it.day}:${it.task}" }

        val prompt = """
              Rebalance these unfinished tasks for goal "${head.goal}" across $remainingDays days (${head.minutes} mins/day).
              Current backlog: $summary.
              Return ONLY valid JSON with no markdown backticks (no emojis):
              {"tasks":[{"day":1,"task":"..."}]}
          """.trimIndent()

        val raw = generateAiContent(prompt)
        val arr = extractJsonObject(raw).getJSONArray("tasks")
        val schedCol = db.collection("users").document(m.uid).collection("schedules")
        unfinished.forEach { schedCol.document(it.id).delete().await() }

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val taskText = obj.optString("task", "").trim()
            if (taskText.isNotEmpty()) {
                schedCol.add(
                    mapOf(
                        "planId" to planId,
                        "goal" to head.goal,
                        "minutes" to head.minutes,
                        "day" to obj.optInt("day", i + 1),
                        "task" to taskText,
                        "done" to false,
                        "created" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        null
    }

    suspend fun toggleScheduleTask(item: ScheduleItem) {
        val m = me.value ?: return
        soft {
            db.collection("users").document(m.uid)
                .collection("schedules").document(item.id)
                .update("done", !item.done).await()
        }
    }

    suspend fun deleteSchedulePlan(planId: String) {
        val m = me.value ?: return
        val toDelete = schedules.value.filter { it.planId == planId }
        soft {
            val col = db.collection("users").document(m.uid).collection("schedules")
            toDelete.forEach { col.document(it.id).delete().await() }
        }
    }

    suspend fun generateWeeklyRecap(): String? = attempt {
        val m = me.value ?: return@attempt "Not signed in."
        val statsLines = members.value.joinToString("\n") { mem ->
            val memTasks = tasks.value.filter { it.uid == mem.uid }
            val tot = memTasks.sumOf { it.total }
            val dn = memTasks.sumOf { minOf(it.done, it.total) }
            "${mem.username}: $dn/$tot goal units done, streak ${mem.streakDays}d"
        }

        val prompt = """
              Write a crisp, 3-sentence weekly accountability recap for this study group (no emojis):
              $statsLines
          """.trimIndent()

        val recap = generateAiContent(prompt).trim()
        if (recap.isNotEmpty()) {
            db.collection("groups").document(m.active)
                .collection("messages").add(
                    mapOf(
                        "by" to "system",
                        "uid" to "system",
                        "name" to "Weekly Recap",
                        "text" to recap,
                        "ts" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
        null
    }
}
