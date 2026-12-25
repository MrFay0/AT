# Asfi Telecom Admin (Android 4.1.2+)

Native Kotlin Android admin application rewritten from the Asfi Telecom web admin dashboard, engineered to run on **Android 4.1.2 (API 16)** through modern Android releases.

## Compatibility Architecture
- **`minSdk = 16` (Android 4.1.2 Jelly Bean)**, `compileSdk = 36`, `targetSdk = 36`.
- Built with **pure Kotlin + classic Android Views** (`android.app.Activity`, `SQLiteOpenHelper`, `HttpURLConnection`, `org.json`, `Canvas`) and **zero external runtime dependencies** (`android.useAndroidX=false`), avoiding Jetpack Compose, modern AndroidX, and Firebase Android SDKs that require API 21–23+.
- Bundled local fonts (`Plus Jakarta Sans`, `Public Sans`, `JetBrains Mono`, `Hind Siliguri`) loaded safely via `Typeface.createFromAsset` for crisp English and Bengali rendering on older OS versions.
- Includes `Tls12SocketFactory` to enable TLSv1.2 / TLSv1.1 on Android 4.1–5.0 `HttpsURLConnection` connections.

## Included Admin Modules
All 10 owner/admin workflows from the web dashboard are preserved:
1. **Overview & Ledger**: Date filters, KPI cards, payment method breakdown, toggleable Private Profit vault, 7-day Canvas cashflow chart, low-stock / orders / repairs alerts, CSV share export, and recent ledger.
2. **Sales POS**: Counter POS & manual entry modes, SKU/name search, cart quantity controls, Full/Partial/Due checkout, Cash/bKash/Nagad selection, stock decrement, profit logging, and WhatsApp receipt sharing.
3. **Dues (Baki) Ledger**: Total due KPI, search, status filter, add due entry, collect payments (logs `due_collection` transaction), and WhatsApp due reminders.
4. **Expenses**: Track and manage shop operational expenses.
5. **Flexiload**: Record mobile recharge transactions and balances.
6. **Cash Closing**: Daily cash reconciliation with live variance calculation and immutable closing history.
7. **Orders, Repairs & Catalog**: Manage customer orders, repair tickets (with warranty presets `0, 7, 15, 30, 90` days), products CRUD, and repair services CRUD.
8. **Restock & Barcodes**: Restock intake, live Price Cipher encoder/decoder (matching the web dashboard), pure-Kotlin Code 128B sticker bitmap preview & save, and batch history.
9. **Offers & Deals**: Manage promotional deals, banners, and coupons.
10. **Staff Access**: Manage staff access entries and roles.

Supports full **English / বাংলা** bilingual switching and works **offline-first** with local SQLite persistence (`AsfiDbHelper`) plus a `sync_queue` outbox.

## Optional Cloud Sync (Firestore REST API v1)
Because modern Google Sign-In / Credential Manager SDKs cannot run on Android 4.1.2, the app uses an optional HTTPS **Firestore REST API v1** client (`FirestoreRestClient`) targeting project `mystical-yardage-7drm3` and database `ai-studio-asfitelecom-6f95f62e-ff22-442d-a178-60876cb3e496`.
- Open the **Cloud Sync** button in the top bar to sign in using Email/Password or paste a Firebase ID / Refresh Token, then pull or push pending changes.
- **Note for legacy devices**: Original un-updated Android 4.1.2 devices may lack modern Root CA certificates required by Google HTTPS endpoints. Offline SQLite mode always remains fully functional even without cloud connectivity.

## Build
```bash
./gradlew :app:assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
