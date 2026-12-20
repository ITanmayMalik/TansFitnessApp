package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private const val WHC_BMS_URL =
    "https://www.womens-health-concern.org/wp-content/uploads/2026/09/29-NEW-WHC-FACTSHEET-Exercise-in-menopause-SEPT2026-B.pdf"
private const val NHS_GUIDELINES_URL =
    "https://www.nhs.uk/live-well/exercise/physical-activity-guidelines-for-adults-aged-19-to-64/"
private const val ROS_BONE_URL =
    "https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/"
private const val ST_GEORGES_PELVIC_URL =
    "https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/"
private const val AHA_BP_URL =
    "https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuidanceBottomSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Research & medical guidance", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Evidence-informed starting guidance — never a medical prescription or diagnosis.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            GuidanceCard(
                badge = "MENOPAUSE EXERCISE",
                title = "WHC / British Menopause Society (Sept 2026)",
                body = "Recommends combining strength work, regular walking/steps, and restorative movement. Start with manageable sessions and progress gradually as comfort builds.",
                linkLabel = "Open WHC / BMS PDF factsheet",
                url = WHC_BMS_URL,
            )

            GuidanceCard(
                badge = "ADULT ACTIVITY TARGET",
                title = "NHS Guidelines (Adults 19–64)",
                body = "Aim for muscle-strengthening activities covering major muscle groups on at least 2 days/week and build gradually toward 150 minutes of moderate activity (or 75 vigorous) across the week. Treat this as a flexible goal, not a mandatory starting point.",
                linkLabel = "Open NHS physical activity guidelines",
                url = NHS_GUIDELINES_URL,
            )

            GuidanceCard(
                badge = "SAFETY & SPECIALISTS",
                title = "Bone, pelvic-floor & heart care",
                body = "If you have osteoporosis, prior fractures, pelvic-floor symptoms (heaviness, leaking, prolapse), heart conditions, high blood pressure, dizziness, or chest pain, check with a GP, clinician, or pelvic-health physiotherapist before progressing intensity.",
                linkLabel = "Royal Osteoporosis Society — Safe bone exercise",
                url = ROS_BONE_URL,
            )

            GuidanceCard(
                badge = "ADDITIONAL REFERENCES",
                title = "Pelvic floor & blood pressure",
                body = "Exhale gently during effort, avoid heavy breath-holding/straining, and follow your clinician's pace guidance.",
                linkLabel = "St George's NHS — Pelvic organ prolapse",
                url = ST_GEORGES_PELVIC_URL,
                secondaryLink = "American Heart Association — BP & activity" to AHA_BP_URL,
            )

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Got it") }
        }
    }
}

@Composable
private fun GuidanceCard(
    badge: String,
    title: String,
    body: String,
    linkLabel: String,
    url: String,
    secondaryLink: Pair<String, String>? = null,
) {
    val uriHandler = LocalUriHandler.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer {
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(url) } },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(linkLabel, textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (secondaryLink != null) {
                SelectionContainer {
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri(secondaryLink.second) } },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(secondaryLink.first, textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
