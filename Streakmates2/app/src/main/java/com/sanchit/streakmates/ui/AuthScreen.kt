package com.sanchit.streakmates.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanchit.streakmates.data.Repo
import kotlinx.coroutines.launch

@Composable
fun AuthScreen() {
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf("login") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var cf by remember { mutableStateOf("") }
    var cc by remember { mutableStateOf("") }
    var lc by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return

        scope.launch {
            busy = true
            error = ""

            val result: String? = try {
                when (mode) {
                    "login" -> Repo.signIn(email, password)
                    "join" -> Repo.signUp(
                        username = username,
                        email = email,
                        password = password,
                        createNewGroup = false,
                        groupInput = code,
                        cf = cf,
                        cc = cc,
                        lc = lc
                    )
                    else -> Repo.signUp(
                        username = username,
                        email = email,
                        password = password,
                        createNewGroup = true,
                        groupInput = groupName,
                        cf = cf,
                        cc = cc,
                        lc = lc
                    )
                }
            } catch (e: Exception) {
                e.localizedMessage ?: "Something went wrong."
            }

            error = result.orEmpty()
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))

        Glass(Modifier.fillMaxWidth().widthIn(max = 420.dp)) {
            Text("Streakmates", fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(
                "Set goals with your group. Everyone sees who did the work.",
                color = Mute,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(16.dp))

            Seg(
                listOf(
                    "login" to "Log in",
                    "join" to "Join group",
                    "create" to "Create group"
                ),
                mode
            ) {
                mode = it
                error = ""
            }

            if (mode == "join") {
                SmField(
                    value = code,
                    onChange = { code = it },
                    label = "Group code",
                    caps = KeyboardCapitalization.Characters
                )
            }

            if (mode == "create") {
                SmField(
                    value = groupName,
                    onChange = { groupName = it },
                    label = "Group name",
                    caps = KeyboardCapitalization.Words
                )
            }

            if (mode != "login") {
                SmField(
                    value = username,
                    onChange = { username = it },
                    label = "Username",
                    caps = KeyboardCapitalization.Words
                )
            }

            SmField(
                value = email,
                onChange = { email = it },
                label = "Email",
                caps = KeyboardCapitalization.None
            )
            SmField(
                value = password,
                onChange = { password = it },
                label = "Password",
                password = true
            )

            if (mode != "login") {
                SmField(cf, { cf = it }, "Codeforces handle (optional)")
                SmField(cc, { cc = it }, "CodeChef handle (optional)")
                SmField(lc, { lc = it }, "LeetCode username (optional)")
            }

            Text(
                text = error,
                color = Bad,
                fontSize = 13.sp,
                modifier = Modifier
                    .padding(start = 6.dp, top = 10.dp, bottom = 10.dp)
                    .heightIn(min = 20.dp)
            )

            PillButton(
                text = if (busy) {
                    "Working..."
                } else {
                    when (mode) {
                        "login" -> "Log in"
                        "join" -> "Join group"
                        else -> "Create group"
                    }
                },
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(32.dp))
    }
}