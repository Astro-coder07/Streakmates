package com.sanchit.streakmates.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.app.TimePickerDialog
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.sanchit.streakmates.data.ChatMsg
import com.sanchit.streakmates.data.GoalTask
import com.sanchit.streakmates.data.Me
import com.sanchit.streakmates.data.Member
import com.sanchit.streakmates.data.Punishment
import com.sanchit.streakmates.data.Repo
import com.sanchit.streakmates.data.ScheduleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class CodingSnapshot(
    val cfRating: Int? = null,
    val cfRank: String = "",
    val cfSolved: Int = 0,
    val ccRating: Int? = null,
    val ccStars: String = "",
    val lcRating: Int? = null,
    val lcSolved: Int = 0,
    val totalSolved: Int = 0
)

@Composable
private fun Modifier.profilePress(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "press_scale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val me by Repo.me.collectAsState()
    val groupNames by Repo.groupNames.collectAsState()
    val members by Repo.members.collectAsState()
    val tasks by Repo.tasks.collectAsState()
    val punishments by Repo.punishments.collectAsState()
    val messages by Repo.messages.collectAsState()
    val schedules by Repo.schedules.collectAsState()

    val m = me ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf("board") }
    var showGroupsSheet by remember { mutableStateOf(false) }
    var showAddGoal by remember { mutableStateOf(false) }
    var showFocusDialog by remember { mutableStateOf(false) }
    var selectedMemberUid by remember { mutableStateOf<String?>(null) }
    var codingStats by remember { mutableStateOf(emptyMap<String, CodingSnapshot>()) }
    var syncingStats by remember { mutableStateOf(false) }

    suspend fun refreshAllCodingStats() {
        if (members.isEmpty() || syncingStats) return
        syncingStats = true
        try {
            val updated = LinkedHashMap<String, CodingSnapshot>()
            for (mem in members) {
                val snap = fetchMemberCodingSnapshot(mem)
                updated[mem.uid] = snap
                if (mem.uid == m.uid && snap.totalSolved > 0) {
                    Repo.syncCodingProgress(context, m.uid, snap.totalSolved)
                }
            }
            codingStats = updated
        } finally {
            syncingStats = false
        }
    }

    val handleKey = remember(members) {
        members.joinToString("|") { "${it.uid}:${it.cf}:${it.cc}:${it.lc}" }
    }

    LaunchedEffect(m.active, handleKey) {
        if (members.isNotEmpty()) {
            refreshAllCodingStats()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .profilePress { showGroupsSheet = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarBadge(
                    username = m.username,
                    avatarId = m.avatarId,
                    sizeDp = 42
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = groupNames[m.active] ?: m.active,
                        color = Ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${m.active}  ·  ${members.size} members  ·  ${m.streakDays}d streak",
                        color = Mute,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            PillButton(
                text = "Focus",
                primary = false,
                onClick = { showFocusDialog = true }
            )
        }

        Spacer(Modifier.height(14.dp))

        Seg(
            options = listOf(
                "board" to "Board",
                "punishments" to "Penalties",
                "chat" to "Chat",
                "planner" to "Planner"
            ),
            selected = tab,
            onSelect = { tab = it }
        )

        Spacer(Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f)) {
            when (tab) {
                "board" -> BoardTab(
                    me = m,
                    members = members,
                    tasks = tasks,
                    codingStats = codingStats,
                    syncingStats = syncingStats,
                    onRefreshStats = { scope.launch { refreshAllCodingStats() } },
                    onAddGoal = { showAddGoal = true },
                    onOpenMemberProfile = { member -> selectedMemberUid = member.uid }
                )

                "punishments" -> PunishmentsTab(
                    me = m,
                    members = members,
                    punishments = punishments,
                    onOpenMemberProfile = { uid ->
                        if (members.any { it.uid == uid }) selectedMemberUid = uid
                    }
                )

                "chat" -> ChatTab(
                    me = m,
                    members = members,
                    messages = messages,
                    onOpenMemberProfile = { uid ->
                        if (members.any { it.uid == uid }) selectedMemberUid = uid
                    }
                )

                "planner" -> PlannerTab(schedules = schedules)
            }
        }
    }

    if (showGroupsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGroupsSheet = false },
            containerColor = Color(0xFF14141A),
            contentColor = Ink
        ) {
            GroupsAndAvatarSheet(
                me = m,
                currentMember = members.find { it.uid == m.uid },
                groupNames = groupNames,
                onDismiss = { showGroupsSheet = false }
            )
        }
    }

    val inspectedMember = selectedMemberUid?.let { uid -> members.find { it.uid == uid } }
    if (inspectedMember != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedMemberUid = null },
            containerColor = Color(0xFF14141A),
            contentColor = Ink
        ) {
            MemberProfileSheet(
                member = inspectedMember,
                isMe = inspectedMember.uid == m.uid,
                memberTasks = tasks.filter { it.uid == inspectedMember.uid },
                snapshot = codingStats[inspectedMember.uid],
                onRefreshSingle = {
                    scope.launch {
                        val fresh = fetchMemberCodingSnapshot(inspectedMember)
                        codingStats = codingStats + (inspectedMember.uid to fresh)
                    }
                }
            )
        }
    }

    if (showAddGoal) {
        AddGoalDialog(onDismiss = { showAddGoal = false })
    }

    if (showFocusDialog) {
        val defaultTask = tasks.firstOrNull { it.uid == m.uid && it.done < it.total }?.title
            ?: "Deep Work"
        FocusTimerDialog(
            initialTaskTitle = defaultTask,
            myTasks = tasks.filter { it.uid == m.uid && it.done < it.total },
            onDismiss = { showFocusDialog = false }
        )
    }
}

@Composable
private fun BoardTab(
    me: Me,
    members: List<Member>,
    tasks: List<GoalTask>,
    codingStats: Map<String, CodingSnapshot>,
    syncingStats: Boolean,
    onRefreshStats: () -> Unit,
    onAddGoal: () -> Unit,
    onOpenMemberProfile: (Member) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val totalUnits = tasks.sumOf { it.total }
    val doneUnits = tasks.sumOf { minOf(it.done, it.total) }
    val groupPct = if (totalUnits > 0) ((doneUnits * 100f) / totalUnits).toInt().coerceIn(0, 100) else 0

    val spinAngle = if (syncingStats) {
        val transition = rememberInfiniteTransition(label = "sync_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spin_angle"
        )
        angle
    } else {
        0f
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "group_summary") {
            Glass(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Group Progress",
                            color = Mute,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$groupPct%",
                            color = Ink,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    IconButton(onClick = onRefreshStats, enabled = !syncingStats) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh stats",
                            tint = if (syncingStats) Good else Ink,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(spinAngle)
                        )
                    }

                    Spacer(Modifier.width(4.dp))

                    PillButton(
                        text = "+ Goal",
                        onClick = onAddGoal
                    )
                }

                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { groupPct / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = Good,
                    trackColor = Color(0x22FFFFFF)
                )
            }
        }

        items(members, key = { it.uid }) { member ->
            val memTasks = tasks.filter { it.uid == member.uid }
            val mTot = memTasks.sumOf { it.total }
            val mDone = memTasks.sumOf { minOf(it.done, it.total) }
            val mPct = if (mTot > 0) ((mDone * 100f) / mTot).toInt().coerceIn(0, 100) else 0
            val allDone = mTot > 0 && mDone >= mTot
            val isMe = member.uid == me.uid
            val snap = codingStats[member.uid]

            Glass(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .profilePress { onOpenMemberProfile(member) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarBadge(
                        username = member.username,
                        avatarId = member.avatarId,
                        sizeDp = 42
                    )

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isMe) "${member.username} (You)" else member.username,
                            color = Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(Modifier.height(2.dp))

                        val subtitle = when {
                            member.focusingTask.isNotBlank() -> "Focusing: ${member.focusingTask}"
                            else -> buildList {
                                add("${member.streakDays}d")
                                if (snap?.cfRating != null) add("CF ${snap.cfRating}")
                                else if (member.cf.isNotBlank()) add("CF: ${member.cf}")
                                if (snap?.ccRating != null) add("CC ${snap.ccRating}")
                                else if (member.cc.isNotBlank()) add("CC: ${member.cc}")
                                if (snap?.lcRating != null) add("LC ${snap.lcRating}")
                                else if (member.lc.isNotBlank()) add("LC: ${member.lc}")
                            }.joinToString("  ·  ")
                        }

                        Text(
                            text = subtitle,
                            color = if (member.focusingTask.isNotBlank()) Good else Mute,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Text(
                        text = "$mPct%",
                        color = if (allDone) Good else Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { mPct / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = if (allDone) Good else Color.White,
                    trackColor = Color(0x1FFFFFFF)
                )

                if (memTasks.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No goals yet",
                        color = Mute,
                        fontSize = 12.sp
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    memTasks.forEachIndexed { index, task ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = GlassLine,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                        }

                        PlainGoalRow(
                            task = task,
                            isOwner = isMe,
                            onIncrement = { scope.launch { Repo.incTask(task, context) } },
                            onFinish = { scope.launch { Repo.finishTask(context, task) } },
                            onDelete = { scope.launch { Repo.deleteTask(context, task.id) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlainGoalRow(
    task: GoalTask,
    isOwner: Boolean,
    onIncrement: () -> Unit,
    onFinish: () -> Unit,
    onDelete: () -> Unit
) {
    val completed = task.done >= task.total

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                color = if (completed) Good else Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val meta = buildList {
                add("${task.done} / ${task.total}")
                if (task.due.isNotBlank()) add("Due ${task.due}")
                if (task.autoPunished) add("Overdue")
            }.joinToString("  ·  ")

            Text(
                text = meta,
                color = if (task.autoPunished) Bad else Mute,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isOwner) {
            Spacer(Modifier.width(10.dp))
            if (!completed) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onIncrement)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+1",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onFinish, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Complete goal",
                        tint = Good,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Delete goal",
                    tint = Mute,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MemberProfileSheet(
    member: Member,
    isMe: Boolean,
    memberTasks: List<GoalTask>,
    snapshot: CodingSnapshot?,
    onRefreshSingle: () -> Unit
) {
    LaunchedEffect(member.uid) {
        if (snapshot == null && (member.cf.isNotBlank() || member.cc.isNotBlank() || member.lc.isNotBlank())) {
            onRefreshSingle()
        }
    }

    val mTot = memberTasks.sumOf { it.total }
    val mDone = memberTasks.sumOf { minOf(it.done, it.total) }
    val mPct = if (mTot > 0) ((mDone * 100f) / mTot).toInt().coerceIn(0, 100) else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                username = member.username,
                avatarId = member.avatarId,
                sizeDp = 56
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMe) "${member.username} (You)" else member.username,
                    color = Ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val statsLine = buildList {
                    add("${member.streakDays}d streak")
                    if (member.freezeTokens > 0) add("${member.freezeTokens} freeze")
                    if (snapshot != null && snapshot.totalSolved > 0) add("${snapshot.totalSolved} solved")
                }.joinToString("  ·  ")
                Text(
                    text = statsLine,
                    color = Good,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (member.focusingTask.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Focusing on ${member.focusingTask}",
                color = Good,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "Coding Profiles",
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlatformStatCard(
                label = "CF",
                rating = snapshot?.cfRating?.toString() ?: "—",
                handle = member.cf,
                extra = when {
                    !snapshot?.cfRank.isNullOrBlank() -> snapshot!!.cfRank.replaceFirstChar { it.uppercase() }
                    (snapshot?.cfSolved ?: 0) > 0 -> "${snapshot?.cfSolved} solved"
                    else -> ""
                },
                accent = Color(0xFF60A5FA),
                modifier = Modifier.weight(1f)
            )
            PlatformStatCard(
                label = "CC",
                rating = snapshot?.ccRating?.toString() ?: "—",
                handle = member.cc,
                extra = snapshot?.ccStars.orEmpty(),
                accent = Color(0xFFFBBF24),
                modifier = Modifier.weight(1f)
            )
            PlatformStatCard(
                label = "LC",
                rating = snapshot?.lcRating?.toString() ?: "—",
                handle = member.lc,
                extra = if ((snapshot?.lcSolved ?: 0) > 0) "${snapshot?.lcSolved} solved" else "",
                accent = Good,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Goals (${memberTasks.size})",
                color = Mute,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "$mPct% done",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(8.dp))

        Glass(modifier = Modifier.fillMaxWidth()) {
            if (memberTasks.isEmpty()) {
                Text(
                    text = "No goals yet",
                    color = Mute,
                    fontSize = 13.sp
                )
            } else {
                memberTasks.forEachIndexed { idx, task ->
                    if (idx > 0) {
                        HorizontalDivider(color = GlassLine, modifier = Modifier.padding(vertical = 10.dp))
                    }
                    val done = task.done >= task.total
                    val pct = if (task.total > 0) (task.done.toFloat() / task.total).coerceIn(0f, 1f) else 0f

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = task.title,
                                color = if (done) Good else Ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${task.done}/${task.total}",
                                color = if (done) Good else Mute,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (task.due.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Due ${task.due}",
                                color = if (task.autoPunished) Bad else Mute,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = if (done) Good else Color.White,
                            trackColor = Color(0x1FFFFFFF)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PlatformStatCard(
    label: String,
    rating: String,
    handle: String,
    extra: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(GlassFill)
            .border(1.dp, GlassLine, RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = rating,
            color = Ink,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = handle.ifBlank { "—" },
            color = if (handle.isBlank()) Mute else Ink,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (extra.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = extra,
                color = Mute,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PunishmentsTab(
    me: Me,
    members: List<Member>,
    punishments: List<Punishment>,
    onOpenMemberProfile: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val others = members.filter { it.uid != me.uid }
    var selectedTargetUid by remember(others) {
        mutableStateOf(others.firstOrNull()?.uid ?: me.uid)
    }
    var penaltyText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var proofDraftId by remember { mutableStateOf<String?>(null) }
    var proofText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "assign_penalty") {
            Glass(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Assign Penalty",
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))

                val pool = others.ifEmpty { members }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pool.forEach { target ->
                        val active = target.uid == selectedTargetUid
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White else GlassFill)
                                .border(1.dp, GlassLine, CircleShape)
                                .clickable { selectedTargetUid = target.uid }
                                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(
                                username = target.username,
                                avatarId = target.avatarId,
                                sizeDp = 24
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = target.username,
                                color = if (active) Color.Black else Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                SmField(
                    value = penaltyText,
                    onChange = { penaltyText = it; errorMsg = null },
                    label = "Penalty description",
                    caps = KeyboardCapitalization.Sentences
                )

                if (errorMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg!!, color = Bad, fontSize = 12.sp)
                }

                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Assign",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val target = (others.ifEmpty { members }).find { it.uid == selectedTargetUid }
                            ?: return@PillButton
                        scope.launch {
                            val err = Repo.addPunishment(target, penaltyText)
                            if (err != null) errorMsg = err else penaltyText = ""
                        }
                    }
                )
            }
        }

        if (punishments.isEmpty()) {
            item(key = "no_penalties") {
                Glass(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No penalties yet",
                        color = Mute,
                        fontSize = 13.sp
                    )
                }
            }
        }

        items(punishments, key = { it.id }) { p ->
            val targetMember = members.find { it.uid == p.uid }
            val isTarget = p.uid == me.uid
            val statusLabel = when (p.status) {
                "done" -> "Done"
                "submitted" -> "Submitted"
                else -> "Pending"
            }
            val statusColor = when (p.status) {
                "done" -> Good
                "submitted" -> Color(0xFFFBBF24)
                else -> Bad
            }

            Glass(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .profilePress { onOpenMemberProfile(p.uid) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarBadge(
                        username = p.to,
                        avatarId = targetMember?.avatarId ?: 0,
                        sizeDp = 38
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = p.to,
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "From ${p.from.ifBlank { "System" }}",
                            color = Mute,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = p.text,
                    color = Ink,
                    fontSize = 14.sp
                )

                if (p.proof.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Proof: ${p.proof}",
                        color = Mute,
                        fontSize = 12.sp
                    )
                }

                if (proofDraftId == p.id) {
                    SmField(
                        value = proofText,
                        onChange = { proofText = it },
                        label = "Proof note or link",
                        caps = KeyboardCapitalization.Sentences
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = "Submit",
                            onClick = {
                                scope.launch {
                                    Repo.submitPunishmentProof(p.id, proofText.ifBlank { "Completed" })
                                    proofDraftId = null
                                    proofText = ""
                                }
                            }
                        )
                        PillButton(
                            text = "Cancel",
                            primary = false,
                            onClick = { proofDraftId = null; proofText = "" }
                        )
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTarget && p.status == "pending") {
                            PillButton(
                                text = "Add Proof",
                                onClick = { proofDraftId = p.id; proofText = "" }
                            )
                            PillButton(
                                text = "Done",
                                primary = false,
                                onClick = { scope.launch { Repo.markPunishmentDone(p.id) } }
                            )
                        }
                        if (!isTarget && p.status == "submitted") {
                            PillButton(
                                text = "Verify",
                                onClick = { scope.launch { Repo.verifyPunishment(p.id) } }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (p.by == me.uid) {
                            IconButton(
                                onClick = { scope.launch { Repo.deletePunishment(p.id) } },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete penalty",
                                    tint = Mute,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTab(
    me: Me,
    members: List<Member>,
    messages: List<ChatMsg>,
    onOpenMemberProfile: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Group Chat",
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isSystem = msg.uid == "system"
                val isMine = msg.uid == me.uid
                val sender = members.find { it.uid == msg.uid }

                if (isSystem) {
                    Glass(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = msg.name.ifBlank { "Weekly Recap" },
                            color = Good,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = msg.text,
                            color = Ink,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!isMine) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .profilePress { onOpenMemberProfile(msg.uid) }
                            ) {
                                AvatarBadge(
                                    username = msg.name,
                                    avatarId = sender?.avatarId ?: 0,
                                    sizeDp = 30
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }

                        Column(
                            modifier = Modifier
                                .widthIn(max = 270.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isMine) Color.White else GlassFill)
                                .border(1.dp, GlassLine, RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                        ) {
                            if (!isMine) {
                                Text(
                                    text = msg.name,
                                    color = Good,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.profilePress { onOpenMemberProfile(msg.uid) }
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                text = msg.text,
                                color = if (isMine) Color.Black else Ink,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmField(
                value = draft,
                onChange = { draft = it },
                label = "Message...",
                caps = KeyboardCapitalization.Sentences,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable {
                        val toSend = draft.trim()
                        if (toSend.isNotEmpty()) {
                            draft = ""
                            scope.launch { Repo.sendMessage(toSend) }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = "Send",
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}


@Composable
private fun PlannerTab(schedules: List<ScheduleItem>) {
    val scope = rememberCoroutineScope()
    var goalInput by remember { mutableStateOf("") }
    var minsInput by remember { mutableStateOf("60") }
    var daysInput by remember { mutableStateOf("7") }
    var busy by remember { mutableStateOf(false) }
    var rebalancingPlanId by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val groupedPlans = remember(schedules) {
        schedules.groupBy { it.planId }.values.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "plan_generator") {
            Glass(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Study Plan",
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                SmField(
                    value = goalInput,
                    onChange = { goalInput = it; errorMsg = null },
                    label = "Goal topic",
                    caps = KeyboardCapitalization.Sentences
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmField(
                        value = minsInput,
                        onChange = { minsInput = it.filter(Char::isDigit) },
                        label = "Mins/day",
                        modifier = Modifier.weight(1f)
                    )
                    SmField(
                        value = daysInput,
                        onChange = { daysInput = it.filter(Char::isDigit) },
                        label = "Days",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg!!, color = Bad, fontSize = 12.sp)
                }

                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = if (busy) "Generating..." else "Create Plan",
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true
                        errorMsg = null
                        scope.launch {
                            val err = Repo.generateAiPlan(
                                goalPrompt = goalInput,
                                minutesPerDay = minsInput.toIntOrNull() ?: 60,
                                days = daysInput.toIntOrNull() ?: 7
                            )
                            busy = false
                            if (err != null) errorMsg = err else goalInput = ""
                        }
                    }
                )
            }
        }

        items(groupedPlans, key = { it.first().planId }) { itemsList ->
            val sorted = itemsList.sortedBy { it.day }
            val head = sorted.first()
            val doneCount = sorted.count { it.done }
            val isRebalancing = rebalancingPlanId == head.planId

            Glass(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = head.goal,
                            color = Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$doneCount of ${sorted.size} done  ·  ${head.minutes}m/day",
                            color = Mute,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (doneCount < sorted.size) {
                        PillButton(
                            text = if (isRebalancing) "..." else "Rebalance",
                            primary = false,
                            enabled = !isRebalancing,
                            onClick = {
                                rebalancingPlanId = head.planId
                                scope.launch {
                                    Repo.rebalanceAiPlan(head.planId)
                                    rebalancingPlanId = null
                                }
                            }
                        )
                    }
                    IconButton(
                        onClick = { scope.launch { Repo.deleteSchedulePlan(head.planId) } },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Delete plan",
                            tint = Mute,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                sorted.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = GlassLine,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scope.launch { Repo.toggleScheduleTask(item) } }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (item.done) Good else Color.Transparent)
                                .border(1.5.dp, if (item.done) Good else Mute, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.done) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Day ${item.day}: ${item.task}",
                            color = if (item.done) Mute else Ink,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsAndAvatarSheet(
    me: Me,
    currentMember: Member?,
    groupNames: Map<String, String>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupInput by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var cfHandle by remember(currentMember?.cf) { mutableStateOf(currentMember?.cf ?: "") }
    var ccHandle by remember(currentMember?.cc) { mutableStateOf(currentMember?.cc ?: "") }
    var lcHandle by remember(currentMember?.lc) { mutableStateOf(currentMember?.lc ?: "") }
    var savingHandles by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                username = me.username,
                avatarId = me.avatarId,
                sizeDp = 56
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = me.username,
                    color = Ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${me.streakDays}d streak",
                    color = Good,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(Modifier.width(8.dp))
            PillButton(
                text = "Sign Out",
                primary = false,
                onClick = {
                    onDismiss()
                    Repo.logout()
                }
            )
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "Avatar",
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until AVATAR_COUNT).chunked(4).forEach { rowIds ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    rowIds.forEach { idx ->
                        val selected = me.avatarId == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                                .profilePress {
                                    scope.launch { Repo.updateAvatar(idx) }
                                }
                        ) {
                            AvatarBadge(
                                username = me.username,
                                avatarId = idx,
                                sizeDp = 52
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Coding Handles",
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmField(
                value = cfHandle,
                onChange = { cfHandle = it },
                label = "CF",
                modifier = Modifier.weight(1f)
            )
            SmField(
                value = ccHandle,
                onChange = { ccHandle = it },
                label = "CC",
                modifier = Modifier.weight(1f)
            )
            SmField(
                value = lcHandle,
                onChange = { lcHandle = it },
                label = "LC",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        PillButton(
            text = if (savingHandles) "Saving..." else "Save Handles",
            primary = false,
            enabled = !savingHandles,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                savingHandles = true
                scope.launch {
                    try {
                        FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(me.uid)
                            .update(
                                mapOf(
                                    "cf" to cfHandle.trim(),
                                    "cc" to ccHandle.trim(),
                                    "lc" to lcHandle.trim()
                                )
                            ).await()
                        statusMsg = "Handles updated"
                    } catch (_: Exception) {
                        statusMsg = "Failed to update handles"
                    }
                    savingHandles = false
                }
            }
        )

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Your Groups",
            color = Mute,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            me.codes.forEach { code ->
                val isCurrent = code == me.active
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isCurrent) Color(0x24FFFFFF) else GlassFill)
                        .border(1.dp, if (isCurrent) Color.White else GlassLine, RoundedCornerShape(16.dp))
                        .clickable {
                            scope.launch {
                                Repo.switchGroup(code)
                                onDismiss()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = groupNames[code] ?: code,
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = code,
                            color = Mute,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TextButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Group Code", code))
                            statusMsg = "Copied $code"
                        }
                    ) {
                        Text("Copy", color = Good, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    if (me.codes.size > 1) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val err = Repo.leaveGroup(code)
                                    if (err != null) statusMsg = err
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Leave group",
                                tint = Bad,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SmField(
            value = groupInput,
            onChange = { groupInput = it; statusMsg = null },
            label = "Group code or new group name",
            caps = KeyboardCapitalization.Words
        )

        if (statusMsg != null) {
            Spacer(Modifier.height(6.dp))
            Text(statusMsg!!, color = Good, fontSize = 12.sp)
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(
                text = "Join",
                modifier = Modifier.weight(1f),
                onClick = {
                    scope.launch {
                        val err = Repo.joinGroup(groupInput)
                        if (err != null) statusMsg = err else onDismiss()
                    }
                }
            )
            PillButton(
                text = "Create",
                primary = false,
                modifier = Modifier.weight(1f),
                onClick = {
                    scope.launch {
                        val err = Repo.createGroup(groupInput)
                        if (err != null) statusMsg = err else onDismiss()
                    }
                }
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AddGoalDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val defaultDue = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("5") }
    var due by remember { mutableStateOf(defaultDue) }
    var dueTime by remember { mutableStateOf("23:59") }
    var remindMins by remember { mutableIntStateOf(30) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val reminderOptions = listOf(
        0 to "Off",
        15 to "15m",
        30 to "30m",
        60 to "1h"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF181820),
        titleContentColor = Ink,
        textContentColor = Ink,
        title = { Text("New Goal", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                SmField(
                    value = title,
                    onChange = { title = it; errorMsg = null },
                    label = "Goal title",
                    caps = KeyboardCapitalization.Sentences
                )
                SmField(
                    value = target,
                    onChange = { target = it.filter(Char::isDigit) },
                    label = "Target count"
                )
                SmField(
                    value = due,
                    onChange = { due = it },
                    label = "Due date (YYYY-MM-DD)"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Due time", color = Mute, fontSize = 12.sp)
                    TextButton(
                        onClick = {
                            val parts = dueTime.split(":")
                            val hour = parts.getOrNull(0)?.toIntOrNull() ?: 23
                            val minute = parts.getOrNull(1)?.toIntOrNull() ?: 59
                            TimePickerDialog(
                                context,
                                { _, selectedHour, selectedMinute ->
                                    dueTime = String.format(
                                        Locale.US,
                                        "%02d:%02d",
                                        selectedHour,
                                        selectedMinute
                                    )
                                },
                                hour,
                                minute,
                                true
                            ).show()
                        }
                    ) {
                        Text(dueTime, color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Reminder before due", color = Mute, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reminderOptions.forEach { (mins, label) ->
                        val active = remindMins == mins
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (active) Color.White else GlassFill)
                                .clickable { remindMins = mins }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.Black else Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                if (errorMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMsg!!, color = Bad, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            PillButton(
                text = "Save",
                onClick = {
                    scope.launch {
                        val err = Repo.addTask(
                            context = context,
                            title = title,
                            total = target.toIntOrNull() ?: 1,
                            due = due.trim().substringBefore(' '),
                            icon = 0,
                            remindBeforeMins = remindMins,
                            dueTime = dueTime
                        )
                        if (err != null) errorMsg = err else onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Mute, maxLines = 1, softWrap = false)
            }
        }
    )
}

@Composable
private fun FocusTimerDialog(
    initialTaskTitle: String,
    myTasks: List<GoalTask>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    var taskLabel by remember { mutableStateOf(initialTaskTitle) }
    var durationMins by remember { mutableIntStateOf(25) }
    var secondsLeft by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        if (running) {
            Repo.setFocusingTask(taskLabel.ifBlank { "Focus" })
            while (running && secondsLeft > 0) {
                delay(1000L)
                secondsLeft -= 1
            }
            if (secondsLeft <= 0) {
                runCatching { hostActivity?.stopLockTask() }
                running = false
                Repo.setFocusingTask("")
            }
        } else {
            Repo.setFocusingTask("")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { hostActivity?.stopLockTask() }
            scope.launch { Repo.setFocusingTask("") }
        }
    }

    val mins = secondsLeft / 60
    val secs = secondsLeft % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    AlertDialog(
        onDismissRequest = {
            runCatching { hostActivity?.stopLockTask() }
            running = false
            onDismiss()
        },
        containerColor = Color(0xFF181820),
        titleContentColor = Ink,
        textContentColor = Ink,
        title = { Text("Focus Timer", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = formatted,
                    color = if (running) Good else Ink,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "While running, Android pins Streakmates. You can exit pinning using your phone's unpin gesture.",
                    color = Mute,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 25, 45, 60).forEach { mOpt ->
                        val active = durationMins == mOpt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (active) Color.White else GlassFill)
                                .clickable(enabled = !running) {
                                    durationMins = mOpt
                                    secondsLeft = mOpt * 60
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mOpt}m",
                                color = if (active) Color.Black else Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                SmField(
                    value = taskLabel,
                    onChange = { taskLabel = it },
                    label = "Task",
                    caps = KeyboardCapitalization.Sentences
                )
                if (myTasks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        myTasks.forEach { t ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(GlassFill)
                                    .clickable(enabled = !running) { taskLabel = t.title }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = t.title,
                                    color = Mute,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PillButton(
                text = if (running) "Pause" else "Start",
                onClick = {
                    if (running) {
                        runCatching { hostActivity?.stopLockTask() }
                        running = false
                    } else {
                        runCatching { hostActivity?.startLockTask() }
                        running = true
                    }
                }
            )
        },
        dismissButton = {
            TextButton(
                onClick = {
                    runCatching { hostActivity?.stopLockTask() }
                    running = false
                    onDismiss()
                }
            ) {
                Text("Close", color = Mute, maxLines = 1, softWrap = false)
            }
        }
    )
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
private suspend fun fetchMemberCodingSnapshot(member: Member): CodingSnapshot =
    withContext(Dispatchers.IO) {
        var cfRating: Int? = null
        var cfRank = ""
        var cfCount = 0

        var ccRating: Int? = null
        var ccStars = ""

        var lcRating: Int? = null
        var lcCount = 0

        if (member.cf.isNotBlank()) {
            val handle = member.cf.trim()
            try {
                val infoUrl = URL("https://codeforces.com/api/user.info?handles=$handle")
                val infoConn = (infoUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (infoConn.responseCode == 200) {
                    val body = infoConn.inputStream.bufferedReader().use { it.readText() }
                    val userObj = JSONObject(body).getJSONArray("result").getJSONObject(0)
                    val r = userObj.optInt("rating", 0)
                    if (r > 0) cfRating = r
                    cfRank = userObj.optString("rank", "")
                }
            } catch (_: Exception) {
            }

            try {
                val statusUrl = URL("https://codeforces.com/api/user.status?handle=$handle&from=1&count=1000")
                val statusConn = (statusUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (statusConn.responseCode == 200) {
                    val body = statusConn.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONObject(body).getJSONArray("result")
                    val solvedIds = HashSet<String>()
                    for (i in 0 until arr.length()) {
                        val sub = arr.getJSONObject(i)
                        if (sub.optString("verdict") == "OK") {
                            val prob = sub.optJSONObject("problem")
                            if (prob != null) {
                                solvedIds.add("${prob.optInt("contestId")}-${prob.optString("index")}")
                            }
                        }
                    }
                    cfCount = solvedIds.size
                }
            } catch (_: Exception) {
            }
        }

        if (member.cc.isNotBlank()) {
            val handle = member.cc.trim()
            try {
                val apiUrl = URL("https://codechef-api.vercel.app/handle/$handle")
                val conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val obj = JSONObject(body)
                    val r = obj.optInt("currentRating", 0)
                    if (r > 0) ccRating = r
                    ccStars = obj.optString("stars", "")
                }
            } catch (_: Exception) {
            }

            if (ccRating == null) {
                try {
                    val webUrl = URL("https://www.codechef.com/users/$handle")
                    val conn = (webUrl.openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    if (conn.responseCode == 200) {
                        val html = conn.inputStream.bufferedReader().use { it.readText() }
                        val ratingMatch = Regex("""rating-number[^>]*>\s*(\d+)""").find(html)
                        val parsed = ratingMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                        if (parsed != null && parsed > 0) ccRating = parsed
                        val starMatch = Regex("""(\d\s*★)""").find(html)
                        if (starMatch != null) ccStars = starMatch.groupValues[1].replace(" ", "")
                    }
                } catch (_: Exception) {
                }
            }
        }

        if (member.lc.isNotBlank()) {
            val handle = member.lc.trim()
            try {
                val url = URL("https://leetcode.com/graphql")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val payload = """{"query":"query(${'$'}u:String!){matchedUser(username:${'$'}u){submitStats{acSubmissionNum{difficulty count}}} userContestRanking(username:${'$'}u){rating}}","variables":{"u":"$handle"}}"""
                conn.outputStream.use { it.write(payload.toByteArray()) }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val data = JSONObject(body).getJSONObject("data")
                    val matched = data.optJSONObject("matchedUser")
                    if (matched != null) {
                        val nums = matched
                            .getJSONObject("submitStats")
                            .getJSONArray("acSubmissionNum")
                        for (i in 0 until nums.length()) {
                            val entry = nums.getJSONObject(i)
                            if (entry.optString("difficulty") == "All") {
                                lcCount = entry.optInt("count", 0)
                                break
                            }
                        }
                    }
                    val contest = data.optJSONObject("userContestRanking")
                    if (contest != null && !contest.isNull("rating")) {
                        val rawRating = contest.optDouble("rating", 0.0)
                        if (rawRating > 0.0) lcRating = rawRating.roundToInt()
                    }
                }
            } catch (_: Exception) {
            }
        }

        CodingSnapshot(
            cfRating = cfRating,
            cfRank = cfRank,
            cfSolved = cfCount,
            ccRating = ccRating,
            ccStars = ccStars,
            lcRating = lcRating,
            lcSolved = lcCount,
            totalSolved = cfCount + lcCount
        )
    }

