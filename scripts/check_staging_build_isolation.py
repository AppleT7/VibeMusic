#!/usr/bin/env python3
"""Guard staging client artifacts against accidentally replacing production apps."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ANDROID = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
ANDROID_MANIFEST = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
DESKTOP = (ROOT / "desktop/build.gradle.kts").read_text(encoding="utf-8")
DESKTOP_PATHS = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/core/DesktopAppPaths.kt").read_text(encoding="utf-8")
DESKTOP_STORE = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/core/DesktopLibraryStore.kt").read_text(encoding="utf-8")
DESKTOP_PREFS = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/core/Prefs.kt").read_text(encoding="utf-8")
DESKTOP_CONTROLLER = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/AppController.kt").read_text(encoding="utf-8")
DESKTOP_MAIN = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/Main.kt").read_text(encoding="utf-8")
IOS_PROJECT = (ROOT / "ios/project.yml").read_text(encoding="utf-8")
IOS_PLIST = (ROOT / "ios/VibeMusic/Info.plist").read_text(encoding="utf-8")
WORKFLOW = (ROOT / ".github/workflows/library-sync-staging.yml").read_text(encoding="utf-8")
RELEASE_WORKFLOW = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
ANDROID_STRINGS = (ROOT / "app/src/main/res/values/strings.xml").read_text(encoding="utf-8")

checks = {
    "Android staging variant is registered with the Kotlin DSL": 'create("staging")' in ANDROID,
    "Android staging variant has a distinct application ID": 'applicationIdSuffix = ".staging"' in ANDROID,
    "Android staging variant is visibly labelled": 'resValue("string", "app_name", "VibeMusic STAGING")' in ANDROID,
    "Android staging variant inherits the debug signing/configuration": 'initWith(getByName("debug"))' in ANDROID,
    "Android FileProvider authority follows the variant application ID": 'android:authorities="${applicationId}.fileprovider"' in ANDROID_MANIFEST,
    "Desktop staging distribution has a distinct installer name": 'if (stagingDistribution) "VibeMusic-Staging" else "VibeMusic"' in DESKTOP,
    "Desktop staging package has a distinct Linux package ID": 'if (stagingDistribution) "vibemusic-staging" else "vibemusic"' in DESKTOP,
    "Desktop staging launcher sets an isolated profile flag": 'jvmArgs += "-Dvibemusic.staging=true"' in DESKTOP,
    "Desktop staging local data and downloads use separate paths": (
        '".vibemusic-staging"' in DESKTOP_PATHS
        and '"VibeMusic-Staging"' in DESKTOP_PATHS
        and "appDataDir" in DESKTOP_PATHS
        and "DesktopAppPaths.libraryFile" in DESKTOP_STORE
        and "DesktopAppPaths.appDataDir" in DESKTOP_PREFS
        and "DesktopAppPaths.defaultDownloadDir" in DESKTOP_PREFS
        and "DesktopAppPaths.streamCacheDir" in DESKTOP_CONTROLLER
    ),
    "Desktop staging window is visibly labelled": '"VibeMusic Desktop STAGING"' in DESKTOP_MAIN,
    "Desktop AppImage uses the selected distribution name": 'File(mainDir, "app/$appDistributionName")' in DESKTOP and 'File(outDir, "$appDistributionName.AppDir")' in DESKTOP,
    "iOS app display name is supplied from a build setting": 'VM_APP_DISPLAY_NAME: "VibeMusic"' in IOS_PROJECT and '<string>$(VM_APP_DISPLAY_NAME)</string>' in IOS_PLIST,
    "Android workflow builds the isolated staging variant": ":app:assembleStaging" in WORKFLOW and ":app:testStagingUnitTest" in WORKFLOW,
    "Production Android app label remains VibeMusic": '<string name="app_name">VibeMusic</string>' in ANDROID_STRINGS and "VibeMusic STAGING" not in ANDROID_STRINGS,
    "Public Android release requires a stable production signing key and never falls back to debug": (
        "gradle assembleRelease --no-daemon" in RELEASE_WORKFLOW
        and "gradle assembleDebug" not in RELEASE_WORKFLOW
        and "gradle assembleStaging" not in RELEASE_WORKFLOW
        and "SIGNING_KEYSTORE_BASE64" in RELEASE_WORKFLOW
        and "Stable Android release signing is required" in RELEASE_WORKFLOW
    ),
    "Public Desktop release does not enable the staging identity": "gradle -PvibemusicStaging=true" not in RELEASE_WORKFLOW,
    "Public iOS release keeps the production display name": 'VM_APP_DISPLAY_NAME: "VibeMusic"' in IOS_PROJECT and "VM_APP_DISPLAY_NAME=" not in RELEASE_WORKFLOW,
    "All four release targets reject missing Supabase URL/key secrets": (
        RELEASE_WORKFLOW.count("name: Validate required Supabase config") == 4
        and RELEASE_WORKFLOW.count('if [ -z "$SUPABASE_URL" ] || [ -z "$SUPABASE_ANON_KEY" ]; then') == 4
    ),
    "Desktop workflow explicitly enables staging identity": "gradle -PvibemusicStaging=true" in WORKFLOW,
    "iOS workflow uses a separate staging bundle ID": "PRODUCT_BUNDLE_IDENTIFIER=com.vibemusic.ios.staging" in WORKFLOW,
    "PWA workflow pins the staging Supabase project": "aoajubarqgzoyfnaavhf.supabase.co" in WORKFLOW and "Refusing to build PWA for a non-staging Supabase project" in WORKFLOW,
    "All native test builds use the protected staging environment": WORKFLOW.count("environment: staging") >= 4,
}

for label, passed in checks.items():
    print(("PASS" if passed else "FAIL") + ": " + label)

if not all(checks.values()):
    raise SystemExit(1)

print("Staging client build isolation checks passed.")
