# Aura Air Grab

Two Android apps that share content between devices using an open-hand "grab"
and "drop" gesture, backed by Firebase Firestore (no Cloud Functions, no paid
plan needed).

- `mainapp` — package `com.aura.airgrab`. Runs on your phone. Watches for the
  grab gesture and sends whatever text is on screen to Firestore.
- `receiverapp` — package `com.aura.airgrab.receiver`. Installed on every
  other phone. Listens to Firestore, and for 10 seconds after a grab, shows a
  small white dot + opens the front camera watching for the drop gesture.

## Before your first build

1. **Replace the GitHub link.** Open
   `mainapp/src/main/java/com/aura/airgrab/MainActivity.kt` and change
   `RECEIVER_APK_LINK` so `OWNER/REPO` matches the GitHub repository you push
   this project to. That is the link the "Generate link" button shows.
2. **Push this project to a GitHub repo** and make sure Actions is enabled.
   The included workflow (`.github/workflows/build.yml`) will then:
   - download the MediaPipe hand-landmarker model (too large to ship in this
     zip),
   - build both debug APKs,
   - publish them to a GitHub Release tagged `latest`, as `main-app.apk` and
     `receiver-app.apk` — which is exactly what `RECEIVER_APK_LINK` points to.
3. **Firestore security rules.** The database was created in test mode, which
   only allows open read/write for 30 days. Before it expires, go to
   Firestore → Rules in the Firebase console and set something like:

   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /{document=**} {
         allow read, write: if true;
       }
     }
   }
   ```

   (This keeps it open, matching how the app currently has no login. If you
   want real security later, that's a bigger change — ask and we'll add
   Firebase Anonymous Auth-gated rules.)

## First run, on each phone

- **Main app**: open it, grant camera + notification permissions, tap
  "Enable screen reading access" (this opens Android's Accessibility settings
  — turn Aura Main App on there), then tap "Turn on air grab".
- **Receiver app**: install, register a device name, tap "Allow display over
  other apps" and enable it in the settings screen that opens.

## Known limitations to be aware of

- The grab/drop detection is distance-based (fingertip vs. knuckle distance),
  not a trained classifier — it's fast and works for a clear open/closed
  hand, but you may want to tune the `1.15f` threshold in `GestureAnalyzer.kt`
  (both apps) after testing on your own hand/camera.
- Only on-screen **text** is captured right now (via the main app's
  Accessibility service). Apps that mark their content as secure (some
  banking apps) won't expose any text to capture.
- Android always shows its own green camera-in-use dot whenever the camera is
  open — that's an OS-level indicator and can't be hidden. The small white
  dot this project adds is separate and intentional, so the feature never
  looks like it's hiding camera use.
- The receiver app's Firestore listener needs its process alive in the
  background. Some phone brands (notably ones with aggressive battery
  managers) will kill background apps unless you manually exempt Aura
  Receiver from battery optimization in system settings.
