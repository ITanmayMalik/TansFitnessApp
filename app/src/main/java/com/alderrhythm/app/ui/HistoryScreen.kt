package com.alderrhythm.app.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface FeedItem {
    val key: String
    val timestamp: Long

    data class Strength(val workout: Workout) : FeedItem {
        override val key = "w-${workout.id}"
        override val timestamp = workout.finishedAt ?: workout.startedAt
    }

    data class Gps(val session: GpsSession) : FeedItem {
        override val key = "g-${session.id}"
        override val timestamp = session.startedAt
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryScreen(
    state: FitnessState,
    unit: WeightUnit,
    onOpenRoute: (GpsSession) -> Unit,
    onToggleActivityCheer: (String) -> Unit,
    onEnableFollowers: (Boolean) -> Unit,
    onAddBuddy: (String, String) -> Unit,
    onRemoveBuddy: (String) -> Unit,
    onToggleBuddyCheer: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDark.current
    val today = remember { LocalDate.now() }
    val points = remember(state, today) { GamificationEngine.pointsSummary(state, today) }
    val badges = remember(state, today) { GamificationEngine.badges(state, today) }
    val sevenDays = remember(state, today) { GamificationEngine.lastSevenDays(state, today) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Timeline, 1 = Badges, 2 = Circle
    var showAddBuddy by rememberSaveable { mutableStateOf(false) }
    var buddyName by rememberSaveable { mutableStateOf("") }
    var buddyRole by rememberSaveable { mutableStateOf("") }

    val feed = remember(state.history, state.gpsSessions) {
        (state.history.map { FeedItem.Strength(it) } + state.gpsSessions.map { FeedItem.Gps(it) })
            .sortedByDescending { it.timestamp }
    }
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }

    val awards = remember(state) { GamificationEngine.activityAwards(state) }
    val awardByKey = awards.values.associate { it.key to it.points }
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf(false) }
    if (shareError) AlertDialog(
        onDismissRequest = { shareError = false }, title = { Text("Could not share the image") },
        confirmButton = { TextButton(onClick = { shareError = false }) { Text("OK") } },
    )

    if (showAddBuddy) {
        AlertDialog(
            onDismissRequest = { showAddBuddy = false },
            title = { Text("Add local buddy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stored 100% locally on this device (no cloud account).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = buddyName,
                        onValueChange = { buddyName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = buddyRole,
                        onValueChange = { buddyRole = it },
                        label = { Text("Goal or note (optional)") },
                        placeholder = { Text("Morning walker") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (buddyName.isNotBlank()) {
                            onAddBuddy(buddyName.trim(), buddyRole.trim())
                            buddyName = ""
                            buddyRole = ""
                            showAddBuddy = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddBuddy = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Activity & Rewards", style = MaterialTheme.typography.headlineLarge)
                SegmentedPillBar(
                    options = listOf("Summary", "Timeline", "Circle"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                )
            }
        }

        when (when (tab) { 0 -> 1; 1 -> 0; else -> 2 }) {
            0 -> {
                if (feed.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Your activity feed starts here", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Complete a workout or track a GPS walk/ride to earn points and unlock pink milestone badges.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(feed, key = FeedItem::key) { entry ->
                        val dateLabel = Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)
                        val cheered = entry.key in state.cheeredWorkoutIds
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shadowElevation = 2.dp,
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (entry) {
                                    is FeedItem.Strength -> {
                                        val w = entry.workout
                                        val pts = awardByKey[entry.key] ?: 0
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(w.plan.title, style = MaterialTheme.typography.titleLarge)
                                            }
                                            Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                Text(if (pts > 0) "+$pts pts" else "0 pts", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                        val setCount = "${w.sets.size} ${if (w.sets.size == 1) "set" else "sets"}"
                                        val status = if (w.endedEarly) "Partial · $setCount" else "$setCount completed"
                                        Text(
                                            "$status · ${w.activeMinutes()} min active" + when (w.feedback) { -1 -> " · felt easy"; 1 -> " · felt hard"; 0 -> " · felt just right"; else -> "" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = { onToggleActivityCheer(entry.key) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                RhythmIcon(RhythmSymbol.HEART, modifier = Modifier.size(16.dp), tint = if (cheered) PumpCoral else MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (cheered) "Cheered" else "Cheer")
                                            }
                                            OutlinedButton(
                                                enabled = !sharing,
                                                onClick = {
                                                    sharing = true
                                                    scope.launch {
                                                        try {
                                                            shareWorkoutImage(context, w, pts)
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            shareError = true
                                                        } finally {
                                                            sharing = false
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) { Text("Share summary") }
                                        }
                                    }
                                    is FeedItem.Gps -> {
                                        val s = entry.session
                                        val pts = awardByKey[entry.key] ?: 0
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(s.title, style = MaterialTheme.typography.titleLarge)
                                            }
                                            Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                Text(if (pts > 0) "+$pts pts" else "0 pts", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                        }
                                        OfflineFadedRouteMap(
                                            points = s.points,
                                            modifier = Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(16.dp))
                                                .clickable(onClickLabel = "Open route") { onOpenRoute(s) },
                                            mini = true,
                                        )
                                        Text(
                                            "${"%.2f".format(s.distanceMeters / 1000.0)} km · ${formatClock(s.durationSeconds)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = { onToggleActivityCheer(entry.key) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                RhythmIcon(RhythmSymbol.HEART, modifier = Modifier.size(16.dp), tint = if (cheered) PumpCoral else MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (cheered) "Cheered" else "Cheer")
                                            }
                                            OutlinedButton(
                                                onClick = { onOpenRoute(s) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) { Text("Open route") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // Pump House Reward/Reward Points Hero Card
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(pumpRewardGradient(dark))
                            .padding(20.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("Your Vitality Points", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${points.totalPoints} pts", style = MaterialTheme.typography.displaySmall)
                                    Text("Level ${points.level} · ${points.levelTitle}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                Box(
                                    Modifier.size(58.dp).clip(CircleShape).background(PumpGold),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    RhythmIcon(RhythmSymbol.TROPHY, modifier = Modifier.size(28.dp), tint = Color.White)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (points.weeklyPoints.toFloat() / points.weeklyTarget.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                                color = if (dark) PumpCoral else PumpInk,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("This week's points", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${points.weeklyPoints}/${points.weeklyTarget} pts", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // This week at a glance
                item {
                    val weekDays = sevenDays
                    val weekStart = today.minusDays(6)
                    val zone = ZoneId.systemDefault()
                    val weekWorkouts = state.history.count { w -> w.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() >= weekStart } == true }
                    val weekMinutes = weekDays.sumOf { it.minutes }
                    val weekSteps = weekDays.sumOf { it.steps }
                    val weekKm = state.gpsSessions.filter { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() >= weekStart }.sumOf { it.distanceMeters } / 1000.0
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 1.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (today in awards) Text(
                                "You already earned today's workout points.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text("Past 7 days", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                SummaryStat("$weekWorkouts", "Workouts")
                                SummaryStat("$weekMinutes", "Active min")
                                SummaryStat("%,d".format(weekSteps), "Steps")
                                SummaryStat("%.1f".format(weekKm), "km")
                            }
                        }
                    }
                }

                if (state.gpsSessions.isNotEmpty()) item {
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Recent routes", style = MaterialTheme.typography.titleMedium)
                            state.gpsSessions.take(3).forEach { route ->
                                TextButton(
                                    onClick = { onOpenRoute(route) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text("${route.title} · ${"%.2f".format(route.distanceMeters / 1000.0)} km")
                                }
                            }
                        }
                    }
                }

                // 7-Day Activity Capsule Chart
                item {
                    val maxKcal = sevenDays.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Last 7 days · Steps", style = MaterialTheme.typography.titleMedium)
                            Row(
                                Modifier.fillMaxWidth().height(88.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                sevenDays.forEachIndexed { idx, d ->
                                    val frac = (d.steps.toFloat() / maxKcal.toFloat()).coerceIn(0.08f, 1f)
                                    val barColor = if (idx % 2 == 1) PumpCoral else if (dark) Color(0xFFE9EDF7) else PumpInk
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(
                                            Modifier.width(14.dp).height(64.dp).clip(RoundedCornerShape(99.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.BottomCenter,
                                        ) {
                                            Box(Modifier.fillMaxWidth().fillMaxHeight(frac).clip(RoundedCornerShape(99.dp)).background(barColor))
                                        }
                                        Text(d.label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // 8 Pink Squircle Badges Grid (Pump House Profile/Jounery style)
                item {
                    Text(
                        "Badges (${badges.count { it.unlocked }}/${badges.size} earned)",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        badges.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { badge ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(22.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        shadowElevation = 1.dp,
                                    ) {
                                        Column(
                                            Modifier.padding(14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(58.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(
                                                        if (badge.unlocked) pumpBadgeGradient()
                                                        else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                RhythmIcon(
                                                    badgeSymbol(badge.id),
                                                    modifier = Modifier.size(26.dp),
                                                    tint = if (badge.unlocked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(badge.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                                            Text(badge.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                            Text(
                                                if (badge.unlocked) "Unlocked" else "${badge.current}/${badge.target}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (badge.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Local-only Optional Followers / Accountability Circle (NO backend!)
                item {
                    if (!state.followersEnabled) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Optional local circle", style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "Turn on a private, on-device accountability circle to cheer buddies and keep workout motivation fun on this device.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { onEnableFollowers(true) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                ) { Text("Turn on local circle", fontWeight = FontWeight.Bold) }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Your circle (${state.followers.size})", style = MaterialTheme.typography.titleLarge)
                                FilledTonalButton(
                                    onClick = { showAddBuddy = true },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("+ Add buddy") }
                            }
                            Text(
                                "100% local on this device. Share your recap cards anytime using Android Share.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (state.followersEnabled) {
                    items(state.followers, key = FollowerBuddy::id) { buddy ->
                        val isPink = state.followers.indexOf(buddy) % 2 == 0
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(999.dp),
                            color = if (isPink) PumpCoral else if (dark) PumpInkSurface else PumpInk,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(buddy.avatarInitials, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(buddy.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                    Text(
                                        "${buddy.role} · ${buddy.weeklyWorkouts} sessions",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.88f),
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onToggleBuddyCheer(buddy.id) },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color.White,
                                        contentColor = if (isPink) PumpCoralDeep else PumpInk,
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (buddy.cheeredToday) "Sent ♥" else "Cheer") }
                            }
                        }
                    }
                    item {
                        TextButton(
                            onClick = { onEnableFollowers(false) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Hide followers circle") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
