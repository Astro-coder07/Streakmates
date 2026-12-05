package com.sanchit.streakmates.data.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sanchit.streakmates.MainActivity

class StreakmatesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("sm_widget", Context.MODE_PRIVATE)
        val groupName = prefs.getString("groupName", "Streakmates") ?: "Streakmates"
        val pct = prefs.getInt("groupPct", 0)
        val nextGoal = prefs.getString("nextGoal", "All goals on track") ?: "All goals on track"
        val streak = prefs.getInt("streakDays", 0)

        provideContent {
            WidgetBody(groupName, pct, nextGoal, streak)
        }
    }

    @Composable
    private fun WidgetBody(groupName: String, pct: Int, nextGoal: String, streak: Int) {
        val white = ColorProvider(day = Color.White, night = Color.White)
        val mint = ColorProvider(day = Color(0xFF7CE3C2), night = Color(0xFF7CE3C2))
        val muted = ColorProvider(day = Color(0xFFA0A0AB), night = Color(0xFFA0A0AB))

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF16161A))
                .clickable(actionStartActivity<MainActivity>())
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = groupName,
                    style = TextStyle(
                        color = white,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    text = "${streak}d streak",
                    style = TextStyle(
                        color = mint,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = "$pct% Group Goals Done",
                style = TextStyle(
                    color = white,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = "Next: $nextGoal",
                maxLines = 1,
                style = TextStyle(
                    color = muted,
                    fontSize = 12.sp
                )
            )
        }
    }
}

class StreakmatesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakmatesWidget()
}