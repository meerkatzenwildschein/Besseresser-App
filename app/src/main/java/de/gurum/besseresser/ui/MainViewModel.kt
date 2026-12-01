package de.gurum.besseresser.ui
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.gurum.besseresser.data.AppDispatchers
import de.gurum.besseresser.data.BesseresserApiService
import de.gurum.besseresser.data.ImagePreprocessor
import de.gurum.besseresser.data.NetworkConnectivityChecker
import de.gurum.besseresser.data.PhotoCaptureManager
import de.gurum.besseresser.model.HistoryEntry
import de.gurum.besseresser.data.HistoryRepository
import de.gurum.besseresser.data.PromptBundle
import de.gurum.besseresser.model.Settings
import de.gurum.besseresser.data.SettingsRepository
import de.gurum.besseresser.model.Evaluation
import de.gurum.besseresser.model.withSortedGoalResults
import de.gurum.besseresser.model.AppJson
import kotlinx.serialization.encodeToString
import java.io.File

import de.gurum.besseresser.data.PromptRepository

@Immutable
data class MainUiState(
    val evaluation: Evaluation? = null,
    val isBusy: Boolean = false,
    val error: String? = null,
    val photoPreviewUri: Uri? = null,
    val savedToHistory: Boolean = false,
    val savingHistory: Boolean = false,
    val note: String = "",
    val showReview: Boolean = false,
    val showCamera: Boolean = false,
    val showRecognizedEdit: Boolean = false,
    val savedEntryId: Long? = null,
    val menuOpen: Boolean = false,
    val offlineNoRating: Boolean = false
)

class MainViewModel(
    private val apiService: BesseresserApiService,
    private val historyRepository: HistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val imagePreprocessor: ImagePreprocessor,
    private val dispatchers: AppDispatchers = AppDispatchers(),
    private val photoCaptureManager: PhotoCaptureManager? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val promptRepository: PromptRepository? = null,
    private val networkChecker: NetworkConnectivityChecker = NetworkConnectivityChecker { true }
) : ViewModel() {

    fun createCaptureFile(): Pair<File, Uri> {
        return photoCaptureManager?.createCaptureFile()
            ?: error("PhotoCaptureManager is not configured")
    }

    fun deleteCaptureFile(file: File?) {
        photoCaptureManager?.deleteCaptureFile(file)
    }

    fun deleteCaptureFile(uri: Uri?) {
        photoCaptureManager?.deleteCaptureFile(uri)
    }

    companion object {
        private const val KEY_NOTE = "main_note"
        private const val KEY_PHOTO_URI = "main_photo_uri"
        private const val KEY_SHOW_REVIEW = "main_show_review"
        private const val KEY_SHOW_CAMERA = "main_show_camera"
        private const val KEY_SHOW_RECOGNIZED_EDIT = "main_show_recognized_edit"
        private const val KEY_SAVED_ENTRY_ID = "main_saved_entry_id"
        private const val KEY_SAVED_TO_HISTORY = "main_saved_to_history"
        private const val KEY_MENU_OPEN = "main_menu_open"
        private const val KEY_EVALUATION = "main_evaluation"
        private const val KEY_OFFLINE_NO_RATING = "main_offline_no_rating"
    }

    private val _uiState = MutableStateFlow(
        MainUiState(
            note = savedStateHandle[KEY_NOTE] ?: "",
            photoPreviewUri = savedStateHandle.get<String>(KEY_PHOTO_URI)?.let { Uri.parse(it) },
            showReview = savedStateHandle[KEY_SHOW_REVIEW] ?: false,
            showCamera = savedStateHandle[KEY_SHOW_CAMERA] ?: false,
            showRecognizedEdit = savedStateHandle[KEY_SHOW_RECOGNIZED_EDIT] ?: false,
            savedToHistory = savedStateHandle[KEY_SAVED_TO_HISTORY] ?: false,
            savedEntryId = savedStateHandle[KEY_SAVED_ENTRY_ID],
            menuOpen = savedStateHandle[KEY_MENU_OPEN] ?: false,
            offlineNoRating = savedStateHandle[KEY_OFFLINE_NO_RATING] ?: false,
            evaluation = savedStateHandle.get<String>(KEY_EVALUATION)?.let { json ->
                runCatching { AppJson.decodeFromString<Evaluation>(json) }.getOrNull()
            }
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var analyzeJob: Job? = null

    /** MRU-Bump einer Anmerkung (ohne KI-Ergebnis), z. B. beim Start einer Analyse. */
    fun pushRecentNote(note: String) {
        if (note.isBlank()) return
        viewModelScope.launch { settingsRepository.pushRecentNote(note) }
    }

    fun setNote(note: String) {
        savedStateHandle[KEY_NOTE] = note
        _uiState.update { it.copy(note = note) }
    }

    fun setMenuOpen(open: Boolean) {
        savedStateHandle[KEY_MENU_OPEN] = open
        _uiState.update { it.copy(menuOpen = open) }
    }

    fun setShowCamera(show: Boolean) {
        savedStateHandle[KEY_SHOW_CAMERA] = show
        _uiState.update { it.copy(showCamera = show) }
    }

    fun setShowReview(show: Boolean) {
        savedStateHandle[KEY_SHOW_REVIEW] = show
        _uiState.update { it.copy(showReview = show) }
    }

    fun setshowRecognizedEdit(show: Boolean) {
        savedStateHandle[KEY_SHOW_RECOGNIZED_EDIT] = show
        _uiState.update { it.copy(showRecognizedEdit = show) }
    }

    fun onPhotoTaken(uri: Uri) {
        analyzeJob?.cancel()
        savedStateHandle[KEY_PHOTO_URI] = uri.toString()
        savedStateHandle[KEY_SHOW_CAMERA] = false
        savedStateHandle[KEY_SHOW_REVIEW] = false
        savedStateHandle[KEY_SAVED_TO_HISTORY] = false
        savedStateHandle[KEY_OFFLINE_NO_RATING] = false
        savedStateHandle.remove<Long>(KEY_SAVED_ENTRY_ID)
        savedStateHandle.remove<String>(KEY_EVALUATION)
        _uiState.update {
            it.copy(
                photoPreviewUri = uri,
                showCamera = false,
                showReview = false,
                isBusy = true,
                error = null,
                evaluation = null,
                savedToHistory = false,
                savedEntryId = null,
                offlineNoRating = false
            )
        }
    }

    fun onSystemCameraResult(ok: Boolean, photoUri: Uri) {
        if (ok) {
            savedStateHandle[KEY_PHOTO_URI] = photoUri.toString()
            savedStateHandle[KEY_SHOW_REVIEW] = true
            _uiState.update { it.copy(photoPreviewUri = photoUri, error = null, showReview = true) }
        }
    }

    /**
     * Übernimmt ein aus einer anderen App geteiltes Bild (und optionalen Begleittext)
     * und öffnet die Vorschau/Anmerkungs-Ansicht, genau wie nach einer Fotoaufnahme.
     */
    fun onSharedImageReceived(photoUri: Uri, sharedNote: String? = null) {
        analyzeJob?.cancel()
        val oldUri = savedStateHandle.get<String>(KEY_PHOTO_URI)?.let { Uri.parse(it) }
            ?: _uiState.value.photoPreviewUri
        val wasSaved = savedStateHandle.get<Boolean>(KEY_SAVED_TO_HISTORY) ?: _uiState.value.savedToHistory
        if (!wasSaved && oldUri != null && oldUri != photoUri) {
            photoCaptureManager?.deleteCaptureFile(oldUri)
        }
        val finalUri = photoCaptureManager?.copyToCaptureFile(photoUri)?.second ?: photoUri
        val noteToUse = sharedNote?.trim().orEmpty()
        savedStateHandle[KEY_NOTE] = noteToUse
        savedStateHandle[KEY_PHOTO_URI] = finalUri.toString()
        savedStateHandle[KEY_SHOW_CAMERA] = false
        savedStateHandle[KEY_SHOW_REVIEW] = true
        savedStateHandle[KEY_SHOW_RECOGNIZED_EDIT] = false
        savedStateHandle[KEY_SAVED_TO_HISTORY] = false
        savedStateHandle[KEY_OFFLINE_NO_RATING] = false
        savedStateHandle.remove<Long>(KEY_SAVED_ENTRY_ID)
        savedStateHandle.remove<String>(KEY_EVALUATION)
        _uiState.update {
            it.copy(
                photoPreviewUri = finalUri,
                note = noteToUse,
                showCamera = false,
                showReview = true,
                showRecognizedEdit = false,
                isBusy = false,
                error = null,
                evaluation = null,
                savedToHistory = false,
                savedEntryId = null,
                offlineNoRating = false
            )
        }
    }

    /** Prüft, ob für die aktuelle Anmerkung bereits eine gültige KI-Bewertung im Menü-Speicher
     *  vorliegt, die zu [settings.goals] passt. Falls ja, wird sie direkt übernommen (ohne KI-Aufruf). */
    suspend fun tryUseCachedEvaluation(settings: Settings): Boolean {
        val currentNote = _uiState.value.note.trim()
        val cachedEv = settingsRepository.findCachedEvaluation(currentNote, settings.toGoalTextList()) ?: return false
        val sortedEv = cachedEv.withSortedGoalResults(settings.goals)
        analyzeJob?.cancel()
        settingsRepository.pushRecentNote(currentNote, sortedEv)
        savedStateHandle[KEY_EVALUATION] = AppJson.encodeToString(sortedEv)
        _uiState.update {
            it.copy(
                evaluation = sortedEv,
                isBusy = false,
                error = null
            )
        }
        return true
    }

    fun analyze(settings: Settings? = null, promptBundle: PromptBundle? = null) {
        val uri = _uiState.value.photoPreviewUri ?: return
        val currentNote = _uiState.value.note.trim()
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            val resolvedSettings = settings ?: settingsRepository.currentSettings()
            if (tryUseCachedEvaluation(resolvedSettings)) return@launch
            if (!networkChecker.isInternetAvailable()) {
                val msg = promptRepository?.noInternetSavedUnratedMessage()
                    ?: "Keine Internetverbindung – ohne KI-Bewertung fortgefahren."
                savedStateHandle[KEY_OFFLINE_NO_RATING] = true
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = msg,
                        evaluation = null,
                        offlineNoRating = true
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, error = null, offlineNoRating = false) }
            val dataUri = runCatching {
                withContext(dispatchers.io) { imagePreprocessor.prepareImageDataUri(uri) }
            }.getOrElse { e ->
                savedStateHandle[KEY_OFFLINE_NO_RATING] = true
                _uiState.update {
                    it.copy(
                        error = ErrorMapper.toUserMessage(e),
                        isBusy = false,
                        evaluation = null,
                        offlineNoRating = true
                    )
                }
                return@launch
            }
            val resolvedPrompts = promptBundle ?: promptRepository?.createAnalyzePromptBundle(currentNote)
                ?: PromptBundle("", "", "", "", "", "", "")
            val res = apiService.analyze(dataUri, resolvedSettings, resolvedPrompts)
            res.onSuccess { ev ->
                val sortedEv = ev.withSortedGoalResults(resolvedSettings.goals)
                if (currentNote.isNotBlank()) {
                    settingsRepository.pushRecentNote(currentNote, sortedEv)
                }
                savedStateHandle[KEY_EVALUATION] = AppJson.encodeToString(sortedEv)
                savedStateHandle[KEY_OFFLINE_NO_RATING] = false
                _uiState.update { it.copy(evaluation = sortedEv, isBusy = false, offlineNoRating = false) }
            }.onFailure { e ->
                savedStateHandle[KEY_OFFLINE_NO_RATING] = true
                _uiState.update {
                    it.copy(
                        error = ErrorMapper.toUserMessage(e),
                        isBusy = false,
                        evaluation = null,
                        offlineNoRating = true
                    )
                }
            }
        }
    }

    fun cancelAnalyze() {
        analyzeJob?.cancel()
        _uiState.update { it.copy(isBusy = false) }
    }

    fun saveToHistory(onSaved: (HistoryEntry) -> Unit = {}) {
        val ev = _uiState.value.evaluation
            ?: if (_uiState.value.offlineNoRating) Evaluation() else return
        val isRatedEv = ev.goalResults.isNotEmpty() || ev.summary.isNotBlank() || ev.recognizedMeal.isNotBlank()
        val uri = _uiState.value.photoPreviewUri
        val note = _uiState.value.note
        viewModelScope.launch {
            _uiState.update { it.copy(savingHistory = true) }
            val entry = historyRepository.add(uri, ev, note = note)
            uri?.let { photoCaptureManager?.deleteCaptureFile(it) }
            if (isRatedEv) {
                historyRepository.deleteDayFazitForEntry(entry)
                historyRepository.deleteWeekFazitForEntry(entry)
                settingsRepository.pushRecentNote(note, ev)
            } else if (note.isNotBlank()) {
                settingsRepository.pushRecentNote(note)
            }
            savedStateHandle[KEY_SAVED_TO_HISTORY] = true
            savedStateHandle[KEY_SAVED_ENTRY_ID] = entry.id
            _uiState.update {
                it.copy(
                    savingHistory = false,
                    savedToHistory = true,
                    savedEntryId = entry.id
                )
            }
            onSaved(entry)
        }
    }

    fun updateRecognizedMeal(
        newText: String,
        settings: Settings? = null,
        promptBundle: PromptBundle? = null
    ) {
        val trimmed = newText.trim()
        val entryId = _uiState.value.savedEntryId
        val currentNote = _uiState.value.note.trim()
        savedStateHandle[KEY_SHOW_RECOGNIZED_EDIT] = false
        val updatedEv = _uiState.value.evaluation?.copy(recognizedMeal = trimmed) ?: Evaluation(recognizedMeal = trimmed)
        savedStateHandle[KEY_EVALUATION] = AppJson.encodeToString(updatedEv)
        _uiState.update { it.copy(evaluation = updatedEv, showRecognizedEdit = false) }

        syncInitialMealUpdate(currentNote, updatedEv, entryId, trimmed)

        val uri = _uiState.value.photoPreviewUri
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            reEvaluateMeal(trimmed, settings, promptBundle, uri, entryId, currentNote)
        }
    }

    private fun syncInitialMealUpdate(
        currentNote: String,
        updatedEv: Evaluation,
        entryId: Long?,
        trimmed: String
    ) {
        if (currentNote.isNotBlank()) {
            viewModelScope.launch {
                settingsRepository.updateRecentNoteEvaluation(currentNote, updatedEv)
            }
        }
        if (entryId != null) {
            viewModelScope.launch {
                historyRepository.updateRecognizedMeal(entryId, trimmed)
            }
        }
    }

    private suspend fun reEvaluateMeal(
        trimmed: String,
        settings: Settings?,
        promptBundle: PromptBundle?,
        uri: Uri?,
        entryId: Long?,
        currentNote: String
    ) {
        val resolvedSettings = settings ?: settingsRepository.currentSettings()
        if (!networkChecker.isInternetAvailable()) {
            val msg = promptRepository?.noInternetCannotRateMessage()
                ?: "Keine Internetverbindung – KI-Bewertung ist aktuell nicht möglich."
            _uiState.update { it.copy(isBusy = false, error = msg) }
            return
        }
        _uiState.update { it.copy(isBusy = true, error = null) }

        val photoUriToUse = resolvePhotoUriForEntry(entryId, uri)
        val dataUriResult = prepareDataUri(photoUriToUse)
        if (dataUriResult.isFailure) {
            _uiState.update {
                it.copy(
                    error = ErrorMapper.toUserMessage(dataUriResult.exceptionOrNull() ?: Exception()),
                    isBusy = false
                )
            }
            return
        }
        val dataUri = dataUriResult.getOrNull()

        val res = executeReEvaluationRequest(trimmed, resolvedSettings, promptBundle, dataUri)
        if (res == null) {
            _uiState.update { it.copy(isBusy = false) }
            return
        }

        res.onSuccess { ev ->
            applyReEvaluationSuccess(trimmed, ev, currentNote, entryId)
        }.onFailure { e ->
            _uiState.update { it.copy(error = ErrorMapper.toUserMessage(e), isBusy = false) }
        }
    }

    private suspend fun resolvePhotoUriForEntry(entryId: Long?, defaultUri: Uri?): Uri? {
        if (entryId == null) return defaultUri
        val entry = historyRepository.getAll().find { it.id == entryId }
        val f = entry?.let { historyRepository.photoFileOf(it) }
        return if (f != null && f.exists()) Uri.fromFile(f) else defaultUri
    }

    private suspend fun prepareDataUri(photoUri: Uri?): Result<String?> = runCatching {
        photoUri?.let { withContext(dispatchers.io) { imagePreprocessor.prepareImageDataUri(it) } }
    }

    private suspend fun executeReEvaluationRequest(
        trimmed: String,
        settings: Settings,
        promptBundle: PromptBundle?,
        dataUri: String?
    ): Result<Evaluation>? {
        if (dataUri != null) {
            val resolvedPrompts = promptBundle
                ?: promptRepository?.createReEvaluatePromptBundle(trimmed)
                ?: promptRepository?.createAnalyzePromptBundle(trimmed)
                ?: PromptBundle("", "", "", "", "", "", "")
            return apiService.analyze(dataUri, settings, resolvedPrompts)
        }
        val textPrompt = promptRepository?.createAnalyzeTextPrompt(settings.goals, trimmed) ?: return null
        return apiService.analyzeText(textPrompt, settings)
    }

    private suspend fun applyReEvaluationSuccess(
        trimmed: String,
        ev: Evaluation,
        currentNote: String,
        entryId: Long?
    ) {
        val resolvedMeal = trimmed.ifBlank { ev.recognizedMeal }
        val finalEv = ev.copy(recognizedMeal = resolvedMeal)
        if (currentNote.isNotBlank()) {
            settingsRepository.pushRecentNote(currentNote, finalEv)
        }
        savedStateHandle[KEY_EVALUATION] = AppJson.encodeToString(finalEv)
        _uiState.update { it.copy(evaluation = finalEv, isBusy = false) }

        if (entryId != null) {
            historyRepository.updateEvaluation(entryId, finalEv.goalResults, finalEv.summary)
            historyRepository.updateRecognizedMeal(entryId, resolvedMeal)
            val entry = historyRepository.getAll().find { it.id == entryId }
            if (entry != null) {
                historyRepository.deleteDayFazitForEntry(entry)
                historyRepository.deleteWeekFazitForEntry(entry)
            }
        }
    }

    fun reset() {
        analyzeJob?.cancel()
        val currentUri = savedStateHandle.get<String>(KEY_PHOTO_URI)?.let { Uri.parse(it) }
            ?: _uiState.value.photoPreviewUri
        val wasSaved = savedStateHandle.get<Boolean>(KEY_SAVED_TO_HISTORY) ?: _uiState.value.savedToHistory
        if (!wasSaved && currentUri != null) {
            photoCaptureManager?.deleteCaptureFile(currentUri)
        }
        savedStateHandle.remove<String>(KEY_NOTE)
        savedStateHandle.remove<String>(KEY_PHOTO_URI)
        savedStateHandle.remove<Boolean>(KEY_SHOW_REVIEW)
        savedStateHandle.remove<Boolean>(KEY_SHOW_CAMERA)
        savedStateHandle.remove<Boolean>(KEY_SHOW_RECOGNIZED_EDIT)
        savedStateHandle.remove<Boolean>(KEY_SAVED_TO_HISTORY)
        savedStateHandle.remove<Long>(KEY_SAVED_ENTRY_ID)
        savedStateHandle.remove<Boolean>(KEY_MENU_OPEN)
        savedStateHandle.remove<String>(KEY_EVALUATION)
        savedStateHandle.remove<Boolean>(KEY_OFFLINE_NO_RATING)
        _uiState.update { MainUiState() }
    }
}
