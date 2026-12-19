#!/usr/bin/env bash
# Builds an unsigned release APK for this app (no secrets or PII).
# Builder image profile: selects android-builder:unsigned-sdk-${SDK_VERSION}-jdk${JDK_VERSION}${NDK:+-ndk}
# (must match a pre-built entry in fdroid-ops/builders/profiles.json).
SDK_VERSION="36"
JDK_VERSION="17"
NDK="1"                                               # Uses the -ndk image (matches sdk-36-jdk17-ndk)

# Uncomment and edit the overrides below only if this app differs from :app:assembleRelease:
export MODULE="ui"                                    # Gradle app module (default: app)
#   export GRADLE_TASK=":app:assembleFdroidRelease"   # Gradle task (default: :${MODULE}:assembleRelease)
#   export APK_GLOB="app/build/outputs/apk/.../*.apk" # Needed if multiple *-unsigned.apk files are built
#   export PACKAGE_ID="com.example.app"               # Optional sanity check on the APK's applicationId
#
# For custom/non-Gradle builds, build the APK first, then run:
#   exec fdroid-build-unsigned --apk path/to/app-unsigned.apk
set -euo pipefail

if command -v fdroid-build-unsigned >/dev/null 2>&1; then
  exec fdroid-build-unsigned "$@"
fi
# Standalone fallback when running bare-metal without the android-builder image:
exec ./gradlew "${GRADLE_TASK:-:${MODULE:-app}:assembleRelease}" --no-daemon "$@"
