package de.gurum.besseresser.ui
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import java.io.File
import java.time.LocalTime
import de.gurum.besseresser.R
import de.gurum.besseresser.model.HistoryEntry
import de.gurum.besseresser.model.weekKeyOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxWidth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onPick: (HistoryEntry) -> Unit,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = koinViewModel()
) {
    val ctx = LocalContext.current
    val handleBack = {
        viewModel.flushPendingDeletes()
        onBack()
    }
    BackHandler(onBack = handleBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val addSystemCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok) {
            viewModel.setShowAddReview(true)
        } else {
            viewModel.cancelAddPhotoCapture()
        }
    }

    val addGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onGalleryPhotoSelected(uri)
        } else {
            viewModel.cancelAddPhotoCapture()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushPendingDeletes()
        }
    }
    BackHandler(enabled = uiState.showAddCamera) {
        viewModel.cancelAddPhotoCapture()
    }
    BackHandler(enabled = uiState.showAddReview) {
        viewModel.cancelAddPhotoCapture()
    }
    BackHandler(enabled = uiState.showAddText) { viewModel.setShowAddText(false) }

    val anyOverlayOpen = uiState.showAddCamera || uiState.showAddReview || uiState.showAddText || uiState.addDialogForDay != null || uiState.showAddBusyCard

    Box(
        modifier = Modifier
            .fillMaxSize()
            .historySwipeHandler(
                isBlocked = anyOverlayOpen,
                onBlocked = {
                    Toast.makeText(ctx, ctx.getString(R.string.history_swipe_blocked_overlay), Toast.LENGTH_SHORT).show()
                },
                onBack = handleBack
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            HistoryListContent(
                entries = uiState.entries,
                uiItems = uiState.uiItems,
                configuredGoals = uiState.configuredGoals,
                pendingDeleteIds = uiState.pendingDeleteIds,
                fazitMap = uiState.fazitMap,
                loadingFazits = uiState.loadingFazits.toList(),
                expandedFazits = uiState.expandedFazits.toList(),
                weekFazitMap = uiState.weekFazitMap,
                loadingWeeks = uiState.loadingWeeks,
                expandedWeeks = uiState.expandedWeeks,
                onBack = handleBack,
                onPick = { entry ->
                    viewModel.flushPendingDeletes()
                    onPick(entry)
                },
                onGenerateFazit = { day, list ->
                    viewModel.generateFazit(day, list)
                },
                onGenerateWeekFazit = { wk ->
                    viewModel.generateWeekFazit(wk)
                },
                onToggleExpandWeek = { wk -> viewModel.toggleWeekExpanded(wk) },
                onToggleExpandFazit = { viewModel.toggleFazitExpanded(it) },
                onAddMealForDay = { day -> viewModel.setAddDialogForDay(day) },
                onDeleteEntry = { entry -> viewModel.requestDeleteEntry(entry) },
                onUndoDeleteEntry = { entry -> viewModel.undoDeleteEntry(entry.id) },
                onMoveEntryWithinDay = { day, fromIdx, toIdx ->
                    viewModel.moveEntryWithinDay(day, fromIdx, toIdx)
                },
                onPhotoFile = { viewModel.photoFileOf(it) }
            )
        }

        NacherfassenChoiceDialog(
            day = uiState.addDialogForDay,
            onDismiss = { viewModel.setAddDialogForDay(null) },
            onSelectWithPhoto = { targetDay ->
                viewModel.setAddTargetDay(targetDay)
                viewModel.setAddTargetTime(LocalTime.now())
                viewModel.setAddDialogForDay(null)
                viewModel.setShowAddCamera(true)
            },
            onSelectFromGallery = { targetDay ->
                viewModel.setAddTargetDay(targetDay)
                viewModel.setAddDialogForDay(null)
                addGalleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSelectWithoutPhoto = { targetDay ->
                viewModel.setAddTargetDay(targetDay)
                viewModel.setAddDialogForDay(null)
                viewModel.setShowAddText(true)
            }
        )

        if (uiState.showAddBusyCard) {
            BackdatedBusyDialog()
        }

        BackdatedOverlays(
            showCamera = uiState.showAddCamera,
            showReview = uiState.showAddReview,
            showText = uiState.showAddText,
            showBusy = uiState.showAddBusyCard,
            addPhotoFile = uiState.addPhotoFile,
            addPhotoUri = uiState.addPhotoUri,
            addNote = uiState.addNote,
            addTargetDay = uiState.addTargetDay,
            initialTargetTime = uiState.addTargetTime,
            onNoteChange = { viewModel.setAddNote(it) },
            onDismissCamera = {
                viewModel.cancelAddPhotoCapture()
            },
            onDismissReview = {
                viewModel.cancelAddPhotoCapture()
            },
            onDismissText = { viewModel.setShowAddText(false) },
            onFallbackSystemCamera = {
                val (_, uri) = viewModel.ensureAddCaptureFile()
                viewModel.setAddTargetTime(LocalTime.now())
                viewModel.setShowAddCamera(false)
                addSystemCameraLauncher.launch(uri)
            },
            onSubmitBackdated = { uri, textOnly, chosenTime ->
                viewModel.setShowAddCamera(false)
                viewModel.setShowAddReview(false)
                viewModel.setShowAddText(false)
                viewModel.submitBackdated(
                    photoUri = uri,
                    textOnly = textOnly,
                    targetTime = chosenTime,
                    onPick = onPick
                )
            }
        )

        if (uiState.pendingEvaluationForTime != null) {
            val now = remember(uiState.pendingEvaluationForTime) { LocalTime.now() }
            val timePickerState = rememberTimePickerState(
                initialHour = now.hour,
                initialMinute = now.minute,
                is24Hour = true
            )
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingEvaluationTime(onPick) },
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
                            viewModel.finishPendingEvaluationWithTime(chosenTime, onPick)
                        }
                    ) {
                        Text(stringResource(R.string.profile_ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissPendingEvaluationTime(onPick) }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        // Fehler aus der Nacherfassen-Analyse als Toast anzeigen
        LaunchedEffect(uiState.addError) {
            uiState.addError?.let { msg ->
                Toast.makeText(ctx, ctx.getString(R.string.error_prefix, msg), Toast.LENGTH_LONG).show()
                viewModel.clearAddError()
            }
        }
    }
}

private class HistorySwipeBackState(
    private val isBlocked: Boolean,
    private val onBlocked: () -> Unit,
    private val onBack: () -> Unit
) {
    private var acc = 0f
    private var hintShown = false
    private var triggered = false  // prevent multiple back navigations in one drag gesture

    fun reset() {
        acc = 0f
        hintShown = false
        triggered = false
    }

    fun onDrag(dragAmount: Float) {
        if (dragAmount == 0f) return
        if (triggered) return
        acc += dragAmount
        if (kotlin.math.abs(acc) <= 160f) return

        acc = 0f
        if (isBlocked) {
            handleBlocked()
        } else if (dragAmount > 0) {
            triggered = true
            onBack()
        }
    }

    private fun handleBlocked() {
        if (!hintShown) {
            onBlocked()
            hintShown = true
        }
    }
}

private fun Modifier.historySwipeHandler(
    isBlocked: Boolean,
    onBlocked: () -> Unit,
    onBack: () -> Unit
): Modifier = pointerInput(Unit) {
    val state = HistorySwipeBackState(isBlocked, onBlocked, onBack)
    detectHorizontalDragGestures(
        onDragEnd = { state.reset() },
        onDragCancel = { state.reset() }
    ) { _, dragAmount ->
        state.onDrag(dragAmount)
    }
}
