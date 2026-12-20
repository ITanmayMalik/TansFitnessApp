package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val WHC_BMS_URL =
    "https://www.womens-health-concern.org/wp-content/uploads/2026/09/29-NEW-WHC-FACTSHEET-Exercise-in-menopause-SEPT2026-B.pdf"
private const val NHS_GUIDELINES_URL =
    "https://www.nhs.uk/live-well/exercise/physical-activity-guidelines-for-adults-aged-19-to-64/"
private const val ROS_BONES_URL =
    "https://theros.org.uk/information-and-support/exercise/how-to-exercise-safely-for-bones/"
private const val PELVIC_NHS_URL =
    "https://www.stgeorges.nhs.uk/service/living-with-and-beyond-cancer-2/supporting-pelvic-health-abdominal-related-concerns-sparc/pelvic-organ-prolapse-saprc/"
private const val AHA_BP_URL =
    "https://www.heart.org/en/health-topics/high-blood-pressure/changes-you-can-make-to-manage-high-blood-pressure/getting-active-to-control-high-blood-pressure"

@Composable
internal fun GuidanceSourcesDialog(onDismiss: () -> Unit) {
    var showUrls by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Research & medical guidance") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "SteadyRise provides general fitness guidance — not medical diagnosis or treatment. Check with a doctor, physiotherapist, or pelvic-health specialist if you have heart or blood-pressure concerns, osteoporosis or prior fractures, pelvic-floor or prolapse symptoms, dizziness, or persistent joint pain.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Women’s Health Concern / British Menopause Society (Sept 2026)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Recommends combining strength, walking/steps, and restorative movement — starting with manageable activity and progressing gradually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("NHS Physical Activity Guidelines (adults 19–64)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Recommends working all major muscle groups on at least 2 days a week and aiming for 150 minutes of moderate activity (or 75 minutes vigorous) across the week. SteadyRise treats this as a gradual individual goal, never a mandatory starting prescription.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Specialist safety references", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "• Royal Osteoporosis Society — exercising safely for bones\n• St George’s NHS — pelvic organ prolapse guidance\n• American Heart Association — activity and blood pressure",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showUrls) {
                    HorizontalDivider()
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SourceLink("WHC / BMS Factsheet (PDF)", WHC_BMS_URL)
                            SourceLink("NHS 19–64 Activity Guidelines", NHS_GUIDELINES_URL)
                            SourceLink("Royal Osteoporosis Society", ROS_BONES_URL)
                            SourceLink("St George’s NHS Pelvic Health", PELVIC_NHS_URL)
                            SourceLink("American Heart Association", AHA_BP_URL)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { showUrls = !showUrls }) {
                Text(if (showUrls) "Hide links" else "View source links")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun SourceLink(label: String, url: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}
