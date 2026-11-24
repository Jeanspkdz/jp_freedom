# Android app notes

## Mock preview data

Mock data is available in debug builds only. In PowerShell, enable it before
building with:

```powershell
$env:TALLY_USE_MOCK_DATA = 'true'
./gradlew.bat assembleDebug
```

Disable it by setting the variable to `false` or removing it, then rebuild the
debug APK. Release builds always set `USE_MOCK_DATA` to `false`. Mock writes stay
in memory, and the app shows a **Mock data** badge while preview data is active.

To remove mock preview support, delete `src/main/java/com/jp/freedom/data/mocks/MockFocusData.kt`
and `src/main/java/com/jp/freedom/ui/MockDataBadge.kt`, then remove the
`TALLY_USE_MOCK_DATA` BuildConfig setup and the mock-mode branches in the
repository, sync service, activity, and app UI.

## Cosmic onboarding

The five-step onboarding lives in `onboarding/`: welcome, daily target, focus areas,
review reminder, and a configuration summary. Settings > Rerun onboarding opens
it again with the saved configuration. The daily target keeps the existing default,
accepts 30-1440 minutes in 30-minute increments, and uses the existing focus-area
policy (up to two trimmed, case-insensitively unique names).

Configuration is saved through `FocusRepository` and `DailyReviewReminder` before
the existing `onboarding/complete` preference is committed. Draft values and the
current step survive activity recreation. Completion opens Home or the existing
session preparation screen; it never starts a timer. Notification permission is
requested only through the reminder screen's explicit action.

The scenes reuse the cached galaxy renderer and procedurally shaded planet
textures. Animation is scoped to the scene, pauses outside the resumed lifecycle,
uses fewer particles on low-memory devices, and respects Android's Remove animations
setting. Pointer observation does not consume scroll gestures.

Run `connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.jp.freedom.onboarding.CosmicOnboardingTest`
for validation, back navigation, native time selection, final destinations, and
persistence. These tests restore the settings and categories they change and write
five screen captures to the target app's external files directory.

Daily targets above twelve hours fill a second perpendicular twelve-hour orbit.
Onboarding actions remain anchored below the scrollable content, above system/IME insets.
