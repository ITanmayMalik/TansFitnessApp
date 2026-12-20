package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.catalog.CatalogOrder
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.catalog.ReferenceExercise
import com.alderrhythm.app.catalog.catalogLabel
import com.alderrhythm.app.catalog.CatalogGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class LibraryDialog { ABOUT, CATEGORY, MUSCLE, EQUIPMENT, SORT }
private enum class LibraryGlyph { BOOK, SEARCH, CLOSE, BACK, NEXT, CHEVRON }

private const val clinicianNote =
    "If you have pain, an injury, or questions about which movements are appropriate for you, speak with a qualified clinician."
private const val MEDIA_SOURCE_URL =
    "https://github.com/hitmanrepo/open-exercise-illustrations/tree/2786aefa4b36a08faeca8114e0d1eb0af3ef6732"

@Volatile
private var cachedReferenceCatalog: ReferenceCatalog? = null
private val referenceCatalogLock = Any()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryScreen() {
    val media by rememberMediaCatalog()
    val assets = LocalContext.current.applicationContext.assets
    var attempt by remember { mutableIntStateOf(0) }
    val result by produceState<Result<ReferenceCatalog>?>(cachedReferenceCatalog?.let { Result.success(it) }, assets, attempt) {
        if (cachedReferenceCatalog != null && attempt == 0) {
            value = Result.success(cachedReferenceCatalog!!)
            return@produceState
        }
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                val loaded = cachedReferenceCatalog ?: synchronized(referenceCatalogLock) {
                    cachedReferenceCatalog ?: ReferenceCatalog.read(assets.open(ReferenceCatalog.ASSET_PATH))
                        .also { cachedReferenceCatalog = it }
                }
                Result.success(loaded)
            } catch (error: java.io.IOException) {
                Result.failure(error)
            } catch (error: IllegalArgumentException) {
                Result.failure(error)
            }
        }
    }

    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var muscle by rememberSaveable { mutableStateOf<String?>(null) }
    var equipment by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf(CatalogOrder.CATEGORY) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf<LibraryDialog?>(null) }
    var visualsOnly by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = detailId != null) { detailId = null }

    val catalog = result?.getOrNull()
    val selected = detailId?.let { catalog?.find(it) }
    if (selected != null) {
        key(selected.id) { LibraryDetail(selected) { detailId = null } }
        return
    }

    if (catalog == null) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LibraryHeader(onAbout = { dialog = LibraryDialog.ABOUT })
            if (result == null) {
                Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = "Loading exercise library" })
                }
            } else {
                LibraryMessage("Library unavailable", "The bundled exercise catalog could not be opened.") {
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
            }
        }
        if (dialog == LibraryDialog.ABOUT) LibraryAbout(0, 0) { dialog = null }
        return
    }

    val groups = remember(catalog, query, category, muscle, equipment, order, media, visualsOnly) {
        val all = catalog.browse(query, category, muscle, equipment, order)
        if (!visualsOnly) all
        else all.mapNotNull { group ->
            val matches = group.exercises.filter { media?.find(it.id) != null }
            if (matches.isEmpty()) null else CatalogGroup(group.category, matches)
        }
    }
    val count = groups.sumOf { it.exercises.size }
    val narrowed = query.isNotBlank() || category != null || muscle != null || equipment != null || visualsOnly
    val visualCount = remember(catalog, media) {
        catalog.browse().sumOf { group -> group.exercises.count { media?.find(it.id) != null } }
    }
    val reset = {
        query = ""
        category = null
        muscle = null
        equipment = null
        visualsOnly = false
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("library-header") {
            LibraryHeader(onAbout = { dialog = LibraryDialog.ABOUT })
        }
        item("library-search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyLarge,
                singleLine = true,
                label = { Text("Search exercises") },
                leadingIcon = { LibraryIcon(LibraryGlyph.SEARCH) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            LibraryIcon(LibraryGlyph.CLOSE, description = "Clear search")
                        }
                    }
                } else null,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
        }
        item("library-filters") {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryFilter("Category", category) { dialog = LibraryDialog.CATEGORY }
                LibraryFilter("Muscle", muscle) { dialog = LibraryDialog.MUSCLE }
                LibraryFilter("Equipment", equipment) { dialog = LibraryDialog.EQUIPMENT }
                FilterChip(
                    selected = visualsOnly,
                    onClick = { visualsOnly = !visualsOnly },
                    label = { Text("With illustrations") },
                    enabled = media != null,
                )
                if (narrowed) {
                    TextButton(
                        onClick = reset,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Clear filters") }
                }
            }
        }
        if (media != null) item("visual-coverage") {
            Text(
                "$visualCount of ${catalog.size} exercises have illustrations",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item("library-count") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (narrowed) "$count of ${catalog.size} exercises" else "${catalog.size} exercises",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { dialog = LibraryDialog.SORT }) {
                    Text(order.title, Modifier.semantics { contentDescription = "Sort order, ${order.title}" })
                    Spacer(Modifier.width(4.dp))
                    LibraryIcon(LibraryGlyph.CHEVRON, size = 14)
                }
            }
        }
        if (groups.isEmpty()) {
            item("library-empty") {
                LibraryMessage("No exercises found", "Try a different search or clear the filters.") {
                    TextButton(onClick = reset) { Text("Clear search and filters") }
                }
            }
        }
        groups.forEach { group ->
            group.category?.let { name ->
                item("category:$name") { CatalogSection(name, group.exercises.size) }
            }
            items(group.exercises, key = { "exercise:${it.id}" }, contentType = { "exercise" }) { exercise ->
                ExerciseRow(exercise, showCategory = group.category == null, hasVisual = media?.find(exercise.id) != null) {
                    focusManager.clearFocus()
                    detailId = exercise.id
                }
            }
        }
    }

    when (dialog) {
        LibraryDialog.ABOUT -> LibraryAbout(visualCount, catalog.size) { dialog = null }
        LibraryDialog.CATEGORY -> {
            CatalogPicker("Category", "All categories", catalog.categories, category, { dialog = null }) {
                category = it
            }
        }
        LibraryDialog.MUSCLE -> {
            CatalogPicker("Muscle", "All muscles", catalog.muscles, muscle, { dialog = null }) { muscle = it }
        }
        LibraryDialog.EQUIPMENT -> {
            CatalogPicker("Equipment", "All equipment", catalog.equipment, equipment, { dialog = null }) {
                equipment = it
            }
        }
        LibraryDialog.SORT -> CatalogPicker(
            "Sort exercises", null, CatalogOrder.entries.map(CatalogOrder::title),
            order.title, { dialog = null },
        ) { value -> order = CatalogOrder.entries.first { it.title == value } }
        null -> Unit
    }
}

@Composable
private fun LibraryHeader(onAbout: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LibraryIcon(LibraryGlyph.BOOK, size = 26)
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onAbout,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                ) {
                    Text("About")
                }
            }
            Text("Home exercises", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(5.dp))
            Text("Bodyweight and home equipment", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun LibraryFilter(label: String, selected: String?, onClick: () -> Unit) {
    FilterChip(
        selected = selected != null,
        onClick = onClick,
        label = {
            Text(
                if (selected == null) label else "$label · ${catalogLabel(selected)}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = { LibraryIcon(LibraryGlyph.CHEVRON, size = 14) },
    )
}

@Composable
private fun CatalogSection(name: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            catalogLabel(name), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseRow(exercise: ReferenceExercise, showCategory: Boolean, hasVisual: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ExerciseThumbnail(exercise.id, exercise.name, Modifier.size(56.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(exercise.name, style = MaterialTheme.typography.titleSmall)
                val attributes = if (showCategory) {
                    listOf(exercise.category, exercise.equipment)
                } else {
                    exercise.primaryMuscles.take(1) + exercise.equipment
                }
                Text(
                    attributes.joinToString(" · ", transform = ::catalogLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (hasVisual) "Illustration available" else "Visual pending",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasVisual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(7.dp))
            LibraryIcon(LibraryGlyph.NEXT, size = 17)
        }
    }
}

@Composable
private fun LibraryMessage(title: String, message: String, action: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}

@Composable
private fun CatalogPicker(
    title: String,
    allLabel: String?,
    options: List<String>,
    selected: String?,
    dismiss: () -> Unit,
    select: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp).selectableGroup()) {
                if (allLabel != null) {
                    item { CatalogOption(allLabel, selected == null) { select(null); dismiss() } }
                }
                items(options, key = { it }) { option ->
                    CatalogOption(catalogLabel(option), option == selected) { select(option); dismiss() }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Close") } },
    )
}

@Composable
private fun CatalogOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

@Composable
private fun LibraryAbout(visualCount: Int, totalCount: Int, dismiss: () -> Unit) {
    var showSource by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("About this library") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Use this offline reference to explore home exercises. Your plan applies your health, equipment and experience settings.")
                Text(clinicianNote)
                Text("Exercise data: Free Exercise DB contributors, released under The Unlicense (reviewed home-only subset).")
                if (totalCount > 0) {
                    Text(
                        "Illustrations ($visualCount of $totalCount home exercises): Open Exercise Illustrations, released under CC0 1.0 Universal. Illustrations are AI-generated and have not been reviewed by a qualified coach. Exercises without a verified visual match stay marked as pending.",
                    )
                } else {
                    Text(
                        "Illustrations: Open Exercise Illustrations, released under CC0 1.0 Universal. Illustrations are AI-generated and have not been reviewed by a qualified coach. Exercises without a verified visual match stay marked as pending.",
                    )
                }
                if (showSource) SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Exercise catalog:", style = MaterialTheme.typography.labelMedium)
                        Text(ReferenceCatalog.SOURCE_URL, color = MaterialTheme.colorScheme.primary)
                        Text("Illustrations:", style = MaterialTheme.typography.labelMedium)
                        Text(MEDIA_SOURCE_URL, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { showSource = !showSource }) { Text(if (showSource) "Hide sources" else "View sources") }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
    )
}


@Composable
private fun LibraryDetail(exercise: ReferenceExercise, onBack: () -> Unit) {
    val steps = remember(exercise) { exercise.steps }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("detail-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) {
                    LibraryIcon(LibraryGlyph.BACK, size = 18)
                    Spacer(Modifier.width(6.dp))
                    Text("Back to library")
                }
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            catalogLabel(exercise.category),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(exercise.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${catalogLabel(exercise.equipment)} · ${catalogLabel(exercise.level)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        item("detail-metadata") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Movement details", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    ExerciseFact("Primary muscles", exercise.primaryMuscles)
                    if (exercise.secondaryMuscles.isNotEmpty()) {
                        ExerciseFact("Secondary muscles", exercise.secondaryMuscles)
                    }
                    ExerciseFact("Mechanics", listOf(exercise.mechanic))
                    ExerciseFact("Force", listOf(exercise.force))
                }
            }
        }
        item("detail-visual") {
            ExerciseVisual(exercise.id, exercise.name)
        }
        item("detail-steps-heading") {
            Text(
                "Instructions", Modifier.semantics { heading() }.padding(start = 3.dp, top = 6.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (steps.isEmpty()) {
            item("detail-missing-steps") { Text("The source does not provide instructions for this exercise.") }
        } else {
            items(steps.size) { index ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Box(Modifier.sizeIn(minWidth = 30.dp, minHeight = 30.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                                Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text(steps[index], Modifier.weight(1f).padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item("detail-clinician-note") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Reference library • independent of your plan", style = MaterialTheme.typography.labelLarge)
                    Text(clinicianNote, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ExerciseFact(title: String, values: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(values.joinToString(", ", transform = ::catalogLabel), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LibraryIcon(glyph: LibraryGlyph, size: Int = 20, description: String? = null) {
    val color = LocalContentColor.current
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(Modifier.size(size.dp).then(semantics)) {
        val edge = this.size.minDimension
        val stroke = edge * 0.085f
        fun point(x: Float, y: Float) = Offset(x * edge, y * edge)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, point(x1, y1), point(x2, y2), stroke, StrokeCap.Round)
        }
        when (glyph) {
            LibraryGlyph.BOOK -> {
                drawRoundRect(
                    color, topLeft = point(0.15f, 0.13f), size = Size(edge * 0.68f, edge * 0.74f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(edge * 0.09f),
                    style = Stroke(stroke),
                )
                line(0.32f, 0.15f, 0.32f, 0.85f)
                line(0.46f, 0.38f, 0.68f, 0.38f)
                line(0.46f, 0.56f, 0.62f, 0.56f)
            }
            LibraryGlyph.SEARCH -> {
                drawCircle(color, edge * 0.27f, point(0.42f, 0.41f), style = Stroke(stroke))
                line(0.62f, 0.62f, 0.83f, 0.83f)
            }
            LibraryGlyph.CLOSE -> {
                line(0.25f, 0.25f, 0.75f, 0.75f)
                line(0.75f, 0.25f, 0.25f, 0.75f)
            }
            LibraryGlyph.BACK -> {
                line(0.19f, 0.5f, 0.82f, 0.5f)
                line(0.19f, 0.5f, 0.48f, 0.22f)
                line(0.19f, 0.5f, 0.48f, 0.78f)
            }
            LibraryGlyph.NEXT -> {
                line(0.35f, 0.21f, 0.65f, 0.5f)
                line(0.65f, 0.5f, 0.35f, 0.79f)
            }
            LibraryGlyph.CHEVRON -> {
                line(0.22f, 0.35f, 0.5f, 0.65f)
                line(0.5f, 0.65f, 0.78f, 0.35f)
            }
        }
    }
}
