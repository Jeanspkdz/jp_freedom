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
