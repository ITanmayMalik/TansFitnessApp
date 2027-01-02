package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration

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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.md)
                .padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            ScreenHeader("Research & medical guidance", "Evidence-informed starting guidance for your exercise plan.")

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
                linkLabel = "Royal Osteoporosis Society. Safe bone exercise",
                url = ROS_BONE_URL,
            )

            GuidanceCard(
                badge = "ADDITIONAL REFERENCES",
                title = "Pelvic floor & blood pressure",
                body = "Exhale gently during effort, avoid heavy breath-holding/straining, and follow your clinician's pace guidance.",
                linkLabel = "St George's NHS. Pelvic organ prolapse",
                url = ST_GEORGES_PELVIC_URL,
                secondaryLink = "American Heart Association. BP & activity" to AHA_BP_URL,
            )

            PrimaryButton("Got it", onDismiss)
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
    AppCard {
        InfoPill(badge)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GuidanceLink(linkLabel, url)
        if (secondaryLink != null) GuidanceLink(secondaryLink.first, secondaryLink.second)
    }
}

@Composable
private fun GuidanceLink(label: String, url: String) {
    val uriHandler = LocalUriHandler.current
    TextButton(
        // A phone without a browser cannot open the link; the sheet stays as it is.
        onClick = { runCatching { uriHandler.openUri(url) } },
        contentPadding = PaddingValues(vertical = Space.xxs),
        modifier = Modifier.heightIn(min = Space.xxl),
    ) {
        Text(label, textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.labelLarge)
    }
}
