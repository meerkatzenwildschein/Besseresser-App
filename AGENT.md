# AGENT.md – Besseresser (App)

## Zweck

Android-App „**Besseresser**" (`de.gurum.besseresser`): Nach einmaliger Einrichtung Essen fotografieren und pro persönlichem Ziel eine Ampel-Bewertung (🟢🟡🔴) von einer KI erhalten.
Der Name ist sprachneutral (Markenwort), `app_name` in beiden Locale-Dateien ist „Besseresser".

---

## Ablauf & Screen-Architektur

### 1. Navigation & System-Zurück (`BackHandler`)
- **System-Zurück navigiert konsistent zu On-Screen-Pfeilen:**
  - Detail → Verlauf (`historyEntry = null`)
  - Verlauf → Main (`showHistory = false`)
  - Profil → Main (`showProfile = false`)
  - Einstellungs-Overlay über abgeschlossenem Setup → Main (`showSetup = false`)
  - Kamera-Overlay → schließen
  - Foto-Review → verwerfen (Foto/Note/Fehler zurücksetzen)
- **Root-Screen:** Main (ohne Overlays) und Erst-Setup beenden die App bei System-Zurück (Android-Standard).
- **Animierte Übergänge:** Main/Historie/Detail laufen über `AnimatedContent` (`MainActivity.kt`, `AppScreen.order`-Enum steuert Slide-/Fade-Richtung).

### 2. Profil (`ui/ProfileScreen.kt`, `Profile` in `model/Store.kt`)
- **Optionale Angaben:**
  - **Geburtsdatum:** Material-DatePickerDialog (ISO `yyyy-MM-dd`, Anzeige `dd.MM.yyyy`; Alter wird dynamisch lokal berechnet via `Profile.ageYears`).
  - **Gewicht & Größe:** Gewicht in kg (Komma erlaubt, 1–700 kg), Größe in cm (30–280 cm).
  - **Geschlecht:** Typsicheres Enum `Gender` (`MALE`, `FEMALE`, `DIVERSE`, `NONE`), Chip-Reihe im UI.
  - **Freitext:** Anmerkungen / Vorerkrankungen / Diäten.
- **Speichern:** Auch komplett leer möglich („nicht gesetzt"). Persistiert in `besseresser_prefs`.
- **Automatischer Erststart:** Öffnet sich nach dem ersten erfolgreichen Setup automatisch (`firstRun`-Flag).
- **Verwendung in KI-Prompts:** Fließt als Kontextzeile in das Tagesfazit ein (`profileContextLine`), nicht jedoch in die Einzelmahlzeiten-Auswertung.

### 3. Setup & Einstellungen (`ui/SetupScreen.kt`, `data/Repositories.kt`, `data/KeyVault.kt`)
- **Konfiguration:**
  - **Ziele:** Freitext, ein Ziel pro Zeile (Default: `DEFAULT_GOALS` aus `SetupScreen.kt`).
  - **API-URL:** Basis-URL einer OpenAI-kompatiblen Schnittstelle (z. B. `https://api.openai.com/v1`).
  - **API-Key:** AES-256-GCM-verschlüsselt via Android-Keystore (`KeyVault.kt`), im SharedPreference-Storage liegt nur das Chiffrat.
  - **Modell:** Name des Vision-fähigen Modells (z. B. `gpt-4o-mini`).
  - **App-Identifikation (OpenRouter):** Sendet bei allen Anfragen (`/chat/completions` und `/models`) die Header `X-Title: Besseresser`, `HTTP-Referer: https://github.com/gurum/Besseresser-App` und `User-Agent: Besseresser`.
  - **Historien-Begrenzung (`retentionWeeks`, `retentionPhotosOnly`):** Nach so vielen vollen Wochen wird automatisch bereinigt (Default: `8`, `0` = nie löschen). Ist die Checkbox `retentionPhotosOnly` aktiv (Default: `true`), werden nur die speicherintensiven Fotos gelöscht und Mahlzeiteneinträge bleiben ohne Foto im Verlauf erhalten. Ist sie inaktiv, werden Einträge und Fotos komplett gelöscht. Bereinigung läuft beim App-Start im Hintergrund sowie beim Speichern geänderter Einstellungen via `AppStateViewModel` → `HistoryRepository.purgeOlderThanWeeks(weeks, photosOnly)`.
- **Anbieter-Auswahl & Modell-Liste:**
  - Dialog zur schnellen Auswahl bekannter Provider (`PROVIDERS`).
  - `ModelListScreen`: Ruft `{baseUrl}/models` ab und filtert primär nach Vision-fähigen Modellen (inkl. Debug-Report bei Fehlern).
- **Intelligente Zielaufteilung:**
  - Freitext-Ziele können beim Speichern per KI (`ApiClient.splitGoals`) in prägnante Einzelziele zerlegt werden.
  - `Settings.goalsWereSplit`-Flag verhindert redundante KI-Calls bei unveränderten Zielen.

### 4. Hauptbildschirm & Kamera (`ui/MainScreen.kt`, `ui/CameraScreen.kt`)
- **Hauptansicht:**
  - Burger-Menü oben rechts (Profil, Verlauf, Einstellungen).
  - Horizontale Wischgeste nach links öffnet den Verlauf (gesperrt bei laufender Auswertung oder ungespeichertem Zustand).
  - Fixierter Foto-CTA am unteren Bildschirmrand („Essen fotografieren" / „Essen bewerten" / Lade-Spinner).
  - Zentrierte „KI denkt"-Karte mit Spinner während der Analyse.
- **Eigene Kamera (CameraX, `CameraScreen.kt`):**
  - Live-Preview, Auslöser, direkte Foto-Prüfung und Anmerkungsfeld in einem Schritt.
  - EXIF-Orientierungskorrektur (`correctOrientation`).
  - Fallback auf Systemkamera (`TakePicture`), falls Kamera-Berechtigung fehlt oder Fehler auftreten.

### 5. Ergebnis & Auswertung (`ui/MainScreen.kt`, `ui/CommonUi.kt`)
- Pro Ziel eine Ampel-Zeile (🟢 Grün / 🟡 Gelb / 🔴 Rot / ⚪ Unbekannt) mit kurzer Begründung und bei Gelb/Rot einem konkreten Optimierungstipp („Wie mache ich es grün?", 💡).
- `CollapsibleSummaryBlock`: Gesamteindruck-Satz, erkannte Mahlzeit mit Portionsschätzung (🍽️) und Nutzer-Notiz (📝).
- `ErkanntEditDialog`: Nachträgliche Korrektur des erkannten Essens per Stift-Icon.

### 6. Verlauf & Historie (`ui/HistoryScreen.kt`, `model/HistoryStore.kt`)
- **Tages-Gruppierung:** Mahlzeiten nach Kalendertag gruppiert (`DayGroupHeader`).
- **KI-Tagesfazit:**
  - Tagesfazit-Chip mit Zustandsmaschine (Neu ermitteln, Lädt, Bereit, Veraltet).
  - Veraltet automatisch bei Änderungen an Einträgen oder Fingerprint-Mismatch (`dayFingerprint`).
  - Automatische Generierung für die beiden neuesten Tage ab 18:00 Uhr (`FAZIT_AUTO_HOUR`).
- **KI-Wochenfazit:**
  - Sonntags ab 18:00 Uhr am Ende der Liste sichtbar; fasst die gesamte Woche zusammen.
- **Nacherfassung:**
  - Mahlzeiten können nachträglich mit oder ohne Foto hinzugefügt werden (`AddMealNoPhotoScreen` / `ApiClient.analyzeText`).
  - Werden als `backdated = true` markiert (keine fingierte Uhrzeit, Kennzeichnung „nachträglich erfasst").
- **Notiz-Schnellauswahl (`RecentNotesLogic` + `SettingsRepository`):**
  - MRU-Speicher (max. 5 unmarkierte Einträge) plus dauerhafte Favoriten mit Sternchen (`RecentNote`).
  - Persistiert das KI-Ergebnis (`Evaluation` unter `"ev"`) direkt am `RecentNote`-Eintrag. Bei exaktem Text-Match und passenden Zielen wird die gespeicherte KI-Antwort direkt wiederverwendet (Startbildschirm sowie Nacherfassen mit/ohne Foto), ohne einen neuen KI-Request zu senden. Fällt ein unmarkierter Eintrag aus den Top 5 heraus, wird auch sein persistiertes KI-Ergebnis gelöscht.

### 7. Konfiguration & Datensicherung (`ui/ConfigScreen.kt`, `data/BackupStore.kt`)
- Im Burger-Menü ganz unten eingehängt (`Icons.Filled.Build`), zusätzlich beim Erststart direkt im `SetupScreen` erreichbar („Backup aus Datei importieren").
- **JSON-Export:** Speichert sämtliche App-Daten (Einstellungen inkl. entschlüsseltem API-Key, Ziele, Profil, Favoriten-Notizen sowie alle Verlaufseinträge mit Base64-codierten JPEG-Fotos, Tages- und Wochenfazits) als JSON-Datei direkt in den öffentlichen Ordner `Downloads` (`MediaStore.Downloads`).
- **JSON-Import:** Öffnet den System-Dateipicker (Startordner `Downloads`) und stellt alle Daten wieder her; doppelte oder vorhandene Einträge/Einstellungen werden überschrieben.
- **Verlaufsdaten zurücksetzen:** Löscht alle Mahlzeiten, Fotos, Tages- und Wochenfazits (mit Bestätigungsdialog), während Einstellungen, API-Key, Ziele, Profil und Notiz-Favoriten erhalten bleiben.

---

## KI-Schnittstelle & Prompt-Kontrakt

### JSON-Rückgabeformat (`data/ApiClient.kt`)

```json
{
  "bewertung": [
    { "ziel": "<Zieltext>", "ampel": "gruen|gelb|rot", "begruendung": "...", "tipp": "..." }
  ],
  "zusatz": "<Gesamteindruck-Satz>",
  "erkannt": "<Was die KI erkannt hat mit Mengenschätzung>"
}
```

- **Tolerantes Parsing:**
  - Unterstützt Alias-Keys (`results`, `summary`, `reason`, `tipp`/`tip`/`hinweis`/`optimierung`, `detected`, `food`, `meal`).
  - Bereinigt Markdown-Codeblöcke (`stripCodeFences`), repariert unvollständiges JSON heuristisch (`closeJson`).
  - Normalisiert Ampelfarben tolerant (`gruen`, `grün`, `green`, `gelb`, `yellow`, `rot`, `red`, Emojis).
- **Lokalisierung:**
  - Prompts werden aus `strings.xml` (Deutsch/Englisch) dynamisch übergeben (`PromptBundle`).

---

## Datenmodelle & Serialisierung (`model/Data.kt`)

Das Projekt nutzt `kotlinx.serialization` mit einer zentralen `AppJson`-Instanz (`ignoreUnknownKeys = true`, `isLenient = true`, `coerceInputValues = true`).

| Klasse / Enum | Beschreibung | Besonderheit |
|---|---|---|
| `TrafficLight` | Enum (`GREEN`, `YELLOW`, `RED`, `UNKNOWN`) | Eigener `TrafficLightSerializer`; UI-Farben/Labels als Compose-Extensions in `ui/AmpelUi.kt` |
| `Gender` | Enum (`MALE`, `FEMALE`, `DIVERSE`, `NONE`) | `GenderSerializer` mit String-Fallback |
| `GoalResult` | Ziel-Bewertung | Serialisiert mit `@SerialName("ziel")`, `@SerialName("ampel")`, `@SerialName("begruendung")`, optional `@SerialName("tipp")` |
| `Evaluation` | Gesamtbewertung einer Mahlzeit | Liste von `GoalResult`, `summary`, `erkannt` |
| `Settings` | Setup-Einstellungen | URL, verschlüsselter Key, Modell, Ziele-Liste, `goalsWereSplit`, `retentionWeeks`, `retentionPhotosOnly` |
| `Profile` | Nutzerdaten | `birthDate` (ISO), `weightKg`, `heightCm`, `notes`, `gender`, dynamisches `ageYears` |
| `HistoryEntry` | Gespeicherte Mahlzeit | ID, Datum, Foto-Pfad, Zielergebnisse, Notiz, Score-Berechnung (0..100) |
| `DayFazit` | Tagesbewertung | Ampel, Fazit-Text, Entry-IDs und `fingerprint` |
| `DayFazitResult` | KI-Ergebnis Tages-/Wochenfazit | Typsicheres Paar aus `TrafficLight` und Fazit-Text (`text`) |
| `ApiException` | API-Fehlermodell | Fehlertext, optionaler Monospace-`debugReport` und Root-Cause |
| `RecentNote` | Notiz-Schnellauswahl | Text (`t`), Sternchen-Favoriten-Status (`s`) und gecachtes KI-Ergebnis (`ev`) |

---

## Technik-Stack & Bibliotheken

| Komponente | Version / Detail |
|---|---|
| Sprache & Compiler | Kotlin 2.0.21 |
| UI-Framework | Jetpack Compose (BOM 2024.12.01), Material 3 |
| Android Gradle Plugin | 8.9.1 (Gradle 8.11.1) |
| SDK-Versionen | `compileSdk` / `targetSdk` = 36, `minSdk` = 26 |
| Persistenz | Room Database 2.6.1 (`androidx.room:room-runtime`, `room-ktx`, `room-compiler` via KSP 2.0.21-1.0.26) + Preferences DataStore 1.1.1 (Settings, Profil, RecentNotes, Theme/Sprache; migriert aus SharedPreferences) |
| Dependency Injection | Koin 4.0.4 (`koin-android`, `koin-androidx-compose`) – Container-Start in `BesseresserApp`, Modul in `di/AppModule.kt` |
| State Management | Jetpack Lifecycle ViewModel & Compose (`lifecycle-viewmodel-compose:2.8.7`, `StateFlow`) |
| Serialisierung | `kotlinx-serialization-json:1.7.3` |
| Kamera | CameraX 1.4.2 (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) |
| Navigation | Jetpack Navigation Compose 2.8.4 (`navigation-compose`) – `NavHost` in `MainActivity.kt` |
| Sicherheit | Android Keystore / AES-256-GCM (`KeyVault.kt`) |
| Tests | JUnit 4 (`DataSerializationTest.kt`, `ApiClientTest.kt`, `RoomDatabaseAndViewModelTest.kt`) |

---

## Projektstruktur

```
Besseresser-App/
├── AGENT.md                      ← Diese Architektur- & Kontextdatei
├── README.md                     ← Allgemeine Projektübersicht
├── REFACTORING.md                ← Abgeschlossene Refactoring-Roadmap & offene Punkte
├── docs/
│   └── FEATURE.md                ← Vollständige Funktionsdokumentation aller Features
├── build.gradle.kts              ← Root-Build-Skript mit Plugin-Definitionen (KSP, Kotlin, Compose)
├── settings.gradle.kts           ← Modul- & Repository-Konfiguration
├── gradle.properties
├── app/
│   ├── build.gradle.kts          ← App-Dependencies (Compose, Room, ViewModel, CameraX, Serialization)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/de/gurum/besseresser/
│       │   │   ├── BesseresserApp.kt       ← Application-Klasse, startet Koin (im Manifest registriert)
│       │   │   ├── di/
│       │   │   │   └── AppModule.kt        ← Koin-Modul: DB, DataStore, Repositories, ApiService, ViewModels
│       │   │   ├── model/                  ← Reine Domänenmodelle & Logik (kein Android-/Compose-Import)
│       │   │   │   ├── Data.kt             ← Enums (TrafficLight, Gender, AppThemeMode, AppLanguage), Settings, Evaluation, AppJson
│       │   │   │   ├── HistoryStore.kt     ← HistoryEntry, DayFazit, HistoryEntryLogic, Datums-/Fingerprint-Helper
│       │   │   │   └── Store.kt            ← Profile, RecentNote, RecentNotesLogic, BETTERESSER_PREFS
│       │   │   ├── data/                   ← Datenzugriffsschicht (Room, DataStore, HTTP, Dateien)
│       │   │   │   ├── ApiClient.kt        ← OpenAI-Netzwerk-Koordinator, BesseresserApiService
│       │   │   │   ├── AppDatabase.kt      ← Room SQLite-Datenbank, Entities, DAOs & TypeConverters
│       │   │   │   ├── BackupStore.kt      ← BackupManager (JSON-Export/Import) + BackupLogic (reine Merge-Logik)
│       │   │   │   ├── ImagePreprocessor.kt← Bildskalierung & Base64-Data-URI-Aufbereitung
│       │   │   │   ├── KeyVault.kt         ← Keystore-Verschlüsselung für API-Keys
│       │   │   │   ├── OpenAiChatClient.kt ← Reiner HTTP-Netzwerktransport & tolerantes JSON-Parsing
│       │   │   │   ├── PhotoStorage.kt     ← Datei-basierte Foto-Ablage (JPEG-Skalierung, Thumbnails)
│       │   │   │   ├── PromptBuilder.kt    ← Dynamische Prompt-Generierung (Analyse, Fazit, Ziele)
│       │   │   │   └── Repositories.kt     ← Repository-Interfaces & Default-Implementierungen (DataStore/Room)
│       │   │   └── ui/                     ← Compose-UI & ViewModels
│       │   │       ├── AmpelUi.kt          ← TrafficLight.color()/label(), ampelColor()/ampelLabel() (Compose-Extensions)
│       │   │       ├── AppStateViewModel.kt← App-weiter Zustand (Settings, Profil, Theme, Sprache) als Flows
│       │   │       ├── CameraScreen.kt     ← CameraX-Live-Preview & Foto-Review
│       │   │       ├── CommonUi.kt         ← Wiederverwendbare UI-Elemente (TopBars, Dialoge, Badges)
│       │   │       ├── ConfigScreen.kt     ← Konfigurations-Screen (Datensicherung & Verlauf löschen)
│       │   │       ├── DayGroupHeader.kt   ← Tagesgruppen-Header, Score-Badges, Ziele-Preview
│       │   │       ├── FazitCard.kt        ← Tages- und Wochenfazit-Karten, Chips & Auto-Fazit-Trigger
│       │   │       ├── HistoryDetailScreen.kt ← Detailansicht einzelner Mahlzeiten, Re-Evaluation
│       │   │       ├── HistoryDetailViewModel.kt ← ViewModel für die Detailansicht (pro entryId)
│       │   │       ├── HistoryListScreen.kt← Verlaufslisten-UI, Swipe-To-Dismiss, HistoryItem
│       │   │       ├── HistoryScreen.kt    ← Haupt-Verlaufsansicht & Navigation
│       │   │       ├── HistoryViewModel.kt ← ViewModel für Verlaufsdaten, Filter & Fazit-Generierung
│       │   │       ├── MainActivity.kt     ← App-Einstiegspunkt, Theme, Root-Navigation, withAppLanguage
│       │   │       ├── MainScreen.kt       ← Hauptbildschirm, CTA-Handling, Auswertungsansicht
│       │   │       ├── MainViewModel.kt    ← ViewModel für Foto-Erfassung, Analyse & Review
│       │   │       ├── ManualEntryDialog.kt← Dialoge & Overlays zur Nacherfassung (mit/ohne Foto)
│       │   │       ├── ProfileScreen.kt    ← Nutzerprofil-Verwaltung
│       │   │       ├── ProfileViewModel.kt ← ViewModel für Profil-Daten & Validierung
│       │   │       ├── SetupScreen.kt      ← Ersteinrichtung, Provider- & Modell-Auswahl
│       │   │       └── SetupViewModel.kt   ← ViewModel für API-Konfiguration & Zielaufteilung
│       │   └── res/
│       │       ├── values/             ← strings.xml (EN Default), themes.xml, colors.xml
│       │       ├── values-de/          ← strings.xml (DE Übersetzung)
│       │       ├── values-night/       ← themes.xml (Dark-Mode)
│       │       └── xml/                ← file_paths.xml, locales_config.xml
│       └── test/
│           └── java/de/gurum/besseresser/
│               ├── ApiClientTest.kt              ← Unit-Tests für ApiClient-Hilfsmethoden & Fehlermodelle
│               ├── DataSerializationTest.kt      ← Unit-Tests für Serialisierung, Enums und Scores
│               ├── DomainLogicAndFingerprintTest.kt ← Unit-Tests für Fingerprints, Tages-/Wochenkeys, Alter & Scores
│               ├── RepositoriesAndFakesTest.kt   ← Unit-Tests für Fake-Repositories & isolierte ViewModel-Logik
│               └── RoomDatabaseAndViewModelTest.kt ← Unit-Tests für Room-Converter, Mappings & ViewModels
├── fastlane/
│   └── metadata/android/            ← Store-Metadaten (fdroidserver-kompatibel)
│       ├── en-US/                   ← Titel, Kurz-/Langbeschreibung, changelogs/, images/phoneScreenshots/
│       └── de-DE/                   ← deutsche Lokalisierung (Beschreibung + Changelogs)
└── metadata/
    └── de.gurum.besseresser.yml     ← F-Droid-Buildmetadata-Draft für das fdroiddata-MR

---

## Build & Testen

```powershell
# Unit-Tests ausführen
.\gradlew.bat testDebugUnitTest

# Debug-APK kompilieren
.\gradlew.bat assembleDebug

# Release-APK kompilieren (signiert, siehe unten)
.\gradlew.bat assembleRelease
```

### Release-Signierung

- Die App wird über eine Gradle `signingConfigs.release`-Konfiguration in `app/build.gradle.kts` signiert,
  die optional eine Credentials-Datei einliest: **`../AndroidKeys/keystore.properties`** (relativ zum Repo-Root,
  also eine Ebene oberhalb des Repos).
- `keystore.properties` folgt dem Muster: `storeFile=<pfad>/AndroidKeys/besseresser-release.jks`,
  `storePassword=<pw>`, `keyAlias=besseresser`, `keyPassword=<pw>`. Keystore und Properties-Datei liegen
  **außerhalb** des Repos und dürfen nie committet, kopiert oder gepusht werden.
- Fehlen die Dateien → bleibt der Release-Build lauffähig, aber **unsigniert**
  (`app-release-unsigned.apk`, nicht installierbar).
- Signatur-Verifikation (mit den Android Build-Tools desselben SDKs, dort liegen `apksigner.bat`/`aapt2.exe`):
  `"apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk` – der erwartete
  Signatur-SHA-256-Fingerprint lautet `175b37e4ef1a54aad66c980f39ebfed9cba67389f28f6dd7a09691bb941b8230`
  (Alias `besseresser`).

### Versionsanhebung & Release-Build

1. `appVersion` und `versionCode` in `app/build.gradle.kts` erhöhen und committen
   (`versionCode = 6 ↔ 1.5.0`, `7 ↔ 1.6.0`, …).
2. Tag `vX.Y.Z` auf den Versionsbump-Commit setzen:
   ```powershell
   git tag vX.Y.Z
   git push origin main
   git push origin vX.Y.Z
   ```
3. `.\gradlew.bat clean testDebugUnitTest assembleRelease` → signierte APK unter
   `app\build\outputs\apk\release\app-release.apk`; Signatur danach immer prüfen (s. o.).
4. GitHub Release anlegen und APK hochladen – **per PowerShell + `Invoke-RestMethod`**:
   ```powershell
   # Token aus dem Windows Credential Manager lesen
   $token = (
       "protocol=https`nhost=github.com`n" |
       git credential fill 2>$null |
       Select-String "^password=(.+)" |
       ForEach-Object { $_.Matches[0].Groups[1].Value }
   )

   # Release anlegen (tag muss bereits gepusht sein)
   $notes = "## What's new in vX.Y.Z`n`n- ..."
   $release = Invoke-RestMethod `
       -Uri "https://api.github.com/repos/meerkatzenwildschein/Besseresser-App/releases" `
       -Method Post `
       -Headers @{ Authorization = "token $token"; "User-Agent" = "Besseresser-Agent" } `
       -ContentType "application/json" `
       -Body (@{ tag_name="vX.Y.Z"; name="vX.Y.Z"; body=$notes; draft=$false; prerelease=$false } | ConvertTo-Json)

   # APK hochladen
   $apk = "app\build\outputs\apk\release\app-release.apk"
   $uploadUrl = $release.upload_url -replace '\{.*\}', ''
   Invoke-RestMethod `
       -Uri "${uploadUrl}?name=besseresser-vX.Y.Z.apk" `
       -Method Post `
       -Headers @{ Authorization = "token $token"; "User-Agent" = "Besseresser-Agent" } `
       -ContentType "application/vnd.android.package-archive" `
       -InFile $apk
   ```


5. **Release-Notes auf GitHub immer auf Englisch verfassen** (internationaler Leserkreis, F-Droid).
   Format: `**What's new in Besseresser vX.Y.Z (versionCode N)**` als Überschrift, darunter
   Stichpunkte mit den Nutzer-Features (Fach-Jargon und interne Refactorings weglassen),
   am Ende optional `Full changelog:`-Vergleichslinks.

### Hinweise zur Reproduzierbarkeit

- `BUILD_TIME` in `app/build.gradle.kts` wird **deterministisch** aus dem Commit-Datum des git-HEAD
  (Unix-Sekunden, UTC) abgeleitet. Nicht durch `LocalDateTime.now()` oder Ähnliches ersetzen,
  sonst sind Builds desselben Commits nicht mehr bitidentisch.
- Die fastlane-Metadaten (Lokalisierungen, Screenshots, Changelogs) liegen unter
  `fastlane/metadata/android/{en-US,de-DE}/`; README und F-Droid nutzen dieselben Screenshots aus
  `fastlane/metadata/android/en-US/images/phoneScreenshots/`.
- Der F-Droid-Buildmetadata-Draft liegt in `metadata/de.gurum.besseresser.yml`.

---

## Fachliches Glossar (Deutsch ↔ Englisch)

Die App verwendet durchgängig **englische Bezeichner im Code** und **deutsche bzw. englische Strings in der UI** (je nach Spracheinstellung). Dieses Glossar ordnet die zentralen fachlichen Begriffe einander zu.

| Deutsch (UI / Domäne) | Englisch (Code / API) | Kontext |
|---|---|---|
| **Ampel** | `TrafficLight` | Bewertungs-Enum `GREEN / YELLOW / RED / UNKNOWN`; UI-Farben via `TrafficLight.color()`, Labels via `TrafficLight.label()` |
| **Grün / Gelb / Rot / Unbekannt** | `GREEN / YELLOW / RED / UNKNOWN` | Werte des `TrafficLight`-Enums |
| **Bewertung** (einer Mahlzeit) | `Evaluation` | Gesamtergebnis einer KI-Analyse: Liste von `GoalResult`, `summary`, `recognizedMeal` |
| **Ziel** | `goal` (String in `GoalResult`) | Ein einzelnes Ernährungsziel des Nutzers, z. B. „Wenig Zucker" |
| **Zielbewertung** | `GoalResult` | Bewertung eines einzelnen Ziels: `goal`, `rating` (TrafficLight), `reason` |
| **Begründung** | `reason` | Kurze KI-Erklärung zur Zielbewertung (`GoalResult.reason`; `@SerialName("begruendung")`) |
| **Erkannt / Erkannte Mahlzeit** | `recognizedMeal` | Was die KI auf dem Foto erkannt hat, inkl. Mengenangabe (`@SerialName("erkannt")`) |
| **Gesamteindruck** | `summary` | Zusammenfassender Satz der KI über die gesamte Mahlzeit |
| **Verlauf / Historie** | `History` | Liste aller gespeicherten Mahlzeiten (`HistoryEntry`); Screen: `HistoryScreen` |
| **Verlaufseintrag** | `HistoryEntry` | Eine einzelne gespeicherte Mahlzeit mit Foto, Bewertung, Notiz und Datum |
| **Tagesfazit** | `DayFazit` / `DailySummary` | KI-Zusammenfassung aller Mahlzeiten eines Tages; enthält `rating`, `text`, `fingerprint` |
| **Wochenfazit** | `WeekFazit` (als `DayFazit` mit `weekKey`) | KI-Zusammenfassung einer ganzen Kalenderwoche |
| **Fingerabdruck / Veraltetscheck** | `fingerprint` / `dayFingerprint()` | Hash aus ID + `recognizedMeal` aller Einträge eines Tages; signalisiert Veralterung eines Fazits |
| **Nacherfassung** | `backdated` / retro capture | Nachträgliches Hinzufügen einer Mahlzeit ohne echte Aufnahme-Uhrzeit |
| **Notiz** | `note` | Nutzer-Anmerkung zu einer Mahlzeit (Freitext, z. B. „nach dem Sport") |
| **Zuletzt verwendete Notizen** | `RecentNotes` | MRU-Speicher für bis zu 5 Notizen + Favoriten (`RecentNote`), inkl. gecachtem KI-Ergebnis |
| **Favorit (Notiz)** | `starred` | Dauerhaft gespeicherte Notiz mit Sternchen (`RecentNote.starred`) |
| **Score** | `score` | Zahlenwert 0–100, berechnet aus den Ampelfarben aller Ziele einer Mahlzeit |
| **Profil** | `Profile` | Optionale Nutzerdaten: Alter, Gewicht, Größe, Geschlecht, Freitext-Anmerkungen |
| **Einstellungen / Setup** | `Settings` | API-URL, API-Key, Modell, Ziele, `retentionWeeks`, `retentionPhotosOnly` |
| **Ziele** | `goals` | Liste der Ernährungsziele des Nutzers (in `Settings.goals`) |
| **Historien-Begrenzung** | `retentionWeeks`, `retentionPhotosOnly` | Vorhaltezeit in Wochen (`0` = unbegrenzt) sowie Option, nur Fotos zu löschen |
| **Datensicherung** | Backup | JSON-Export/Import aller App-Daten inkl. Fotos (Base64) |
| **API-Schlüssel** | `apiKey` | AES-256-GCM-verschlüsselt im Android-Keystore (`KeyVault`) |
| **Modell** | `model` | Name des KI-Modells (Vision-fähig), z. B. `gpt-4o-mini` |
| **Anbieter** | Provider | Auswahl bekannter API-Anbieter im Setup (`PROVIDERS`-Liste) |
| **Mahlzeiten-Beschreibungen** | `mealDescriptions` | Texte der erkannten Mahlzeiten, die in Fazit-Prompts einfließen (ehem. `mealLines`) |
| **Ampelfarbe / -label** | `ampelColor()` / `ampelLabel()` | UI-Hilfsfunktionen in `AmpelUi.kt` |
| **Bewertungs-Dialog** | `RecognizedMealEditDialog` | Dialog zum nachträglichen Korrigieren der erkannten Mahlzeit (ehem. `ErkanntEditDialog`) |
| **Zusammenfassungsblock** | `CollapsibleSummaryBlock` | Aufklappbarer Block mit Gesamteindruck, erkannter Mahlzeit und Nutzernotiz |
| **Konfiguration** | `Config` | Screen für Datensicherung, Verlauf löschen, Theme & Sprache (`ConfigScreen`) |
| **Sprache** | `AppLanguage` | Enum `DE / EN`; Sprachauswahl wird ab API 33 via `LocaleManager` an das OS weitergegeben |
| **Theme / Farbschema** | `AppThemeMode` | Enum `LIGHT / DARK / SYSTEM` |

---

## Besonderheiten & Guidelines für Agenten

1. **Kein `org.json` mehr verwenden:** Alle neuen Datenstrukturen und Konvertierungen müssen über `@Serializable` und `AppJson` abgewickelt werden.
2. **Typsichere Enums bevorzugen:** Ampel-Werte (`TrafficLight`) und Geschlechter (`Gender`) immer als Enum übergeben; UI-Farben über `TrafficLight.color()` bzw. `ampelColor()` beziehen.
3. **Strings zweisprachig pflegen:** Neue UI-Texte, Fehlermeldungen oder Prompt-Bestandteile immer in beiden Ressourcen-Dateien anlegen: `res/values/strings.xml` und `res/values-de/strings.xml`.
4. **Refactoring-Plan beachten:** Geplante Modernisierungen (Coroutines, Room, ViewModels) sind in `REFACTORING.md` priorisiert dokumentiert.
5. **Dependency Injection über Koin:** Neue Abhängigkeiten (Repositories, Services, ViewModels) in `di/AppModule.kt` registrieren und per Konstruktor injizieren – keine manuelle Instanziierung, kein `Context`-Fallback in ViewModels. ViewModels in Compose über `koinViewModel()` beziehen (mit `parametersOf(...)` für Argumente wie `entryId`).
6. **Persistenz nur über Repositories:** Datenzugriff (Room, DataStore, Fotos) ausschließlich über die Repository-Interfaces aus `data/Repositories.kt` (suspend/Flow) – keine `XxxStore`-Objekte mehr. Reine, kontextfreie Logik liegt in `RecentNotesLogic`, `HistoryEntryLogic` und `BackupLogic`. Settings/Profil/Theme/Sprache fließen reaktiv über den `AppStateViewModel` in der MainActivity. UI ruft Datenzugriffe ausschließlich über ViewModels auf (kein `koinInject` von Repositories/Services in Composables).
7. **Feature-Dokumentation pflegen (`docs/FEATURE.md`):** Bei neuen Features oder Anpassungen an bestehenden Funktionen muss immer zwingend auch die zentrale Funktionsdokumentation in `docs/FEATURE.md` angepasst und auf dem aktuellen Stand gehalten werden.
8. **Keine Realnamen bei Git-Commits:** Bei Git-Commits (Autor, Committer, Co-Authored-By oder Commit-Message) darf niemals ein Realname (Klarname) angegeben oder verwendet werden.
