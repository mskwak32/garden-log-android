# AGENTS.md

Plant management and growth diary Android app. Compose + Navigation 3 + MVI, multi-module Clean Architecture.

## Build

```bash
./gradlew assembleDebug            # build
./gradlew test                     # all unit tests
./gradlew :data:testDebugUnitTest  # one module (Robolectric tests live in data)
```

## Modules

```
app/              Application, MainActivity, DI (UseCaseModule, alarm RepositoryModule), alarms, age signals
domain/           Models, repository interfaces, UseCases (pure Kotlin, no Hilt annotations)
data/             Repository impls, Entity↔Domain mappers (data/mapper), backup/ (PendingRestoreApplier)
feature/plant/    Plant and Diary tab screens
feature/setting/  Setting tab screens
core/database/    Room DB, DAOs, migrations, DatabaseFileSource
core/datastore/   Preferences DataStore (sort orders, diary period unit, is_child_user)
core/file/        Picture files, backup zip (BackupArchiveDataSource)
core/pdf/         Diary PDF export (MediaStore Downloads)
core/remote/      Retrofit (remote app config)
core/analytics/   Firebase Analytics (GardenEvent → FirebaseAnalyticsLogger)
core/common_ui/   BaseViewModel, theme, icons, shared components, utils
```

Flow: `Screen → ViewModel → UseCase → Repository (domain interface) → RepositoryImpl → DAO / DataSource`

## Architecture rules

- ViewModel: extend `BaseViewModel<State, Event, Effect>` (`setState`, `setEffect`, `handleEvents`).
- DI (Hilt): UseCases are `@Provides` in `app/di/UseCaseModule.kt`; repositories are `@Binds` in `data/di/RepositoryModule.kt`; impls are `internal`.
- Navigation 3: `data object FooNavKey : NavKey` or `data class FooNavKey(val id: Int) : NavKey`. Register in the feature's `*NavGraph.kt`.
- ViewModel that needs a NavKey: `@HiltViewModel(assistedFactory = Factory::class)` + `@AssistedInject constructor(@Assisted navKey: FooNavKey)`. Never `SavedStateHandle`.
  ```kotlin
  entry<FooNavKey> { key ->
      val viewModel = hiltViewModel<FooViewModel, FooViewModel.Factory>(creationCallback = { it.create(key) })
      FooScreen(viewModel = viewModel, navigate = { ... })
  }
  ```
  Without a NavKey: `hiltViewModel<FooViewModel>()`. Import from `androidx.hilt.lifecycle.viewmodel.compose`.
- Screens take only the ViewModel and navigation callbacks, never the NavKey.

## Screens

- Plant tab: PlantList → PlantDetail → PlantEdit / DiaryEdit / DiaryMore / DiaryExport
- Diary tab: DiaryList → DiaryDetail → DiaryEdit (DiaryDetail is shared by both tabs)
- Setting tab: Setting → ExportedDiaryList / Backup / PrivacyPolicy

## Conventions

- Strings: never hardcode. Each module has its own `strings.xml` in ko (default), `values-en`, `values-ja`. Add every new key in all three.
- `private fun TopBar(...)` per screen; dialogs in one `*Dialog.kt` per screen.
- Previews use `GardenLogTheme`. UI models go in `feature/.../model/*UiModel.kt`.
- Comments: short Korean, only for non-obvious logic (alarm branches, ordering, complex Flows).
- Versions live only in `gradle/libs.versions.toml`.

## Database

`garden.db`, Room v10 (`DATABASE_VERSION` in `GardenDatabase.kt`). Schema changes need a migration in `core/database/migration/`, registered in `GardenDatabase.build()`. Schema export is on.
`PictureEntity.path` stores absolute paths (older rows may be `file://`). Compare pictures by file name.

## Alarms

- Exact alarms (`setAlarmClock`) need `SCHEDULE_EXACT_ALARM`. If it is missing, registration is silently skipped. Android 14+ denies it by default on fresh installs.
- Re-registration: `ResetAllAlarmsUseCase` via `AlarmSyncer`.
  - Runs on app start if this install isn't synced yet.
  - `BootReceiver` runs it on boot, on package replaced, and when exact-alarm permission is granted.
- Re-registering is idempotent: request codes are the plant or task id, and past times roll forward.

## Backup / restore

- Backup zip: `garden.db` + `plantPicture/*` + `manifest.json` (written last; a missing manifest means a truncated file). DataStore is not included.
- Restore has two phases:
  1. `BackupRepositoryImpl` extracts and validates into `noBackupFilesDir/restore_staging`, then writes `restore_pending`.
  2. `PendingRestoreApplier` swaps the files in `AppApplication.onCreate()` before `super.onCreate()`, before the DB is opened.
  - Never replace DB files while Room is open.
- `noBackupFilesDir` holds per-install markers (`alarm_synced`, `exact_alarm_prompted`). OS backup and device transfer never copy this folder.
- Cloud auto backup is off. Device-to-device transfer keeps the DB and pictures and skips DataStore (`res/xml/data_extraction_rules.xml`, `backup_rules.xml`).

## Release (Google Play)

`publishReleaseBundle` (Gradle Play Publisher) creates a **completed production release**. Play reviews it, then rolls it out to all users. There is no draft step.

```bash
./gradlew bundleRelease          # signed .aab only (keys in local.properties)
./gradlew publishReleaseBundle   # build + release to production
```

- Release notes: edit only `docs/release_note.xml`. `syncPlayReleaseNotes` generates `app/src/main/play/release-notes/` (gitignored).
- Never commit `keystore/play-service-account.json`.
- **Never run `publish*` / `promote*` tasks on your own.** Run them only when the user's latest message explicitly asks for a release. Other work, verification, and earlier approvals don't count.
