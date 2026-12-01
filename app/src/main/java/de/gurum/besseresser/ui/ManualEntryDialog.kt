package de.gurum.besseresser.ui
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import de.gurum.besseresser.R
import de.gurum.besseresser.data.BesseresserApiService
import de.gurum.besseresser.data.PromptBuilder
import de.gurum.besseresser.data.PromptBundle
import de.gurum.besseresser.model.Settings
import de.gurum.besseresser.util.DATE_FORMATTER

@Composable
fun BackdatedBusyDialog(modifier: Modifier = Modifier) {
    androidx.compose.ui.window.Dialog(onDismissRequest = { /* läuft, nicht abbrechen */ }) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 30.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(42.dp),
                        strokeWidth = 3.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    stringResource(R.string.main_ai_working),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.main_ai_working_sub),
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

enum class NacherfassenChoice {
    CAMERA,
    GALLERY,
    TEXT
}

@Composable
fun NacherfassenChoiceDialog(
    day: LocalDate?,
    onDismiss: () -> Unit,
    onSelectWithPhoto: (LocalDate) -> Unit,
    onSelectFromGallery: (LocalDate) -> Unit,
    onSelectWithoutPhoto: (LocalDate) -> Unit
) {
    day?.let { targetDay ->
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    stringResource(R.string.nacherfassen_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.nacherfassen_text) + " (" +
                            targetDay.format(DATE_FORMATTER) + ")",
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        onClick = {
                            onSelectWithPhoto(targetDay)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text("📷", fontSize = 20.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.nacherfassen_with_photo),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            onSelectFromGallery(targetDay)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text("🖼️", fontSize = 20.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.nacherfassen_from_gallery),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            onSelectWithoutPhoto(targetDay)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Text("✍️", fontSize = 20.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.nacherfassen_without_photo),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = { },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackdatedOverlays(
    showCamera: Boolean,
    showReview: Boolean,
    showText: Boolean,
    showBusy: Boolean,
    addPhotoFile: File?,
    addPhotoUri: Uri?,
    addNote: String,
    addTargetDay: LocalDate?,
    initialTargetTime: LocalTime? = null,
    onNoteChange: (String) -> Unit,
    onDismissCamera: () -> Unit,
    onDismissReview: () -> Unit,
    onDismissText: () -> Unit,
    onFallbackSystemCamera: () -> Unit,
    onSubmitBackdated: (photoUri: Uri?, textOnly: Boolean, targetTime: LocalTime) -> Unit
) {
    var pendingSubmit by remember { mutableStateOf<Pair<Uri?, Boolean>?>(null) }

    if (showCamera && addPhotoFile != null) {
        CameraCaptureScreen(
            outputFile = addPhotoFile,
            note = addNote,
            onNoteChange = onNoteChange,
            onCancel = {
                pendingSubmit = null
                onDismissCamera()
            },
            onFallbackSystemCamera = onFallbackSystemCamera,
            onConfirm = {
                onSubmitBackdated(addPhotoUri, false, LocalTime.now())
            }
        )
    }
    if (showReview) {
        AddMealReviewScreen(
            photoUri = addPhotoUri,
            note = addNote,
            onNoteChange = onNoteChange,
            onBack = {
                pendingSubmit = null
                onDismissReview()
            },
            busy = showBusy,
            onRate = {
                if (initialTargetTime != null) {
                    onSubmitBackdated(addPhotoUri, false, initialTargetTime)
                } else {
                    pendingSubmit = addPhotoUri to false
                }
            },
            targetDay = addTargetDay,
            targetTime = initialTargetTime
        )
    }
    if (showText) {
        AddMealNoPhotoScreen(
            day = addTargetDay,
            note = addNote,
            onNoteChange = onNoteChange,
            onBack = {
                pendingSubmit = null
                onDismissText()
            },
            busy = showBusy,
            onSend = {
                pendingSubmit = null to true
            }
        )
    }

    if (pendingSubmit != null) {
        val now = remember(pendingSubmit) { initialTargetTime ?: LocalTime.now() }
        val timePickerState = rememberTimePickerState(
            initialHour = now.hour,
            initialMinute = now.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { pendingSubmit = null },
            title = {
                Text(
                    stringResource(R.string.history_duplicate_pick_time_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chosenTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val (uri, textOnly) = pendingSubmit ?: return@TextButton
                        pendingSubmit = null
                        onSubmitBackdated(uri, textOnly, chosenTime)
                    }
                ) {
                    Text(stringResource(R.string.profile_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSubmit = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/** Nachtrage-Zweig MIT Foto (Systemkamera-Fallback): Foto prüfen + Anmerkung → bewerten.
 *  Kein Abschluss-/Speichern-Screen: das Ergebnis geht direkt ins Tagesdatum.
 *  OPAKER Hintergrund, damit die Verlaufs-Liste darunter nicht durchscheint. */
@Composable
fun AddMealReviewScreen(
    photoUri: Uri?,
    note: String,
    onNoteChange: (String) -> Unit,
    onBack: () -> Unit,
    busy: Boolean,
    onRate: () -> Unit,
    targetDay: LocalDate? = null,
    targetTime: LocalTime? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBarRow(title = stringResource(R.string.review_title), onBack = onBack, trailing = { })
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                AsyncImage(
                    model = photoUri,
                    contentDescription = stringResource(R.string.photo_of_meal),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                )
            }
            if (targetTime != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text("🕒", fontSize = 16.sp)
                        Column {
                            Text(
                                text = String.format(java.util.Locale.getDefault(), "%02d:%02d", targetTime.hour, targetTime.minute) +
                                    (targetDay?.format(DATE_FORMATTER)?.let { " · $it" } ?: ""),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.nacherfassen_exif_time),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                placeholder = { Text(stringResource(R.string.main_note_placeholder)) },
                trailingIcon = { RecentNotesButton(onPick = onNoteChange) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4
            )
            Spacer(Modifier.height(100.dp))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
            Button(
                onClick = onRate,
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    // Mit der Tastatur mitfahren (Notizfeld + fixierter Button kollidieren sonst)
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    stringResource(if (busy) R.string.main_ai_working else R.string.main_rate_now),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Nachtrage-Zweig OHNE Foto: Beschreibung ist PFLICHT (deshalb Button erst mit Text), Text-only KI. */
@Composable
fun AddMealNoPhotoScreen(
    day: LocalDate?,
    note: String,
    onNoteChange: (String) -> Unit,
    onBack: () -> Unit,
    busy: Boolean,
    onSend: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBarRow(
                title = stringResource(R.string.nacherfassen_title),
                onBack = onBack,
                trailing = { },
                icon = Icons.Filled.Add
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "📅 " + (day?.format(DATE_FORMATTER) ?: "") +
                            " · " + stringResource(R.string.nacherfassen_without_photo),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        stringResource(R.string.nacherfassen_empty_hint),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                placeholder = { Text(stringResource(R.string.main_note_placeholder)) },
                trailingIcon = { RecentNotesButton(onPick = onNoteChange) },
                shape = RoundedCornerShape(14.dp),
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(100.dp))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
            Button(
                onClick = onSend,
                enabled = !busy && note.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    // Fahrt mit der Tastatur mit: Der Button bleibt immer sichtbar/ tappbar,
                    // statt hinter dem Input-Panel zu verschwinden
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    stringResource(
                        if (busy) R.string.main_ai_working else R.string.nacherfassen_send
                    ),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
