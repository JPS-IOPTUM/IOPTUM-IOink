# IOPTUM Plainleaf v001

Native Android writing companion targeting Android 14 (API 34), including the Google Pixel 5. This is an original interface, not a replica of iA Writer. No proprietary assets are included.

## What is implemented

- Pure black (#000000) writing canvas; white (#FFFFFF) normal text by default. Light mode is available. Focus mode is off by default; enabling it intentionally greys out text outside the current paragraph or sentence.
- Local editing of UTF-8 Markdown and plain-text documents without network or broad storage permissions. The Android folder picker grants access only to the selected folder, and the app retains this grant.
- Native text editor with automatic soft wrapping, word count, Markdown shortcut row, font size and serif/monospace options, optional live bold/italic/heading styling, folder browsing and filename/path search.
- New file creation, approximately one-second debounced autosave, explicit Save, private recovery drafts and export of a draft or previous source as a separate file.
- The source bytes are hashed before a save and again immediately before writing. The last verified source is retained as an app-private backup. The written bytes are read back and checked. If the source changed or a write fails, automatic writes stop until the user reviews the document.
- Uniform LF, CRLF and CR line endings and UTF-8 BOMs are preserved. Non-UTF-8 or mixed-line-ending files are refused, rather than silently converted. Limit: 2 MiB per document; tree-wide filename/path search is capped at 2,500 entries.

This version does not implement wikilink resolution, full Markdown rendering, a content index, encryption at the app level or a sync engine. It uses the phone's existing synchronisation service. Local save status does not mean that Mac synchronisation has completed. A provider may choose an alternative filename on creation.

## Build and install

The repository contains the source code and both a direct Android SDK build and a pinned Gradle 8.7 / Android Gradle Plugin 8.5.2 / Java 17 build. minSdk and targetSdk are 34 (Android 14). There are no third-party app runtime dependencies.

### Option A: Build on your Mac

1. Install Android Studio from https://developer.android.com/studio . Open its SDK Manager and install **Android SDK Platform 34**, **Android SDK Build-Tools 34.0.0**, and (for USB installation) **Android SDK Platform-Tools**. Quit Android Studio if desired.
2. Clone or download the repository. In Terminal, from the project folder, run:

   ```bash
   /bin/bash ./build_on_mac.sh
   ```

   The script checks the SDK, uses Android Studio's embedded Java or JDK 17, runs the codec tests, downloads the pinned Gradle distribution if necessary after SHA-256 verification, builds the debug APK, runs lint, verifies the package signature and prints its checksum and path. Gradle may download build dependencies from Google and Maven Central. It does not touch your iA Writer documents.

3. The signed debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Transfer it to the Pixel using USB, then open the APK in Files. Android may ask you to allow installations from that specific source. Enable it only for this installation and turn it off again afterwards. Alternatively, if USB debugging is already enabled and you approve the Mac's connection, use `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The Mac-local debug signing key is stable as long as you keep it.

### Option B: Build on GitHub

The default GitHub Actions workflow runs the codec tests, compiles Java, packages the Android resources, translates bytecode to DEX, aligns and debug-signs the APK using the preinstalled Android 14 SDK, verifies the signature and publishes the APK and SHA-256 checksum as an Actions artifact. It does not download Gradle dependencies. A full Gradle lint job is available as an optional workflow dispatch input (`run_gradle_lint`).

The [first successful test APK build](https://github.com/JPS-IOPTUM/IOPTUM-PlainLeaf/actions/runs/50544472135) is available under **Artifacts → Plainleaf-v001-debug**. Download and extract the artifact, and verify the APK against `SHA256SUMS.txt` before installing it. Never upload personal writing documents, credentials or signing keys to this repository.

Hosted CI may use your GitHub Actions allowance. The direct SDK test build generates a fresh debug signing key on each run, meaning a later APK might not install over the previous package. Use a stable Mac signing key for ongoing versions. Uninstalling to replace an app would delete its app-private drafts and backups: export or resolve them first.

## iCloud and Mac synchronisation: safe first test

iA Writer uses iCloud on the Mac, while Android has no normal native iCloud Drive folder client. Plainleaf deliberately has no Apple ID or iCloud login. The Mac is the bridge.

1. Back up the existing iA Writer library before any synchronisation changes. Do not move, rename or share the full iCloud app container.
2. Create a **new** test folder in your home folder (outside iCloud Drive), e.g. `~/Plainleaf-Test`. Put a newly created test Markdown file in it. Do not start with existing documents.
3. Add that folder as a Location in iA Writer on the Mac (Go > Add Location, or use the plus button beside Locations).
4. Install Syncthing on the Mac (https://syncthing.net/downloads/), and Syncthing-Fork on Android from the maintained project repository or F-Droid:
   - https://github.com/researchxxl/syncthing-android
   - https://f-droid.org/packages/com.github.catfriend1.syncthingfork/
   The original official Android app was discontinued in 2024.
5. Pair the devices by checking each other's device identifiers. Share only the new test folder with your own phone, not anyone else. On the Pixel select a writable local directory such as `Documents/Plainleaf-Test` as the destination (create the subfolder if needed). Configure send/receive both ways and enable Syncthing file versioning on both endpoints where available. Do not disable encrypted transport, and do not expose the management interface to the public internet. Android battery optimisation may delay background transfers; check Syncthing's sync status.
6. Open Plainleaf and tap **Folder**. Select the exact same local Android directory through Android's system folder picker. Tap the test file to edit it. Verify black background and white normal text.
7. Run the acceptance tests below. Once successful, choose whether to keep selected active documents in the dedicated location or test a small dedicated iCloud Drive subfolder kept downloaded on the Mac. The latter would involve two independent sync engines touching the same files and must be separately tested with backups. Do not add the entire existing iCloud library to Syncthing directly: cloud placeholders, unsynchronised edits, deletions and conflicts can cause loss.

Your existing iCloud documents stay where they are. A dedicated active writing folder will appear alongside iCloud in the Mac iA Writer library; it does not automatically move or replicate the whole historical iCloud library. A true iCloud-to-Android bridge for the existing library has not yet been implemented or certified.

## Acceptance test on the Mac and Pixel before using real documents

- First build: check that the APK installs and opens on Android 14, and run the optional Gradle lint job when Maven Central access is available.
- Theme: black screen and white text; toggle light mode and back; restart and check preference persists.
- Basic: create a .md name, verify actual filename, enter heading, Unicode and Markdown; test shortcuts, focus, file list, and search.
- Storage: close/reopen and check that file bytes match expected text; verify line endings. Force-stop/reopen with a pending draft and check recovery. Do not assume a draft survives uninstalling.
- Sync: edit on Pixel, wait until Mac and phone report Up to Date, open in iA Writer. Then edit on Mac, wait for completion, reopen on Pixel and compare. Test airplane mode and later reconnect.
- Conflict: open the test file on the Pixel; separately edit on Mac and allow that version to arrive on the phone (confirm in Syncthing or Files). Edit in Plainleaf and press Save. It should stop writing and preserve the draft. Save draft as new file; verify that both originals are available. Repeat with simultaneous offline edits to see Syncthing's conflict/versioning behaviour.
- Newline: test UTF-8 LF, CRLF, CR, BOM and Unicode. Mixed-line-ending and invalid UTF-8 inputs must refuse editing.
- Permissions: revoking a folder grant and reselecting it should not grant wider storage or network access.

## Limits and validation record

Fourteen platform-independent codec checks and a Java syntax parse passed during initial development. GitHub Actions run 50544472135 completed successfully: actual Java compilation, Android resource packaging, DEX generation, APK alignment and APK Signature Scheme v3 verification passed. Full Gradle lint remains outstanding because Maven Central returned HTTP 429 during dependency resolution. A physical Android test and a two-device synchronisation test are required before editing important documents.

SAF writes lack an atomic compare-and-swap. A competing sync process can still change a file in the gap between the final hash check and the write; interruption during provider writes can truncate an original. Private backups, read-back checking and sync versioning reduce but do not eliminate this risk. Private drafts and backup files are not independently encrypted by Plainleaf and should be protected by Android device security; they are excluded from app backup and removed if the app is uninstalled. Save/export important drafts before that.

Reference: https://developer.android.com/training/data-storage/shared/documents-files
Reference: https://ia.net/writer/support/library/cloud-storage/cloud-storage-mac
