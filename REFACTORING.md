# Refactoring-Backlog & Code-Review: Besseresser-App

Dieses Dokument fasst die Ergebnisse des umfassenden Code-Reviews der **Besseresser-App** (`de.gurum.besseresser`) zusammen. Es analysiert gefundene Bugs, Schichten- und Architekturverletzungen (Clean Code) sowie Optimierungspotenziale nach modernen Android- und Jetpack-Compose-Best-Practices.

---

## 1. Management Summary & Gesamtüberblick

* **Codebasis-Gesundheit:** Gut strukturiertes MVVM-Projekt mit Koin-DI, Room-DB, Jetpack Compose und Coroutines/Flow. Hohe Testabdeckung für Fachlogik und Serialisierung vorhanden (über 300 Unit-Tests).
* **Hauptproblemfelder:**
  1. **Schichtenverletzungen:** Der Data- und Domain-Layer (`PromptRepository`, `TriggerAutoFazitUseCase`) importiert Datumsformatierer und Berechnungsfunktionen direkt aus dem UI-Layer (`de.gurum.besseresser.ui.*`).
  2. **Fehlschlagender Unit-Test:** `ViewModelCoverageTest > updateRecognizedMeal triggers re-evaluation` schlägt auf der JVM fehl, weil Android-Framework-Aufrufe (`Uri.parse`) ohne Mock/Robolectric `null` liefern und optionale Repositories nicht greifen.
  3. **God-ViewModels:** `HistoryViewModel` (714 Zeilen) und `MainViewModel` (455 Zeilen) tragen zu viele parallele Verantwortlichkeiten (State-Management, Navigation-Flags, Dateisystem, KI-Trigger, Reordering, Undo-Timer).
  4. **Compose-Performance & Stabilität:** State-Klassen verwenden Standard-`List<T>`, wodurch der Compose-Compiler diese Parameter als instabil einstuft und unnötige Recompositions verursacht.

---

## 2. Bugs & Laufzeit-Risiken (Priorität: Hoch)

### 🔴 BUG-01: Fehlschlagender Unit-Test in `ViewModelCoverageTest`
* **Ort:** `app/src/test/java/de/gurum/besseresser/ViewModelCoverageTest.kt` (Zeile 262) & `MainViewModel.kt`
* **Problem:** Beim Testen von `updateRecognizedMeal` wird `SavedStateHandle("main_photo_uri" to "file:///test/photo.jpg")` gesetzt. Auf der JVM liefert `Uri.parse(...)` standardmäßig `null`. Dadurch verzweigt `MainViewModel` in den Text-Prompt-Zweig, welcher fehlschlägt/abbricht, da `promptRepository` im Testkonstruktor optional (`null`) ist.
* **Lösung:**
  1. Entkopplung von `Uri`-Parsing in ViewModel über einen injizierbaren `UriParser` oder String-basierte Pfadverarbeitung im Domain-Layer.
  2. Robuste Fallbacks im ViewModel und Verwendung von `TestUri` im Unit-Test.

### 🔴 BUG-02: Redundante DB-Abfragen im reaktiven Flow von `HistoryViewModel`
* **Ort:** `app/src/main/java/de/gurum/besseresser/ui/HistoryViewModel.kt` (Zeilen 140–147)
* **Problem:** Innerhalb des `combine`-Blocks von `repo.getAllFlow()`, `repo.getDayFazitsFlow()` und `repo.getWeekFazitsFlow()` wird synchron `repo.loadWeekFazit(targetWk)` aufgerufen, obwohl `rawWeekFazits` bereits alle Wochenfazits aus Room enthält. Dies führt bei jeder Datenbankänderung zu zusätzlichen, blockierenden I/O-Leseoperationen im Flow-Transformator.
* **Lösung:** Direkte Verwendung der bereits emittierten `rawWeekFazits`-Map statt erneutem `repo.loadWeekFazit`-Aufruf.

### 🔴 BUG-03: Integer-Überlaufgefahr bei Epoch-Milli-Berechnung in `ProfileScreen`
* **Ort:** `app/src/main/java/de/gurum/besseresser/ui/ProfileScreen.kt` (Zeile 318)
* **Problem:** `LocalDate.parse(it).toEpochDay() * 86_400_000` multipliziert ein `Long` mit einem `Int`-Literal (`86_400_000`).
* **Lösung:** Explizite Verwendung von `86_400_000L` bzw. `TimeUnit.DAYS.toMillis(...)` oder `atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()`.

### 🔴 BUG-04: Stille Fehlerverschluckung bei Kamera-Bilddrehung
* **Ort:** `app/src/main/java/de/gurum/besseresser/ui/CameraScreen.kt` (Zeilen 147–152) & `PhotoStorage.kt`
* **Problem:** In `CameraCaptureScreen` wird `PhotoStorage.correctOrientation(outputFile)` in einem separaten Coroutinen-Scope ohne `try-catch` oder Fehlerbehandlung ausgeführt. Tritt bei der Bildkompression ein I/O- oder Out-Of-Memory-Fehler auf, wird `isCapturing = false` und `hasCaptured = true` gesetzt, wodurch dem Nutzer ein potenziell defektes Bild angezeigt wird.
* **Lösung:** Rückgabewert `Result<Unit>` von `correctOrientation` prüfen und bei Fehler einen UI-Hinweis anzeigen.

### 🔴 BUG-05: Inkonsistente URI-Freigabe für externe Intents / FileProvider
* **Ort:** `HistoryDetailViewModel.kt`, `HistoryDetailScreen.kt`, `PhotoCaptureManager.kt`
* **Problem:** Kommentar in `HistoryDetailViewModel` behauptet, `FileProvider` funktioniere nicht für `filesDir/history`. Gleichzeitig wurde `file_paths.xml` erweitert (`<files-path name="history" path="history/" />`). An manchen Stellen wird noch `Uri.fromFile()` anstelle von `FileProvider.getUriForFile()` verwendet. Auf Android 7.0+ (API 24+) führt das Weitergeben von `file://`-URIs an externe Apps (z. B. Image-Viewer/Share-Intents) zu einer `FileUriExposedException`.
* **Lösung:** Vereinheitlichung aller File-Sharing- und Intent-Zugriffe über den `FileProvider`.

---

## 3. Architektur & Clean Code (Priorität: Hoch bis Mittel)

### 🟡 ARCH-01: Schichtenverletzung (Data/Domain-Layer hängt von UI ab)
* **Ort:**
  * `app/src/main/java/de/gurum/besseresser/data/PromptRepository.kt`:
    `import de.gurum.besseresser.ui.DATE_FORMATTER`
    `import de.gurum.besseresser.ui.formatTime`
  * `app/src/main/java/de/gurum/besseresser/data/TriggerAutoFazitUseCase.kt`:
    `import de.gurum.besseresser.ui.groupByDay`
    `import de.gurum.besseresser.ui.isFazitOutdated`
    `import de.gurum.besseresser.ui.latestDueWeekKey`
    `import de.gurum.besseresser.ui.FAZIT_AUTO_HOUR`
* **Problem:** Daten- und UseCase-Klassen importieren UI-Code. Dies verletzt das Clean-Architecture-Prinzip (Abhängigkeiten dürfen nur von außen/UI nach innen/Domain/Data zeigen, nie umgekehrt).
* **Lösung:**
  1. Extraktion aller Datumsberechnungen und Formatierer in ein separates Modul/Package `de.gurum.besseresser.domain.util` oder `de.gurum.besseresser.util`.
  2. Verschiebung von `groupByDay`, `isFazitOutdated`, `latestDueWeekKey` und `FAZIT_AUTO_HOUR` in den Domain- bzw. Model-Layer (`model/HistoryStore.kt` oder `domain/FazitDomainLogic.kt`).

### 🟡 ARCH-02: God-ViewModels & Aufteilung von Verantwortlichkeiten
* **Ort:** `HistoryViewModel.kt` (714 Zeilen), `MainViewModel.kt` (455 Zeilen)
* **Problem:**
  * `HistoryViewModel` verwaltet über 10 `SavedStateHandle`-Schlüssel, steuert Dialoge (Nacherfassen, Kamera, Review, TimePicker), Reordering, Fazit-Erstellung, Auto-Fazits und Undo-Löschungen.
  * `MainViewModel` kümmert sich gleichzeitig um Kamera-Trigger, Shared-Intents, Text-Analysen, Recent-Notes-Updates und Dialog-Zustände.
* **Lösung:**
  * Auslagerung der UI-State-Logik für Dialoge (z. B. `NacherfassenState`, `DuplicateState`) in eigene State-Holder oder dedizierte Sub-ViewModels.
  * Konsequente Kapselung von Anwendungsfällen in UseCases (z. B. `ReorderHistoryUseCase`, `DeleteHistoryUseCase`, `EvaluateMealUseCase`).

### 🟡 ARCH-03: Hardcodierte Fallback-Strings in Interfaces
* **Ort:** `app/src/main/java/de/gurum/besseresser/data/PromptRepository.kt` (Zeilen 28–29)
* **Problem:** Im Interface `PromptRepository` sind Standard-Methoden mit deutschem Text hinterlegt (`"Keine Internetverbindung – ohne KI-Bewertung fortgefahren."`). Wenn ein Mock oder eine alternative Implementierung greift, wird die Internationalisierung (`strings.xml`) umgangen.
* **Lösung:** Entfernen der hartcodierten Interface-Defaults oder Bereitstellung über einen typisierten Fehler- / Ressourcen-Provider.

### 🟡 ARCH-04: Duplizierte Datums- und Zeit-Formatierungslogik
* **Ort:** `DayGroupHeader.kt`, `FazitCard.kt`, `HistoryDetailScreen.kt`, `PromptRepository.kt`, `ManualEntryDialog.kt`
* **Problem:** Aufrufe wie `Instant.ofEpochMilli(...).atZone(ZoneId.systemDefault()).toLocalDate()` und `DateTimeFormatter.ofPattern(...)` sind an zahlreichen Stellen im UI- und Data-Code verstreut.
* **Lösung:** Zentrale `DateTimeUtils`-Klasse oder Extension-Functions auf `Long`/`LocalDate`/`LocalTime`.

---

## 4. Android & Jetpack Compose Best Practices (Priorität: Mittel)

### 🔵 AND-01: Compose Recomposition-Performance (Instabile Parameter in UiState)
* **Ort:** `HistoryUiState.kt`, `MainUiState.kt`
* **Problem:** `HistoryUiState` und `MainUiState` enthalten Standard-Kotlin-Sammlungen wie `List<HistoryEntry>`, `Set<String>`, `Map<String, DayFazit>`. Der Jetpack Compose Compiler stuft Standard-Interfaces aus `kotlin.collections.*` als instabil ein, da sie theoretisch mutable Implementierungen sein könnten. Dadurch werden Composables wie `HistoryListScreen` bei jeder StateFlow-Änderung komplett neu recomposed, anstatt unveränderte Einträge zu skippen.
* **Lösung:**
  1. Verwendung von `kotlinx.collections.immutable` (`ImmutableList`, `ImmutableSet`, `ImmutableMap`) in den UI-State-Klassen.
  2. Alternativ Kennzeichnung aller State-Holders mit `@Immutable` / `@Stable`.

### 🔵 AND-02: Monolithische Dialoge & fehlendes State Hoisting
* **Ort:** `app/src/main/java/de/gurum/besseresser/ui/ManualEntryDialog.kt` (532 Zeilen)
* **Problem:** `ManualEntryDialog.kt` enthält mehrere verschachtelte Dialoge (`NacherfassenChoiceDialog`, `AddMealNoPhotoScreen`, `BackdatedBusyDialog`) mit internem `remember { mutableStateOf(...) }` und direkten Repository-Calls/Prompts.
* **Lösung:** Aufteilung in kleinere, wiederverwendbare Composable-Dateien und vollständiges Hoisting von Ereignissen (`onDismiss`, `onConfirm`, `onTimeSelected`).

### 🔵 AND-03: Modifier-Chaining & fehlende Parameter-Weiterleitung
* **Ort:** Diverse Composable-Funktionen in `ui/`
* **Problem:** Mehrere Composables bieten keinen `modifier: Modifier = Modifier`-Parameter an oder überschreiben den äußeren Modifier mit `Modifier.fillMaxWidth()` am Root-Element, was die Layout-Flexibilität von übergeordneten Screens einschränkt.
* **Lösung:** Android-Compose-Richtlinie umsetzen: Jedes Composable sollte optional `modifier: Modifier = Modifier` akzeptieren und diesen an sein innerstes Root-Layout übergeben.

### 🔵 AND-04: Fehlende Room-Indizes für Abfrageoptimierung
* **Ort:** `app/src/main/java/de/gurum/besseresser/data/HistoryEntity.kt`, `WeekFazitEntity.kt`
* **Problem:** In `HistoryEntity` und `WeekFazitEntity` fehlen explizite Indizes auf `dateMillis` und `weekKey`. Bei wachsendem Verlauf (insbesondere ohne automatische Retention) führen Sortierungen und Bereichsabfragen (`filter { it.dateMillis >= ... }`) zu Full-Table-Scans.
* **Lösung:** Hinzufügen von `@Entity(indices = [Index("dateMillis"), Index("weekKey")])` zu den Room-Entities.

---

## 5. Testbarkeit & Qualitätssicherung (Priorität: Mittel)

### 🔵 QA-01: JVM-Unit-Test-Entkopplung von Android-Framework-Klassen
* **Ort:** `app/src/test/java/`
* **Problem:** ViewModels verlassen sich direkt auf `android.net.Uri` und Android-spezifische Hilfsklassen. Ohne Robolectric oder Interfaces führt dies in reinen JVM-Tests zu Null-Pointer-Rückgaben oder erfordert aufwendige Mocks (`TestUri`).
* **Lösung:** Domain-Modelle sollten für Bildpfade reine Strings oder typisierte Pfad-Wrapper nutzen; Umwandlung in `android.net.Uri` erfolgt erst an der System-UI-Grenze.

### 🔵 QA-02: Fehlende automatisierte Room-Migrations-Tests
* **Ort:** `app/schemas/` & `app/src/test/java/`
* **Problem:** KSP exportiert Schemata (`room.schemaLocation`), es existieren jedoch keine `MigrationTestHelper`-Tests für zukünftige Schema-Versionen. Bei einem Versionssprung von DB Version 1 auf 2 droht Datenverlust, wenn `fallbackToDestructiveMigration` unbeabsichtigt greift.
* **Lösung:** Einrichtung von `androidx.room.testing.MigrationTestHelper` in den Instrumentierungs- oder JVM-Tests.

---

## 6. Priorisierter Refactoring-Fahrplan (Roadmap)

| Phase | Aufgabe / Finding | Nutzen / Ziel | Geschätzter Aufwand |
|---|---|---|---|
| **Phase 1: Quick-Wins & Fixes** | **BUG-01:** Unit-Test & Uri-Handling fixen<br>**BUG-02:** Redundanten `loadWeekFazit`-Call entfernen<br>**BUG-03:** `ProfileScreen` Long-Multiplikation fixen | Grüne Test-Pipeline & fehlerfreie Laufzeit | Gering (1–2 Stunden) |
| **Phase 2: Architektur-Sanierung** | **ARCH-01:** Schichtenverletzungen auflösen (Domain/Util extrahieren)<br>**ARCH-03:** Hardcodierte String-Fallbacks bereinigen<br>**ARCH-04:** Date/Time-Utils zentralisieren | Saubere Schichtentrennung, Wartbarkeit & Internationalisierung | Mittel (2–4 Stunden) |
| **Phase 3: ViewModel-Refactoring** | **ARCH-02:** `HistoryViewModel` und `MainViewModel` in UseCases & Sub-State-Holder aufteilen | Testbarkeit, Lesbarkeit & Single-Responsibility | Mittel bis Hoch (4–6 Stunden) |
| **Phase 4: Compose- & DB-Optimierung** | **AND-01:** `kotlinx.collections.immutable` einführen<br>**AND-04:** Room-Indizes ergänzen<br>**AND-02 / AND-03:** Dialog-Dateien aufteilen & Modifier-Regeln anwenden | Recomposition-Performance & flüssigere UI | Mittel (3–4 Stunden) |
