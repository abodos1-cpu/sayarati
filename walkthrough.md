# Security Summary

We audited the full **Sayarati (سيارتي)** Android codebase, cloud database rules, local storage layer, QR pairing flow, search query builders, and external app intents, and fixed all verified security and reliability risks:

1. **Blocked unauthorized convoy member removal in cloud rules** — Previously, any signed-in member of a convoy room could overwrite the room's `memberUids` list and remove other members. Updated `firestore.rules` so non-creator members can only add or remove their own user ID (`toSet().difference(...).hasOnly([request.auth.uid])`), verified with an automated emulator test.
2. **Secured the new Cloud Community Place Ratings collection** — Added `/place_reviews/{reviewId}` with deterministic per-user document IDs (`<placeKey>_<uid>`), strict rating bounds (`1..5`), comment length limits (`<= 140` chars), immutable ownership/coordinate fields, and owner-only create/update/delete permissions, verified end-to-end against the Firestore emulator.
3. **Prevented QR pairing telemetry hijacking and path traversal** — Previously, scanning an untrusted QR pairing payload allowed an arbitrary `db` URL or malformed `id` to redirect vehicle GPS uploads to an external host or traverse REST paths. Added strict HTTPS + Firebase Realtime Database host allowlisting (`*.firebaseio.com` / `*.firebasedatabase.app`, no credentials in URL) in `CloudClient.validateFirebaseRtdbBase`, strict `carId` character validation (`^[a-zA-Z0-9_-]{1,64}$`), and sanitized re-serialization in `SayaratiViewModel.applyPairJson`.
4. **Sanitized Overpass map search queries against regex injection** — User search terms passed into `searchOverpassByNameNear` are now allowlisted to Unicode letters, numbers, spaces, and hyphens (capped at 48 characters) before building Overpass QL filters.
5. **Prevented dialer USSD/DTMF injection from untrusted map phone numbers** — Venue phone numbers returned by OpenStreetMap are now validated via `sanitizeDialPhone` (rejecting `*`, `#`, `;` and non-digit payloads, enforcing 6–18 digits with optional leading `+`) before launching `Intent.ACTION_DIAL`.
6. **Disabled Android ADB/cloud backup extraction & confined local file writes** — Set `android:allowBackup="false"` in `AndroidManifest.xml` so pairing tokens, custom API keys, and GPS history cannot be extracted via device backups, and added canonical path confinement in `FileStore.file()` so filenames cannot escape the app's private storage directory.
7. **Verified authentication and database isolation** — Confirmed zero hardcoded API keys, zero anonymous/password auth calls, zero WebViews, and consistent named-database Firestore access across `app/src/main/`.

## PoC Verification

- **Firestore Rules Emulator Suite (`FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`)**:
  - Result: **9 / 9 tests passed, 0 failed**.
  - Verified Test 8: A non-creator convoy member (`bob`) attempting to remove `alice` from `/convoys/{code}.memberUids` is rejected with `PERMISSION_DENIED`.
  - Verified Test 9: Unauthenticated reads/writes to `/place_reviews/{reviewId}` are denied; signed-in drivers can create, update, and delete only their own deterministic review ID; cross-user edits/deletes, spoofed IDs, out-of-range ratings (`6`), and future timestamps are all rejected with `PERMISSION_DENIED`.
- **Static Auth & Database Parity Audit**:
  - Ran pattern audit across `app/src/main/` confirming zero matches for prohibited auth methods or default-database calls (`CLEAN_ZERO_MATCHES`).
- **Full Android Compilation (`compile_applet`)**:
  - Result: **Build succeeded** with all security fixes, GPS/speed-limit upgrades, and search features compiled cleanly.
