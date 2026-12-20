# IOink v003

**IOink by IOPTUM** (formerly PlainLeaf) is a small, local-first Markdown and plain-text editor. Version 0.3.0 establishes the distinct Android application ID `uk.co.ioptum.ioink` so IOink can be installed alongside an existing PlainLeaf v001 installation (or IOink v002). Java namespace and editor implementation remain unchanged. No library files or Syncthing settings are changed. Older APKs remain historical test releases.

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

The current debug build is uploaded under **Artifacts → IOink-v003-debug** in [Actions](https://github.com/JPS-IOPTUM/IOPTUM-IOink/actions), with APK `IOPTUM_IOink_v003_debug.apk`. The [first successful historical PlainLeaf v001 test build](https://github.com/JPS-IOPTUM/IOPTUM-IOink/actions/runs/50544472135) remains available in its original workflow history (artifact expiry may apply). Download and extract the artifact, and verify the APK against `SHA256SUMS.txt` before installing it. Never upload personal writing documents, credentials or signing keys to this repository.

Hosted CI may use your GitHub Actions allowance. The direct SDK CI build generates a fresh debug signing key on each run; subsequent CI APKs with the same application ID may not be installable as upgrades. Production releases require a stable privately held signing key. Never uninstall a working installation merely to rename it: uninstalling deletes its app-private drafts, backups, retained folder grants and preferences. Never delete the shared folder.

## Upgrade from an existing PlainLeaf installation without disconnecting the library

IOink v003 has a different application ID from PlainLeaf v001 and the short-lived IOink v002 branding build. Android therefore treats it as a separate app and permits side-by-side installation even though the debug signing keys differ.

1. In the existing PlainLeaf app, finish editing and save. Preserve any unfinished drafts or previous copies that matter using the editor menu. Leave the old app installed and close its editor.
2. Install the verified IOink v003 APK on the Pixel. Do not remove PlainLeaf or Syncthing-Fork, clear their data, change a Syncthing folder ID/path, or move the shared library.
3. Open IOink and tap **Folder** or **Choose a folder**. Navigate to **Pixel 5 → Documents → iA-Writer-Library** (or the actual existing synchronised Android directory, if different). Tap **Use this folder → Allow**. This is one new grant for IOink, rather than a new synchronisation configuration. Android does not transfer a different app's private preferences or folder grants.
4. Open a disposable test file in IOink, verify it opens and saves, then verify the change in iA Writer on the Mac. Do not edit the same document in both Android editors or on multiple devices simultaneously.
5. Keep PlainLeaf installed as a fallback until IOink is verified and all private drafts/backups you wish to preserve have been exported. Reapply font/theme preferences in IOink if desired. The already synced documents remain on the same shared Android directory; IOink does not make a new copy or replace the Syncthing connection.

## Setup guide: Mac, Pixel and optional iPad

IOink edits ordinary local text files. Syncthing (Mac) and Syncthing-Fork (Android) perform the wireless file transfer; IOink does not connect to iCloud, require an Apple ID or perform network synchronisation itself.

- For Mac and Android alone, a dedicated local folder outside iCloud is the recommended and simplest arrangement.
- If iA Writer must also stay synchronised with an iPad or other Apple device, the Mac can act as a bridge between its local iCloud Drive files and the Pixel. This uses two independent synchronisation engines and is an optional, higher-risk arrangement, not a certified iCloud integration. Keep the library downloaded, retain independent backups and test using disposable documents first.

Do not share the whole iCloud Drive or the iA Writer app container parent. Share only a folder you explicitly intend to make available on your own Pixel. Avoid editing the same document simultaneously on different devices. A local save is not proof that both sync services have finished. File versioning is not a substitute for independent backups.

### 1. Pair Syncthing on the Mac and Pixel

1. Install [Syncthing on the Mac](https://syncthing.net/downloads/) and [Syncthing-Fork on Android](https://github.com/researchxxl/syncthing-android) (also available via [F-Droid](https://f-droid.org/packages/com.github.catfriend1.syncthingfork/)). The original official Android app was discontinued in 2024.
2. On the Mac, open [http://127.0.0.1:8384](http://127.0.0.1:8384) in a browser. Syncthing may run in the background without displaying a normal Mac application window. All references to Mac Syncthing buttons below refer to this browser page.
3. On the Pixel, open Syncthing-Fork. Open its top-left menu (☰) and select **Web GUI**. This is the Syncthing control page inside the Android app. If it does not load, return to the main app and ensure Syncthing is running; reopen it if necessary.
4. In each Web GUI, use the device identification link or **Actions → Show ID** (the gear menu within the page), then use **Add Remote Device** to add the other device. Confirm the exact full device IDs and choose recognisable names. Do not share with unknown devices.
5. Keep Syncthing running on both devices. Wi-Fi is sufficient; no cable or Bluetooth pairing is required. If Android battery optimisation interrupts synchronisation, review battery restrictions for Syncthing-Fork. Keep the GUI bound to the local interface, enable GUI authentication as appropriate, and never expose it to the public internet.

### 2. Test a disposable local folder first

On the Mac, create a new local test folder outside iCloud, for example:

```bash
/bin/bash -c 'p="$HOME/IOink-Test"; mkdir "$p" && printf "# Synchronisation test\n" > "$p/Sync-Test.md"'
```

This command fails without overwriting anything if the folder already exists.

1. In the Mac Syncthing Web GUI, click **Add Folder**. Set the label to `IOink-Test` and the path to the actual full path of that test folder. Use **Send & Receive**.
2. In the **Sharing** tab, tick the Pixel. In **File Versioning**, select **Simple File Versioning**, retain (for example) 10 old versions, and save.
3. On the Pixel, open Syncthing-Fork → ☰ → **Web GUI**. Look for a yellow **New Folder** invitation for that label, then tap **Add**. The Mac marking its folder as **Up to Date** does not prove that the Pixel has accepted the share. If the Mac's Sharing tab says that the remote device has not accepted sharing, accept it on the Pixel.
4. Use the Pixel folder path `/storage/emulated/0/Documents/IOink-Test`. Keep the offered folder ID unchanged. Save and wait for both devices to report **Up to Date**. Confirm the test file is present on Android.
5. In iA Writer on the Mac, use **Go → Add Location…** in the Mac menu bar and choose the local test folder (in the folder chooser, ⌘⇧G can take you directly to its path). The added location will appear alongside, not replace, iCloud.
6. Open and edit the test document in IOink as described below, then verify the text on the Mac. Edit it in iA Writer, save, wait for sync, and reopen it on the Pixel to confirm the reverse direction.

### 3. Connect the folder in IOink (one-time permission)

1. Open IOink, and tap **Back** if an editor is open. On the black document browser, tap **Folder**. This launches Android's system folder picker.
2. Navigate to **Pixel 5 → Documents → IOink-Test**, or whichever exact local directory you configured in Syncthing-Fork. Do not attempt to grant the entire device root.
3. While inside the desired directory, tap **Use this folder**, then **Allow**. This grants read/write access to the selected tree. It does not upload any files.
4. IOink returns to its own black document browser, labelled **IOink**, with a search field and document list. Browse folders and open documents **from this screen**. The Android system picker is not IOink's editor; opening or previewing individual files in that picker does not grant editing access.
5. In the document browser, use **Up** to navigate one folder level up, **Refresh** to reload the list and **New** for a document in that directory. Inside a document, use **Back** to return to the browser, **Save** to save explicitly, or **⋮** for font, text size, theme, Markdown styling, focus and recovery options. The editor normally autosaves after typing.
6. **Folder** is for selecting or changing the library, not for opening each document. IOink persists its folder grant across app restarts. A new grant may be required if the selected folder changes or Android revokes access.

### 4. Optional: keep the live iCloud library and test the Mac bridge

Only do this if you also want iCloud synchronisation to another Apple device. Prefer a dedicated active writing subfolder if that meets your needs.

1. Identify the actual live library using a recent iA Writer document, rather than a similarly named backup found in Finder. The usual iA Writer iCloud location on a Mac is `~/Library/Mobile Documents/27N4MQEA55~pro~writer/Documents` (verify this on your own installation).
2. In Finder, click **iCloud Drive** in the sidebar. Right-click the **iA Writer** folder itself and select **Keep Downloaded** if available; wait until all contents are downloaded. Do not proceed if you cannot ensure that the files stay locally available.
3. Make and verify a dated independent backup outside iCloud and outside any shared folder. Close active documents while copying them. For the usual path above, the following command creates a new unique backup directory in your home folder without changing or deleting the library. It checks file contents using `diff -qr`; it is not a complete metadata or cloud-side integrity audit.

```bash
/bin/bash -c '
src="$HOME/Library/Mobile Documents/27N4MQEA55~pro~writer/Documents"
[ -d "$src" ] || { echo "Source not found"; exit 1; }
backup=$(mktemp -d "$HOME/iA-Writer-Backup-$(date +%Y%m%d-%H%M%S).XXXXXX") || exit 1
if ditto "$src" "$backup/Documents" && diff -qr "$src" "$backup/Documents"; then
    echo "Backup: $backup/Documents"
    du -sh "$backup/Documents"
    echo "BACKUP: PASS"
else
    echo "BACKUP: FAIL"
    exit 1
fi
'
```

4. Create a disposable subfolder inside the actual iCloud library (e.g. `IOink-iCloud-Test`) with a newly created `Test.md`. Share just that subfolder using the Mac Web GUI, **Send & Receive**, and simple versioning. Accept the invitation on the Pixel and set its location to `/storage/emulated/0/Documents/IOink-iCloud-Test`. Set IOink's **Folder** to that Android folder and allow access.
5. Edit the test file on the Pixel, save, wait for sync, and confirm the change in iA Writer's iCloud location on the Mac. Edit it back on the Mac and confirm the Pixel receives it. If an iPad is part of the arrangement, open the test file in iA Writer there, confirm the Pixel change reaches it, then edit on the iPad and confirm it reaches the Pixel through the Mac. The Mac must be running and connected when bridging changes. Do not claim a three-device test before this round trip passes.

### 5. Optional expansion to the full iA Writer Documents folder

This carries increased risk because iCloud and Syncthing can both change the same files. Keeping files downloaded and using versioning reduces but does not eliminate risk from conflicts, placeholders, overwrites or propagated deletions. A separate local shared library remains the recommended default. Expand only with an independent verified backup, an accepted risk decision and a successful disposable test. Prefer to complete the Apple-device round trip before relying on the arrangement.

1. Remove the temporary iCloud-subfolder share from Syncthing on **both devices** using **Edit → Remove**. This removes the share configuration, not the existing local documents. Do not leave overlapping Syncthing shares for a parent and its child. Do not manually delete any documents to clear a share.
2. On the Mac, **Add Folder** with label `iA Writer Library` and the exact absolute path of the verified iA Writer `Documents` directory (not the whole container or iCloud Drive). Choose **Send & Receive**; tick the Pixel in **Sharing**. Enable **Simple File Versioning**, keep 10 versions and use an absolute **Versions Path** outside iCloud and outside the shared library, on the same filesystem (for example a dedicated `iA-Writer-Syncthing-Versions` folder under your home directory). Keep independent backups too; Syncthing versioning only archives incoming replacements/deletions, not every local edit.
3. On the Pixel, accept the new invitation through Syncthing-Fork's **Web GUI**. Choose a new, separate local directory such as `/storage/emulated/0/Documents/iA-Writer-Library`. Keep the offered folder ID unchanged. Enable file versioning on the Pixel as well where practical, preferably in a separate non-shared directory. Wait for sync.
4. Inspect **Global State**, **Local State**, and any **Out of Sync Items** in the Pixel Web GUI. Counts should agree and both endpoints should be up to date before claiming the complete library has synchronised. Check remaining errors rather than overriding or deleting files. Certain names allowed on Mac may not be usable on Android shared storage; characters such as `*`, `?` and others can cause failures. Confirm the actual error and review potential broken links before renaming anything.
5. In IOink, tap **Folder**, browse to **Documents → iA-Writer-Library**, tap **Use this folder → Allow**, and then use IOink's own document browser. Old test directories may still be visible in Android's picker because removing a Syncthing share does not delete its local data. Select the current library, not an old test copy.
6. For ongoing use, save a document on one device, wait for the relevant sync services to finish, and reopen it on the other device before editing. If IOink reports a source change or save failure, preserve the draft (use **Save draft as new file**), review the original and resolve the conflict; do not blindly overwrite an original. Keep periodic separately verified backups. If iCloud stops keeping files local or unexpected deletions/conflicts occur, pause the affected share and investigate.

### Physical-device findings

- The original PlainLeaf v001 debug APK (before renaming) installed and ran on a Pixel 5 using Android 14. The black canvas, white text, folder selection, editing and local saving were observed working.
- A disposable local folder passed Pixel-to-Mac and Mac-to-Pixel synchronisation, including edits made in iA Writer.
- A disposable subfolder inside the locally downloaded iCloud iA Writer library passed both directions between the Mac's iCloud library and the Pixel. This did not independently prove upload to iCloud or receipt on another Apple device.
- An independently verified local backup was made before expanding the share. The first full-library sync transferred 447 of 450 indexed files and all 76 indexed directories. Three files remained out of sync; incompatible filenames were suspected, but their precise failure cause and resolution had not yet been confirmed. The library was browsable in IOink. This is an initial field test, not complete library acceptance.
- The IOink v003 migration build requires its own physical-device check. iPad round-trip verification, full-library completion, Android versioning verification, conflict/offline recovery testing and full Gradle lint remain outstanding. Do not treat the three-device workflow as certified.

## Acceptance test on the Mac and Pixel before using real documents

- First build: check that the APK installs and opens on Android 14, and run the optional Gradle lint job when Maven Central access is available.
- Theme: black screen and white text; toggle light mode and back; restart and check preference persists.
- Basic: create a .md name, verify actual filename, enter heading, Unicode and Markdown; test shortcuts, focus, file list, and search.
- Storage: close/reopen and check that file bytes match expected text; verify line endings. Force-stop/reopen with a pending draft and check recovery. Do not assume a draft survives uninstalling.
- Sync: edit on Pixel, wait until Mac and phone report Up to Date, open in iA Writer. Then edit on Mac, wait for completion, reopen on Pixel and compare. Test airplane mode and later reconnect.
- Conflict: open the test file on the Pixel; separately edit on Mac and allow that version to arrive on the phone (confirm in Syncthing or Files). Edit in IOink and press Save. It should stop writing and preserve the draft. Save draft as new file; verify that both originals are available. Repeat with simultaneous offline edits to see Syncthing's conflict/versioning behaviour.
- Newline: test UTF-8 LF, CRLF, CR, BOM and Unicode. Mixed-line-ending and invalid UTF-8 inputs must refuse editing.
- Permissions: revoking a folder grant and reselecting it should not grant wider storage or network access.

## Limits and validation record

Fourteen platform-independent codec checks and a Java syntax parse passed during initial development. GitHub Actions run 50544472135 completed successfully: actual Java compilation, Android resource packaging, DEX generation, APK alignment and APK Signature Scheme v3 verification passed. Full Gradle lint remains outstanding because Maven Central returned HTTP 429 during dependency resolution. A physical Pixel 5 test and disposable two-device synchronisation tests have since passed as described above. Full-library and three-device acceptance remain incomplete.

SAF writes lack an atomic compare-and-swap. A competing sync process can still change a file in the gap between the final hash check and the write; interruption during provider writes can truncate an original. Private backups, read-back checking and sync versioning reduce but do not eliminate this risk. Private drafts and backup files are not independently encrypted by IOink and should be protected by Android device security; they are excluded from app backup and removed if the app is uninstalled. Save/export important drafts before that.

Reference: https://developer.android.com/training/data-storage/shared/documents-files
Reference: https://ia.net/writer/support/library/cloud-storage/cloud-storage-mac
