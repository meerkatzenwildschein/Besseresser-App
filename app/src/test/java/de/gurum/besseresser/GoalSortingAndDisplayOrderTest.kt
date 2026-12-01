package de.gurum.besseresser

import de.gurum.besseresser.data.AppDispatchers
import de.gurum.besseresser.data.BesseresserApiService
import de.gurum.besseresser.data.ImagePreprocessor
import de.gurum.besseresser.data.toEntity
import de.gurum.besseresser.data.toWeekEntity
import de.gurum.besseresser.model.AppJson
import de.gurum.besseresser.model.DayFazit
import de.gurum.besseresser.model.Evaluation
import de.gurum.besseresser.model.GoalResult
import de.gurum.besseresser.model.HistoryEntry
import de.gurum.besseresser.model.RecentNote
import de.gurum.besseresser.model.RecentNotesLogic
import de.gurum.besseresser.model.Settings
import de.gurum.besseresser.model.TrafficLight
import de.gurum.besseresser.model.WeightedGoal
import de.gurum.besseresser.model.sortedByGoalTexts
import de.gurum.besseresser.model.sortedByGoals
import de.gurum.besseresser.model.toWeightedGoals
import de.gurum.besseresser.model.withSortedGoalResults
import de.gurum.besseresser.model.withSortedGoalResultsByTexts
import de.gurum.besseresser.ui.HistoryDetailViewModel
import de.gurum.besseresser.ui.HistoryViewModel
import de.gurum.besseresser.ui.SetupViewModel
import de.gurum.besseresser.ui.zielePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.serialization.encodeToString

@OptIn(ExperimentalCoroutinesApi::class)
class GoalSortingAndDisplayOrderTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testDispatchers = AppDispatchers(testDispatcher, testDispatcher, testDispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sortedByGoals sorts goal results strictly according to configured goals`() {
        val configured = listOf("Protein", "Gemüse", "Wenig Zucker").toWeightedGoals()
        val results = listOf(
            GoalResult("Wenig Zucker", TrafficLight.YELLOW, "Zu süß"),
            GoalResult("Protein", TrafficLight.GREEN, "Viel Eiweiß"),
            GoalResult("Gemüse", TrafficLight.RED, "Kein Gemüse")
        )

        val sorted = results.sortedByGoals(configured)

        assertEquals(listOf("Protein", "Gemüse", "Wenig Zucker"), sorted.map { it.goal })
        assertEquals(TrafficLight.GREEN, sorted[0].rating)
        assertEquals(TrafficLight.RED, sorted[1].rating)
        assertEquals(TrafficLight.YELLOW, sorted[2].rating)
    }

    @Test
    fun `sortedByGoals handles case-insensitivity and extra whitespace`() {
        val configured = listOf("  protein  ", "GEMÜSE").toWeightedGoals()
        val results = listOf(
            GoalResult("gemüse", TrafficLight.GREEN, "ok"),
            GoalResult("Protein  ", TrafficLight.YELLOW, "ok")
        )

        val sorted = results.sortedByGoals(configured)
        assertEquals(listOf("Protein  ", "gemüse"), sorted.map { it.goal })
    }

    @Test
    fun `sortedByGoals appends unconfigured goals at the end preserving relative order`() {
        val configured = listOf("Ziel B", "Ziel A").toWeightedGoals()
        val results = listOf(
            GoalResult("Alt 1", TrafficLight.GREEN),
            GoalResult("Ziel A", TrafficLight.YELLOW),
            GoalResult("Alt 2", TrafficLight.RED),
            GoalResult("Ziel B", TrafficLight.GREEN)
        )

        val sorted = results.sortedByGoals(configured)
        assertEquals(listOf("Ziel B", "Ziel A", "Alt 1", "Alt 2"), sorted.map { it.goal })
    }

    @Test
    fun `sortedByGoalTexts sorts using list of string`() {
        val configured = listOf("B", "A")
        val results = listOf(
            GoalResult("A", TrafficLight.GREEN),
            GoalResult("B", TrafficLight.YELLOW)
        )

        val sorted = results.sortedByGoalTexts(configured)
        assertEquals(listOf("B", "A"), sorted.map { it.goal })
    }

    @Test
    fun `HistoryEntry and Evaluation withSortedGoalResults preserve metadata and sort results`() {
        val configured = listOf("G2", "G1").toWeightedGoals()
        val results = listOf(
            GoalResult("G1", TrafficLight.GREEN),
            GoalResult("G2", TrafficLight.YELLOW)
        )

        val ev = Evaluation(
            goalResults = results,
            summary = "Super Mahlzeit",
            recognizedMeal = "Pasta"
        )
        val sortedEv = ev.withSortedGoalResults(configured)
        assertEquals(listOf("G2", "G1"), sortedEv.goalResults.map { it.goal })
        assertEquals("Super Mahlzeit", sortedEv.summary)
        assertEquals("Pasta", sortedEv.recognizedMeal)

        val entry = HistoryEntry(
            id = 42L,
            dateMillis = 1000L,
            photoFile = "test.jpg",
            goalResults = results,
            summary = "Eintrag",
            note = "Notiz",
            recognizedMeal = "Salat",
            backdated = true
        )
        val sortedEntry = entry.withSortedGoalResults(configured)
        assertEquals(listOf("G2", "G1"), sortedEntry.goalResults.map { it.goal })
        assertEquals(42L, sortedEntry.id)
        assertEquals("test.jpg", sortedEntry.photoFile)
        assertEquals("Salat", sortedEntry.recognizedMeal)
        assertEquals(true, sortedEntry.backdated)
    }

    @Test
    fun `findMatchingEvaluation returns cached evaluation sorted by requested goals`() {
        val requestedGoals = listOf("Z2", "Z1")
        val cachedResults = listOf(
            GoalResult("Z1", TrafficLight.GREEN),
            GoalResult("Z2", TrafficLight.RED)
        )
        val note = RecentNote(
            text = "Mittagessen",
            evaluation = Evaluation(goalResults = cachedResults, summary = "Zusammenfassung")
        )

        val match = RecentNotesLogic.findMatchingEvaluation(listOf(note), "Mittagessen", requestedGoals)
        assertNotNull(match)
        assertEquals(listOf("Z2", "Z1"), match!!.goalResults.map { it.goal })
    }

    @Test
    fun `zielePreview respects configured goals order`() {
        val configured = listOf("Z2", "Z1", "Z3").toWeightedGoals()
        val entry = HistoryEntry(
            goalResults = listOf(
                GoalResult("Z1", TrafficLight.GREEN),
                GoalResult("Z2", TrafficLight.YELLOW),
                GoalResult("Z3", TrafficLight.RED)
            )
        )

        val preview = zielePreview(entry, "Leer", "+1 weitere", configuredGoals = configured)
        assertEquals("Z2, Z1 +1 weitere", preview)
    }

    @Test
    fun `HistoryViewModel reacts to settings changes and sorts entries by updated goal order`() = runTest(testDispatcher) {
        val initialSettings = Settings(
            baseUrl = "https://ai.example.com",
            apiKey = "key",
            model = "gpt-4o",
            goals = listOf("Ziel A", "Ziel B", "Ziel C").toWeightedGoals()
        )
        val settingsRepo = FakeSettingsRepository(initialSettings = initialSettings)
        val histRepo = FakeHistoryRepository()

        val entry = histRepo.add(
            photoUri = null,
            ev = Evaluation(
                goalResults = listOf(
                    GoalResult("Ziel A", TrafficLight.GREEN),
                    GoalResult("Ziel B", TrafficLight.YELLOW),
                    GoalResult("Ziel C", TrafficLight.RED)
                ),
                recognizedMeal = "Reisgericht"
            )
        )

        val vm = HistoryViewModel(
            apiService = FakeApiService(),
            historyRepository = histRepo,
            settingsRepository = settingsRepo,
            imagePreprocessor = FakeImagePreprocessor(),
            dispatchers = testDispatchers
        )

        advanceUntilIdle()
        var currentEntries = vm.uiState.value.entries
        assertEquals(1, currentEntries.size)
        assertEquals(listOf("Ziel A", "Ziel B", "Ziel C"), currentEntries[0].goalResults.map { it.goal })

        // Now change goal order in settings (e.g. Ziel C moved to the top, then Ziel A, then Ziel B)
        val updatedSettings = initialSettings.copy(
            goals = listOf("Ziel C", "Ziel A", "Ziel B").toWeightedGoals()
        )
        settingsRepo.save(updatedSettings)
        advanceUntilIdle()

        currentEntries = vm.uiState.value.entries
        assertEquals(listOf("Ziel C", "Ziel A", "Ziel B"), currentEntries[0].goalResults.map { it.goal })
        assertEquals(listOf("Ziel C", "Ziel A", "Ziel B"), vm.uiState.value.configuredGoals.map { it.text })
    }

    @Test
    fun `HistoryDetailViewModel reacts to settings changes and updates entry goal order`() = runTest(testDispatcher) {
        val initialSettings = Settings(
            baseUrl = "https://ai.example.com",
            apiKey = "key",
            model = "gpt-4o",
            goals = listOf("Alpha", "Beta").toWeightedGoals()
        )
        val settingsRepo = FakeSettingsRepository(initialSettings = initialSettings)
        val histRepo = FakeHistoryRepository()

        val entry = histRepo.add(
            photoUri = null,
            ev = Evaluation(
                goalResults = listOf(
                    GoalResult("Alpha", TrafficLight.GREEN),
                    GoalResult("Beta", TrafficLight.RED)
                ),
                recognizedMeal = "Salat"
            )
        )

        val detailVm = HistoryDetailViewModel(
            entryId = entry.id,
            historyRepository = histRepo,
            settingsRepository = settingsRepo,
            apiService = FakeApiService(),
            imagePreprocessor = FakeImagePreprocessor(),
            dispatchers = testDispatchers
        )

        advanceUntilIdle()
        var loadedEntry = detailVm.uiState.value.entry
        assertNotNull(loadedEntry)
        assertEquals(listOf("Alpha", "Beta"), loadedEntry!!.goalResults.map { it.goal })

        // Reorder goals in settings: Beta first, Alpha second
        settingsRepo.save(initialSettings.copy(goals = listOf("Beta", "Alpha").toWeightedGoals()))
        advanceUntilIdle()

        loadedEntry = detailVm.uiState.value.entry
        assertNotNull(loadedEntry)
        assertEquals(listOf("Beta", "Alpha"), loadedEntry!!.goalResults.map { it.goal })
    }

    @Test
    fun `SetupViewModel moving goals up and down persists exact order and impacts settings`() = runTest(testDispatcher) {
        val initialSettings = Settings(
            baseUrl = "https://ai.example.com",
            apiKey = "key",
            model = "gpt-4o",
            goals = listOf("Ziel 1", "Ziel 2", "Ziel 3").toWeightedGoals()
        )
        val settingsRepo = FakeSettingsRepository(initialSettings = initialSettings)
        val setupVm = SetupViewModel(
            apiService = FakeApiService(),
            backupService = FakeBackupService(),
            settingsRepository = settingsRepo
        )
        setupVm.init(initialSettings, emptyList())
        advanceUntilIdle()

        assertEquals(listOf("Ziel 1", "Ziel 2", "Ziel 3"), setupVm.uiState.value.goals.map { it.text })

        // Move Ziel 3 up to index 1
        setupVm.moveGoalUp(2)
        assertEquals(listOf("Ziel 1", "Ziel 3", "Ziel 2"), setupVm.uiState.value.goals.map { it.text })

        // Move Ziel 1 down to index 1
        setupVm.moveGoalDown(0)
        assertEquals(listOf("Ziel 3", "Ziel 1", "Ziel 2"), setupVm.uiState.value.goals.map { it.text })

        val updated = Settings(
            baseUrl = setupVm.uiState.value.url,
            apiKey = setupVm.uiState.value.key,
            model = setupVm.uiState.value.model,
            goals = setupVm.uiState.value.goals
        )
        settingsRepo.save(updated)
        advanceUntilIdle()

        val saved = settingsRepo.currentSettings()
        assertEquals(listOf("Ziel 3", "Ziel 1", "Ziel 2"), saved.goals.map { it.text })
    }

    @Test
    fun `DayFazit with tipp round-trips through JSON and Room entities`() {
        val fazit = DayFazit(
            dayKey = "20261127",
            rating = TrafficLight.YELLOW,
            text = "Etwas zu viel Zucker am Nachmittag.",
            entryIds = listOf(1L, 2L),
            createdAt = 12345L,
            fingerprint = "fp123",
            tipp = "Ersetze den Nachmittagssnack durch Nüsse oder Obst."
        )

        // 1. JSON Roundtrip
        val json = AppJson.encodeToString(fazit)
        assertTrue(json.contains("\"tipp\":\"Ersetze den Nachmittagssnack durch Nüsse oder Obst.\""))
        val decoded = AppJson.decodeFromString<DayFazit>(json)
        assertEquals(fazit, decoded)
        assertEquals("Ersetze den Nachmittagssnack durch Nüsse oder Obst.", decoded.tipp)

        // 2. DayFazitEntity Roundtrip
        val entity = fazit.toEntity()
        assertEquals("Ersetze den Nachmittagssnack durch Nüsse oder Obst.", entity.tipp)
        val domain = entity.toDomain()
        assertEquals(fazit, domain)

        // 3. WeekFazitEntity Roundtrip
        val weekEntity = fazit.toWeekEntity()
        assertEquals("Ersetze den Nachmittagssnack durch Nüsse oder Obst.", weekEntity.tipp)
        val weekDomain = weekEntity.toDomain()
        assertEquals(fazit, weekDomain)
    }

    @Test
    fun `sortedByGoals and entities sanitize null string literals to null`() {
        val results = listOf(
            GoalResult("Ziel 1", TrafficLight.GREEN, "ok", "null"),
            GoalResult("Ziel 2", TrafficLight.YELLOW, "ok", "none"),
            GoalResult("Ziel 3", TrafficLight.RED, "ok", "NULL"),
            GoalResult("Ziel 4", TrafficLight.GREEN, "ok", "Guter Tipp")
        )
        val sorted = results.sortedByGoals(emptyList())
        assertNull(sorted[0].tipp)
        assertNull(sorted[1].tipp)
        assertNull(sorted[2].tipp)
        assertEquals("Guter Tipp", sorted[3].tipp)

        val fazitWithNullString = DayFazit(
            dayKey = "20261127",
            rating = TrafficLight.GREEN,
            text = "Alles super",
            tipp = "null"
        )
        val dayEntity = fazitWithNullString.toEntity()
        assertNull(dayEntity.toDomain().tipp)

        val weekEntity = fazitWithNullString.toWeekEntity()
        assertNull(weekEntity.toDomain().tipp)
    }
}
