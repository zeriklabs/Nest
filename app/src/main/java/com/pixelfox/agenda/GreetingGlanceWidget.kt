package com.pixelfox.agenda

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.LocalContext

class GreetingGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
        val inviteCount = prefs.getInt("invite_count_cached", 0)

        provideContent {
            if (inviteCount < GreetingWidgetProvider.INVITE_GOAL) {
                LockedGreetingContent(inviteCount)
            } else {
                UnlockedGreetingContent()
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun UnlockedGreetingContent() {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("AgendaPrefs", Context.MODE_PRIVATE)
    val username = prefs.getString("username", context.getString(R.string.default_username)) ?: ""
    val firstName = if (username.trim().contains(" ")) username.trim().split("\\s+".toRegex())[0] else username

    // Lógica para obtener tareas de hoy
    val cal = java.util.Calendar.getInstance()
    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
    val month = cal.get(java.util.Calendar.MONTH)

    val tasks = StorageHelper.loadTasks(context) ?: emptyList()
    var todayExams = 0
    var todayEvents = 0
    var todayTasks = 0
    var tomorrowTotal = 0

    val tomorrowCal = java.util.Calendar.getInstance()
    tomorrowCal.add(java.util.Calendar.DAY_OF_YEAR, 1)

    val completedOccurrences =
        com.pixelfox.agenda.utils.RecurringReminderHelper.buildCompletedOccurrenceKeys(tasks)

    tasks.filter { !it.isCompleted }.forEach { r ->
        if (com.pixelfox.agenda.utils.DateUtils.isReminderOnDay(r, cal)
            && !com.pixelfox.agenda.utils.RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, cal)
        ) {
            when {
                Reminder.CATEGORY_EXAM.equals(r.category, ignoreCase = true) -> todayExams++
                Reminder.CATEGORY_EVENT.equals(r.category, ignoreCase = true) -> todayEvents++
                else -> todayTasks++
            }
        } else if (com.pixelfox.agenda.utils.DateUtils.isReminderOnDay(r, tomorrowCal)
            && !com.pixelfox.agenda.utils.RecurringReminderHelper.isOccurrenceCompleted(completedOccurrences, r, tomorrowCal)
        ) {
            tomorrowTotal++
        }
    }

    val totalTodayPending = todayExams + todayEvents + todayTasks
    val hasExamToday = todayExams > 0

    val dayFormat = java.text.SimpleDateFormat("EEEE, d 'de' MMMM", java.util.Locale.getDefault())
    val fullDateStr = dayFormat.format(cal.time).uppercase(java.util.Locale.getDefault())

    val seasonIcon = when (month) {
        in 2..4 -> R.drawable.ic_spring
        in 5..7 -> R.drawable.ic_summer
        in 8..10 -> R.drawable.ic_autumn
        else -> R.drawable.ic_winter
    }

    val prefixGreeting = when (hour) {
        in 5..11 -> "¡Buenos días"
        in 12..18 -> "¡Buenas tardes"
        else -> "¡Buenas noches"
    }
    val fullNameGreeting = "$prefixGreeting, $firstName!"

    val quote = if (totalTodayPending == 0 && tomorrowTotal > 0) {
        if (tomorrowTotal <= 3) {
            "Para mañana tienes $tomorrowTotal pendientes."
        } else {
            "¡Descansa! Para mañana tienes $tomorrowTotal pendientes."
        }
    } else {
        GreetingManager.getWidgetQuote(context, totalTodayPending, hasExamToday)
    }

    val badgeText = when {
        todayExams > 0 -> if (todayExams == 1) "Examen programado hoy" else "Hoy tienes $todayExams exámenes programados"
        todayEvents > 0 -> if (todayEvents == 1) "1 evento programado hoy" else "Hoy tienes $todayEvents eventos programados"
        todayTasks > 0 -> "Tienes $todayTasks " + if (todayTasks == 1) "tarea pendiente hoy" else "tareas pendientes hoy"
        tomorrowTotal > 0 -> "Mañana tienes $tomorrowTotal " + if (tomorrowTotal == 1) "pendiente" else "pendientes"
        else -> "No tienes pendientes hoy ✨"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_greeting_card_bg))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionStartActivity(Intent(context, MainMenu::class.java)))
    ) {
        // Top Row: Avatar + Date
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Marco de Avatar y Foto Placeholder
            androidx.glance.layout.Box(
                modifier = GlanceModifier
                    .background(ImageProvider(R.drawable.widget_avatar_ring_bg))
                    .padding(2.dp)
            ) {
                Image(
                    provider = ImageProvider(R.drawable.widget_sample_avatar),
                    contentDescription = "Avatar",
                    modifier = GlanceModifier.width(36.dp).height(36.dp)
                )
            }

            // Separador Vertical
            Spacer(modifier = GlanceModifier.width(8.dp))
            androidx.glance.layout.Box(
                modifier = GlanceModifier.width(1.dp).height(22.dp).background(Color(0x33FFFFFF))
            ) {}
            Spacer(modifier = GlanceModifier.width(8.dp))

            // Estación y Fecha
            Row(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    provider = ImageProvider(seasonIcon),
                    contentDescription = null,
                    modifier = GlanceModifier.width(15.dp).height(15.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(day = Color.White, night = Color.White))
                )
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = fullDateStr,
                style = TextStyle(
                    color = ColorProvider(day = Color.White, night = Color.White),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
                )
            }
        }

        // Middle Row: Greeting and Quote
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fullNameGreeting,
                style = TextStyle(
                    color = ColorProvider(day = Color.White, night = Color.White),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(3.dp))
            Text(
                text = quote,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xB0FFFFFF), night = Color(0xB0FFFFFF)),
                    fontSize = 12.5.sp
                ),
                maxLines = 2
            )
        }

        // Horizontal Divider
        androidx.glance.layout.Box(
            modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(Color(0x33FFFFFF))
        ) {}
        Spacer(modifier = GlanceModifier.height(6.dp))

        // Bottom Row: Badge and Chevron
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_reminder_outline),
                contentDescription = null,
                modifier = GlanceModifier.width(16.dp).height(16.dp),
                colorFilter = ColorFilter.tint(ColorProvider(day = Color(0xB0FFFFFF), night = Color(0xB0FFFFFF)))
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = badgeText,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xB0FFFFFF), night = Color(0xB0FFFFFF)),
                    fontSize = 12.sp
                ),
                maxLines = 1
            )
            
            Spacer(modifier = GlanceModifier.defaultWeight())
            
            Image(
                provider = ImageProvider(R.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = GlanceModifier
                    .width(26.dp)
                    .height(26.dp)
                    .background(ImageProvider(R.drawable.widget_circle_arrow_bg))
                    .padding(5.dp),
                colorFilter = ColorFilter.tint(ColorProvider(day = Color(0xFF181a2c), night = Color(0xFFd7e3f7)))
            )
        }
    }
}

@androidx.compose.runtime.Composable
fun LockedGreetingContent(inviteCount: Int) {
    val context = LocalContext.current
    val inviteGoal = GreetingWidgetProvider.INVITE_GOAL

    val badgeText = "🔒 $inviteCount / $inviteGoal"
    val progressText = context.getString(R.string.widget_greeting_progress_format, inviteCount, inviteGoal)

    val remaining = inviteGoal - inviteCount
    val descText = if (inviteCount == 0) {
        context.resources.getQuantityString(R.plurals.widget_greeting_locked_desc_zero, remaining, remaining)
    } else {
        context.resources.getQuantityString(R.plurals.widget_greeting_locked_desc_more, remaining, remaining)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_main_background))
            .padding(18.dp)
            .clickable(actionStartActivity(Intent(context, SettingsActivity::class.java))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Row
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_lock),
                contentDescription = context.getString(R.string.app_name),
                modifier = GlanceModifier.width(20.dp).height(20.dp),
                colorFilter = ColorFilter.tint(ColorProvider(day = Color.White, night = Color.White))
            )

            Spacer(modifier = GlanceModifier.width(6.dp))

            Text(
                text = context.getString(R.string.widget_greeting_label),
                style = TextStyle(
                    color = ColorProvider(day = Color(0xFF64B5F6), night = Color(0xFF64B5F6)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.defaultWeight()
            )

            Text(
                text = badgeText,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xFF181a2c), night = Color(0xFFd7e3f7)),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier
                    .background(ImageProvider(R.drawable.widget_category_badge_bg))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        // Content Column
        Column(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.getString(R.string.widget_greeting_locked_title),
                style = TextStyle(
                    color = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF)),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            )

            Text(
                text = descText,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xB0FFFFFF), night = Color(0xB0FFFFFF)),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                ),
                modifier = GlanceModifier.padding(top = 6.dp),
                maxLines = 2
            )

            Text(
                text = progressText,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xFF64B5F6), night = Color(0xFF64B5F6)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.padding(top = 8.dp)
            )
        }
    }
}
