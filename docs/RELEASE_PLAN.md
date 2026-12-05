# Release Plan — RateBook v1

## Build & CI Pipeline
- **CI Workflow:** `.github/workflows/android-ci.yml`
- **Triggers:** Every push to `main` and every pull request.
- **Pipeline Steps:**
  1. Checkout repository
  2. Set up JDK 17 & Gradle cache
  3. Run `./gradlew testDebugUnitTest` (all domain, search, sorting, invalidation, and CSV tests)
  4. Run `./gradlew assembleDebug`
  5. Upload `app/build/outputs/apk/debug/app-debug.apk` as a downloadable GitHub Actions artifact (`ratebook-debug-apk`)

## 1-Week Counter Pilot Checklist (Owner Validation)
1. Download `app-debug.apk` from GitHub Actions and install on an Android phone (enable "Install from unknown sources" if prompted).
2. Optionally load the 20-item demo dataset in **Settings -> Data Management** to practice all 5 screens, then clear demo data before entering real records.
3. Add ~30 frequently negotiated real products (dals, rice, oils, sugar, packaged goods) with 2–3 historical purchases each.
4. Run the 6 pilot tests at the counter:
   - Search by alias/brand without remembering supplier (<5 seconds).
   - Verify latest cost + date + unit card.
   - Open multi-supplier purchase history.
   - Enter a backdated invoice and verify the true latest purchase stays on top.
   - Record a repeat purchase at the same price and verify history is preserved.
   - Export CSV backup and verify backup date updates.

## Future Signing (Post-Pilot)
Release keystore signing and Play Store / direct APK distribution will be configured after successful 1-week counter validation.
