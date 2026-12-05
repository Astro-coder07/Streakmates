package com.sanchit.streakmates.data

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class AlarmActivity : Activity() {
    private val ink = Color.rgb(247, 248, 252)
    private val muted = Color.rgb(169, 179, 197)
    private val orange = Color.rgb(255, 143, 66)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(11, 15, 24)
        window.navigationBarColor = Color.rgb(11, 15, 24)

        val taskTitle = intent.getStringExtra("taskTitle") ?: "Goal deadline"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(34), dp(26), dp(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.rgb(11, 15, 24),
                    Color.rgb(24, 25, 43),
                    Color.rgb(40, 24, 29)
                )
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        content.addView(label("STREAKMATES  •  FOCUS ALERT", 12f, orange, true).apply {
            letterSpacing = 0.12f
        }, matchWidth())
        content.addView(space(22))

        content.addView(TextView(this).apply {
            text = "🔥"
            textSize = 42f
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 99, 71), Color.rgb(255, 157, 62))
            ).apply { shape = GradientDrawable.OVAL }
        }, LinearLayout.LayoutParams(dp(92), dp(92)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        content.addView(space(25))

        content.addView(label(
            intent.getStringExtra("alarm_header") ?: "Time to keep your streak alive",
            27f,
            ink,
            true
        ), matchWidth())
        content.addView(space(12))

        val taskCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(17), dp(20), dp(17))
            background = GradientDrawable().apply {
                setColor(Color.argb(34, 255, 255, 255))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.argb(75, 255, 255, 255))
            }
        }
        taskCard.addView(label("YOUR GOAL", 11f, muted, true), matchWidth())
        taskCard.addView(space(7))
        taskCard.addView(label(taskTitle, 19f, ink, true), matchWidth())
        taskCard.addView(space(8))
        taskCard.addView(label(
            intent.getStringExtra("alarm_body") ?: "Take a moment to make progress on your goal.",
            14f,
            muted,
            false
        ), matchWidth())
        content.addView(taskCard, matchWidth())

        content.addView(space(27))
        content.addView(actionButton("Stop alarm", Color.rgb(221, 73, 83), ink) {
            sendAlarmAction(AlarmReceiver.ACTION_DISMISS)
        }, matchWidth())
        content.addView(space(11))
        content.addView(actionButton("Snooze for 10 minutes", Color.rgb(56, 64, 83), ink) {
            sendAlarmAction(AlarmReceiver.ACTION_SNOOZE)
        }, matchWidth())

        if (intent.getStringExtra("taskId").orEmpty().isNotBlank() &&
            intent.getStringExtra("groupCode").orEmpty().isNotBlank()
        ) {
            content.addView(space(11))
            content.addView(actionButton("Log +1 progress", Color.rgb(255, 143, 66), Color.BLACK) {
                sendAlarmAction(AlarmReceiver.ACTION_LOG_ONE)
            }, matchWidth())
        }

        content.addView(space(19))
        content.addView(label("One small step keeps the streak going.", 12f, muted, false), matchWidth())

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun actionButton(
        textValue: String,
        color: Int,
        textColor: Int,
        action: () -> Unit
    ) = TextView(this).apply {
        text = textValue
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(textColor)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(18).toFloat()
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun space(heightDp: Int) = TextView(this).apply {
        height = dp(heightDp)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun sendAlarmAction(action: String) {
        sendBroadcast(Intent(this, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra("notifId", intent.getIntExtra("dismiss_alarm_id", 1001))
            putExtra("taskId", intent.getStringExtra("taskId"))
            putExtra("taskTitle", intent.getStringExtra("taskTitle"))
            putExtra("groupCode", intent.getStringExtra("groupCode"))
        })
        finish()
    }
}
