package de.gurum.besseresser.ui
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import de.gurum.besseresser.R
import de.gurum.besseresser.model.GoalResult
import de.gurum.besseresser.model.RecentNote
import de.gurum.besseresser.model.TrafficLight
import de.gurum.besseresser.data.SettingsRepository


// ----------------------------------------------------------------- Gemeinsame UI-Bausteine (von Main, Verlauf-Detail und Profil genutzt)

/** Top-Leiste: Zurueck-Pfeil links, Titel mittig, optionales Element rechts.
 *  Optional kleines Icon vor dem Titel (Wiedererkennung: dasselbe Symbol wie im Burger-Menü).
 *  Der rechte Slot hat immer 48dp (Icon-Größe), damit der Titel frei von trailing-Inhalt mittig bleibt. */
@Composable
fun TopBarRow(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(42.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back_no_save),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(
                title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier.defaultMinSize(minWidth = 42.dp, minHeight = 42.dp),
            contentAlignment = Alignment.CenterEnd
        ) { trailing() }
    }
}

/** Roter Fehler-Hinweisblock – Material-Farben, identisch in Review/Main/Profil. */
@Composable
fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.error_prefix, message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

/** Lade-Banner bei laufender KI-Neubewertung (z. B. nach Nachbearbeiten der Beschreibung). */
@Composable
fun ReevalProgressBanner() {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.reeval_progress),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/**
 * Zusammenfassungs-Block: 🧠 Gesamteindruck und 🍽️ „Erkannt" mit Stift-Icon zur Korrektur
 * sind direkt sichtbar; 📝 Anmerkung optional ein-/ausklappbar.
 * Nutzt Auswertung UND Historie-Detail – bewusst identisch verhalten. Pencil an der 🍽️-Zeile (wenn onEditRecognizedMeal
 * gesetzt) öffnet den RecognizedMealEditDialog – der recognizedMeal-Text ist userkorrigierbar.
 */
@Composable
fun CollapsibleSummaryBlock(
    summary: String,
    recognizedMeal: String,
    note: String,
    onEditRecognizedMeal: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    val showEditableRow = recognizedMeal.isNotBlank() || onEditRecognizedMeal != null
    val hasNote = note.isNotBlank()
    var expanded by remember { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")

    Surface(
        onClick = { if (hasNote) expanded = !expanded },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .animateContentSize()
        ) {
            if (summary.isNotBlank()) {
                Text(
                    stringResource(R.string.summary_prefix, summary),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (showEditableRow) {
                if (summary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                }
                val displayMeal = recognizedMeal.ifBlank {
                    note.ifBlank { stringResource(R.string.dayfazit_line_none) }
                }
                RecognizedMealDetailCard(recognizedMeal = displayMeal, onEditRecognizedMeal = onEditRecognizedMeal)
            }
            if (expanded && hasNote) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.history_note_prefix, note),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            if (hasNote || onShare != null) {
                Spacer(Modifier.height(8.dp))
                SummaryFooterRow(
                    expanded = expanded,
                    extraCount = if (hasNote) 1 else 0,
                    chevronRotation = chevron,
                    onShare = onShare
                )
            }
        }
    }
}

@Composable
private fun RecognizedMealDetailCard(
    recognizedMeal: String,
    onEditRecognizedMeal: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                stringResource(R.string.detected_prefix, recognizedMeal),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = if (onEditRecognizedMeal != null) Modifier.weight(1f) else Modifier
            )
            if (onEditRecognizedMeal != null) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    IconButton(
                        onClick = onEditRecognizedMeal,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Filled.Create,
                            contentDescription = stringResource(R.string.erkannt_edit_desc),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryFooterRow(
    expanded: Boolean,
    extraCount: Int,
    chevronRotation: Float,
    onShare: (() -> Unit)?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (extraCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (expanded)
                        stringResource(R.string.details_toggle_less)
                    else pluralStringResource(R.plurals.details_toggle_more, extraCount, extraCount),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(chevronRotation)
                )
            }
        } else {
            Spacer(Modifier.width(1.dp))
        }

        if (onShare != null) {
            Surface(
                onClick = onShare,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.history_entry_share),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.share_button_label),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

/** Dialog zum direkten Korrigieren des recognizedMeal-Essens-Textes. */
@Composable
fun RecognizedMealEditDialog(
    initialText: String,
    titleRes: Int = R.string.erkannt_edit_title,
    onOk: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onOk(text.trim()) }) { Text(stringResource(R.string.profile_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Kleines trailing-Icon im Anmerkungsfeld: Liste der letzten 5 Eingaben (stateless mit State Hoisting).
 *  Auswahl setzt den Text und verschiebt den Eintrag an die Spitze (MRU). */
@Composable
fun RecentNotesButton(
    notes: List<RecentNote>,
    onPick: (String) -> Unit,
    onToggleStar: (RecentNote) -> Unit,
    onPush: (RecentNote) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val isEnabled = notes.isNotEmpty()
    Box(modifier = modifier) {
        IconButton(
            onClick = { open = true },
            enabled = isEnabled,
            modifier = Modifier.size(24.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = stringResource(R.string.recent_notes_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            notes.forEach { n ->
                DropdownMenuItem(
                    leadingIcon = {
                        // Sternchen = Favorit: ausgefüllt/umrissen; Toggle schließt das Menü NICHT
                        IconButton(onClick = {
                            // Eintrag in der SICHTBAREN Liste kippen und persistieren —
                            // kein Neusortieren zwischendurch, sonst springt der Eintrag
                            onToggleStar(n)
                        }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = stringResource(R.string.recent_notes_star_desc),
                                tint = if (n.starred) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    text = {
                        Text(
                            n.text,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        open = false
                        onPush(n)   // Auswahl rutscht nach oben (MRU)
                        onPick(n.text)
                    }
                )
            }
        }
    }
}

/** Stateful Convenience-Wrapper für Screen-Ebene */
@Composable
fun RecentNotesButton(
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecentNotesViewModel = koinViewModel()
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    RecentNotesButton(
        notes = notes,
        onPick = onPick,
        onToggleStar = viewModel::toggleStar,
        onPush = viewModel::push,
        modifier = modifier
    )
}

@Composable
fun GoalRow(goal: String, res: GoalResult?) {
    val isRated = res != null && res.rating != TrafficLight.UNKNOWN
    val color = res?.rating?.color() ?: TrafficLight.UNKNOWN.color()
    val containerColor = MaterialTheme.colorScheme.surfaceVariant
    val borderStroke = if (isRated) {
        BorderStroke(1.dp, color.copy(alpha = 0.4f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }
    val cleanTipp = res?.tipp?.trim()?.takeIf {
        it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("none", ignoreCase = true)
    }
    var tippExpanded by remember(cleanTipp) { mutableStateOf(false) }
    val tippChevron by animateFloatAsState(if (tippExpanded) 180f else 0f, label = "tipp-chevron")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Zweistufiger Ampel-Indikator (Halo-Ring + satter Kern)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(color.copy(alpha = if (isRated) 0.20f else 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(color, CircleShape)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        goal,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (res != null) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = color.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = res.rating.label(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isRated) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (res != null && res.reason.isNotBlank()) {
                    Text(
                        res.reason,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (res != null) {
                    Text(
                        res.rating.label(),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        stringResource(R.string.main_no_rating_yet),
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
                if (res != null && cleanTipp != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tippExpanded = !tippExpanded }
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "💡",
                            fontSize = 12.sp,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Text(
                            text = if (tippExpanded)
                                stringResource(R.string.tipp_toggle_less)
                            else
                                stringResource(R.string.tipp_toggle_more),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(tippChevron)
                        )
                    }
                    if (tippExpanded) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            onClick = { tippExpanded = false },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = cleanTipp,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.95f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Wiederverwendbare Gruppierungskarte für Formular-Abschnitte (Setup & Profil). */
@Composable
fun SectionCard(
    title: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}
