# VulnSpace

VulnSpace is a private Android hub for sharing cybersecurity events and resources. Members join by invitation, review links, publish posts, bookmark resources and opt into event reminders. Community heads manage membership and moderation. Platform admins review applications and manage communities.

## Android download

[Download VulnSpace 1.1.0](https://shadowprotectors.harimuthuganesh.me/project.html?id=vulnspace) for Android 8.0 or later. The [signed APK and SHA-256 checksum](https://github.com/Shadow-Protectors/Shadow-Protectors.github.io/releases/tag/vulnspace-v1.1.0) are available on GitHub.

You need an invitation to join a community. If you installed a test build with a different signing key, confirm your recovery options before uninstalling it.

## Link submission

1. An authenticated member submits a public HTTPS link. The Supabase function checks membership, claims a draft and validates every network destination.
2. Android parses the bounded HTML response as text. For supported Hack The Box and Unstop pages, it can also request structured data from fixed public event APIs.
3. Firebase AI Logic prefers on-device inference and can send extracted page content to the cloud. Only submit public links. The app labels the inference source and flags incomplete or conflicting dates.
4. The author reviews the draft and confirms publication. They can retry or enter details manually. The database checks permissions again and stores the reviewed fields.

Link screening cannot guarantee that a site is safe. Private pages, anti-bot checks and pages that depend on JavaScript may require manual entry.

## Local setup

Use JDK 21, Android SDK 36, Android build tools 35.0.0, Node.js 22 and Deno 2.9.6. The app targets Android 8.0 or later. The package is `com.vulnspace.app`.

- Copy `.env.example` to `.env` if needed. Set the Supabase URL and **publishable or anon** key. A missing backend configuration shows a setup screen. Keep service credentials in backend secrets.
- The build accepts `VULNSPACE_SUPABASE_URL`, `VULNSPACE_SUPABASE_ANON_KEY` and `VULNSPACE_AI_CLOUD_MODEL`, or their unprefixed versions. For each name, environment variables override Gradle properties and the local file.
- For AI and push, add the matching Firebase Android configuration at `app/google-services.json`. Configure Firebase AI Logic with the Gemini Developer API. Register the device's App Check debug token privately for development. Release builds use Play Integrity and require registration of the release signing certificate.
- For a new isolated Supabase project, apply [migrations](supabase/migrations) in order, enable anonymous sign-in for onboarding, configure Auth email and deploy the [Edge Functions](supabase/functions). For upgrades, follow the [pilot release guide](docs/PILOT_RELEASE.md). Never replay the entire history against an existing database without checking its schema.
- Configure server-side SMTP, FCM and the [reminder schedule](supabase/templates/notification-schedule.sql). Device notification delivery also depends on permission and Android background policies.

## Build and test on Windows

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
npm ci --prefix supabase/tests --ignore-scripts
npm test --prefix supabase/tests
deno test --no-lock --node-modules-dir=auto --allow-net=127.0.0.1 supabase/functions/_shared/
$functions = Get-ChildItem supabase/functions -Recurse -Filter index.ts | ForEach-Object FullName
deno check --no-lock --node-modules-dir=auto $functions
```

The database suites run in isolated PGlite instances. Debug APK output is `app/build/outputs/apk/debug/app-debug.apk`. Release signing is optional for compilation and required for distribution.

Use `:app:connectedDebugAndroidTest` with a disposable emulator or test device. The live inference test is opt-in. Supply `-Pandroid.testInstrumentationRunnerArguments.expectedInferenceSource=CLOUD` or `ON_DEVICE` to run it on configured hardware. Cloud tests can incur usage. A successful cloud response does not verify local model execution.
