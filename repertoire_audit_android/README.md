# Repertoire Audit Tool - Android APK

A native Android application that audits your music repertoire by importing CSV exports from PRO (BMI/ASCAP), MLC, and distributors to flag gaps in your catalog data. **No scraping needed.**

## 📱 Features

- **Import CSV files** directly from your device
- **Local SQLite database** - all data stays on your device
- **Automated audit checks** for:
  - Writer/publisher shares ≠ 100%
  - Missing publishers or writers
  - Missing ISRCs
  - Works in PRO but not in MLC
  - Unclaimed royalties (orphan money)
- **Priority-based reporting** (Critical, High, Medium, Action)
- **Export reports** as shareable text files

## 🏗️ Project Structure

```
repertoire_audit_android/
├── app/
│   ├── src/main/
│   │   ├── java/com/repertoireaudit/app/
│   │   │   ├── MainActivity.kt              # Main UI controller
│   │   │   ├── data/
│   │   │   │   ├── Work.kt                  # Room entity
│   │   │   │   ├── Writer.kt                # Room entity
│   │   │   │   ├── Publisher.kt             # Room entity
│   │   │   │   ├── Recording.kt             # Room entity
│   │   │   │   ├── MlcUnmatched.kt          # Room entity
│   │   │   │   ├── Daos.kt                  # Room DAOs
│   │   │   │   └── AppDatabase.kt           # Room database
│   │   │   ├── repository/
│   │   │   │   ├── CsvImporter.kt           # CSV import logic
│   │   │   │   └── AuditRunner.kt           # Audit execution & report generation
│   │   │   └── util/
│   │   │       └── DataNormalizer.kt        # Title/name normalization
│   │   ├── res/
│   │   │   ├── layout/activity_main.xml     # Main UI layout
│   │   │   ├── values/                      # Strings, colors, themes
│   │   │   └── xml/file_paths.xml           # FileProvider config
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── build.gradle.kts
└── settings.gradle.kts
```

## 🔧 Build Requirements

- **Android Studio**: Hedgehog (2023.1.1) or newer
- **Min SDK**: 26 (Android 8.0)
- **Target SDK**: 34 (Android 14)
- **Kotlin**: 1.9.20
- **Gradle**: 8.2

## 🚀 Building the APK

### Option 1: Using Android Studio

1. Open the project in Android Studio
2. Go to `Build > Build Bundle(s) / APK(s) > Build APK(s)`
3. Find the APK at: `app/build/outputs/apk/debug/app-debug.apk`

### Option 2: Using Command Line

```bash
cd repertoire_audit_android

# Make gradlew executable (Linux/Mac)
chmod +x gradlew

# Build debug APK
./gradlew assembleDebug

# Build release APK (requires signing config)
./gradlew assembleRelease
```

Output locations:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release-unsigned.apk`

## 📦 Dependencies

- **Room** (2.6.1) - Local SQLite database
- **Material Design** (1.11.0) - UI components
- **OpenCSV** (5.9) - CSV parsing
- **Kotlin Coroutines** (1.7.3) - Async operations
- **AndroidX Core** (1.12.0) - Core utilities

## 📖 Usage

### First Run

1. Install the APK on your Android device
2. Launch "Repertoire Audit"
3. Import your CSV exports:
   - **PRO Export**: From BMI/ASCAP portal
   - **MLC Export**: From The Mechanical Licensing Collective
   - **Distributor Export**: From DistroKid, TuneCore, etc.

### Running an Audit

1. After importing data, tap **"Run Audit"**
2. Review the summary counts (Critical, High, Medium, Action)
3. Read the detailed report in the preview pane
4. Tap **"Export Report"** to share/save the full report

### Weekly Routine

1. Export fresh CSVs from your PRO, MLC, and distributor
2. Import them into the app (overwrites existing data)
3. Run the audit
4. Fix flagged issues in your respective portals
5. Re-import and re-run until zero critical issues

## 📊 CSV Format

### PRO Export Columns
| Column | Description |
|--------|-------------|
| Work ID | Your PRO's work identifier |
| Title | Song title |
| ISWC | International Standard Musical Work Code |
| Writer Name | Writer's full name |
| Writer IPI | Writer's IPI number |
| Writer PRO | Writer's PRO affiliation |
| Writer Share | Writer's percentage share |
| Publisher Name | Publisher's name |
| Publisher IPI | Publisher's IPI number |
| Publisher PRO | Publisher's PRO affiliation |
| Publisher Share | Publisher's percentage share |
| ISRC | International Standard Recording Code |
| Artist | Recording artist name |
| Release Date | Release date |

### MLC Export Columns
| Column | Description |
|--------|-------------|
| Work ID | MLC work identifier |
| Title | Song title |
| ISWC | ISWC code |
| Writers | Semicolon-separated list of writers |
| Publishers | Semicolon-separated list of publishers |

### Distributor Export Columns
| Column | Description |
|--------|-------------|
| Release ID | Distributor's release identifier |
| Title | Song title |
| Artist | Artist name |
| ISRC | ISRC code |
| Release Date | Release date |

### MLC Unmatched Columns (Optional)
| Column | Description |
|--------|-------------|
| Title | Song title |
| Artist | Artist name |
| ISRC | ISRC code |
| Amount | Unclaimed amount |

## 🔒 Privacy & Security

- **All data is stored locally** on your device
- **No internet connection required** after installation
- **No data is sent to external servers**
- Uses scoped storage for Android 10+ compatibility

## 🐛 Troubleshooting

### Import fails with "No records imported"
- Check that your CSV column headers match the expected format
- Ensure the file is UTF-8 encoded
- Try exporting again from your source portal

### App crashes on startup
- Clear app data in Android settings
- Uninstall and reinstall the app
- Ensure your device meets minimum SDK requirements (Android 8.0+)

### Can't export report
- Grant storage permission if prompted
- On Android 11+, use the share intent to save to cloud storage

## 📝 License

MIT License - Use freely for your music business.

---

**Bottom line:** Don't chase the whole internet. Build a system that knows your catalog, checks official registries, and flags gaps before money gets stuck. That's how you turn songs into assets instead of loose files floating around.
