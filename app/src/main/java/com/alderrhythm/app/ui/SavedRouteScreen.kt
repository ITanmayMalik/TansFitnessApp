package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.GpsSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedRouteScreen(route: GpsSession, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mapBounds by remember { mutableStateOf(Rect.Zero) }
    var routeOnly by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        SectionBack("Activity", onBack)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(route.title, style = MaterialTheme.typography.headlineSmall)
            Text("${"%.2f".format(route.distanceMeters / 1000.0)} km · ${formatClock(route.durationSeconds)}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                SelectionChip(
                    selected = routeOnly, onClick = { routeOnly = !routeOnly },
                    label = { Text("Route only") }, modifier = Modifier.heightIn(min = 48.dp),
                )
                Button(
                    enabled = route.points.isNotEmpty() && !sharing,
                    onClick = {
                        sharing = true
                        error = null
                        scope.launch {
                            try {
                                shareRouteImage(context, route, captureRouteMap(context, mapBounds))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = "The image could not be shared."
                            } finally {
                                sharing = false
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Share map image") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (route.points.isEmpty()) {
            Text("No map points were saved for this activity.", Modifier.padding(16.dp))
        } else {
            TrackingMap(route.points, !routeOnly, follow = false, interactive = true,
                modifier = Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { mapBounds = it.boundsInWindow() },
            )
        }
    }
}
