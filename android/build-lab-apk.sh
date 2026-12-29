#!/usr/bin/env bash
# Builds only the private, synthetic-data lab APK, not a production release.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 android/check-main-startup.py
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?Set ANDROID_HOME to an Android SDK with platform 35 and build-tools 35.0.0}"
ndk=${ANDROID_NDK_HOME:-"$sdk/ndk/29.0.14206865"}
android="$sdk/platforms/android-35/android.jar"
tools="$sdk/build-tools/35.0.0"
cc="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android28-clang"
test -x "$cc" && test -f "$android" && test -x "$tools/apksigner" || {
    echo 'Missing NDK r29, Android platform 35, or build-tools 35.0.0' >&2; exit 1;
}
out="$(realpath -m "${1:-target/android-lab}")"
mkdir -p "$out"
work="$(mktemp -d "$out/build.XXXXXXXX")"
chmod 700 "$work"
trap 'rm -rf -- "$work"' EXIT
export CARGO_TARGET_DIR="$out/rust-target"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$cc"
export CC_aarch64_linux_android="$cc"
export AR_aarch64_linux_android="${cc%/*}/llvm-ar"
cargo rustc --locked --release --package microcore-android --lib --target aarch64-linux-android -- \
    -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384
mkdir -p "$work/classes" "$work/payload/lib/arm64-v8a"
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libmicrocore_android.so" "$work/payload/lib/arm64-v8a/"
# Drop only non-runtime symbols from the APK; the compiled library remains available for diagnostics.
"${cc%/*}/llvm-strip" --strip-unneeded "$work/payload/lib/arm64-v8a/libmicrocore_android.so"
python3 android/check-elf-alignment.py "$work/payload/lib/arm64-v8a/libmicrocore_android.so"
# Re-check pinned jar hashes on every build; scoped build cache only.
jar_cache="$(realpath -m "${KARETA_ANDROID_JAR_CACHE:-target/pinned-android-jars}")"
bash android/fetch-pinned-jars.sh "$jar_cache"
zxing="$jar_cache/zxing-core-3.5.3.jar"
pires="$jar_cache/obd-java-api-1.0.jar"
# Test-only JVM implementation of the platform org.json API; not bundled in APK.
json="$jar_cache/json-20250517.jar"
mkdir -p "$work/tests" "$work/payload/assets"

javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/FirstLaunchPolicy.java android/app/FirstLaunchPolicyTest.java
java -cp "$work/tests" org.microcore.genesis.lab.FirstLaunchPolicyTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/BodyFont.java android/app/BodyFontTest.java
java -cp "$work/tests" org.microcore.genesis.lab.BodyFontTest
javac --release 8 -encoding UTF-8 -cp "$json" -d "$work/tests" android/app/OfflineRoadGraph.java android/app/OfflineViewport.java android/app/OfflineRoadRenderIndex.java android/app/OfflinePlaces.java android/app/OfflineRoadNames.java android/app/OfflineMapStaticData.java android/app/MapMarkerClusters.java android/app/OfflinePublicCoreTest.java
java -cp "$work/tests:$json" org.microcore.genesis.lab.OfflinePublicCoreTest
javac --release 8 -encoding UTF-8 -cp "$json" -d "$work/tests" android/app/KatoCityIndex.java android/app/KatoCityIndexTest.java
java -cp "$work/tests:$json" org.microcore.genesis.lab.KatoCityIndexTest android/assets/kz-cities-kato-20261217.json

# Hybrid catalog foundations: synthetic JVM tests only; no native route or live download.
javac --release 8 -encoding UTF-8 -cp "$json" -d "$work/tests" android/app/PackedBarcode.java android/app/ArchiveCatalog.java android/app/CatalogSnapshot.java android/app/CityBoundary.java android/app/CatalogDatasetSpec.java android/app/CatalogPayloadScope.java android/app/CatalogReceipt.java android/app/CatalogPartWriter.java android/app/CatalogTrustStore.java android/app/CatalogVerifiedResolver.java android/app/CatalogDownloadController.java android/app/CatalogNativeTransport.java android/app/CatalogNativeFileVerifier.java android/app/CatalogStampVerifier.java android/app/CatalogOffIndex.java android/app/CatalogSchemaSpec.java android/app/CatalogProgress.java android/app/CatalogCompanionSpec.java android/app/CatalogReceiptTest.java android/app/CatalogPartWriterTest.java android/app/CatalogTrustStoreTest.java android/app/CatalogVerifiedResolverTest.java android/app/CatalogDownloadControllerTest.java android/app/CatalogNativeTransportTest.java android/app/CatalogStampVerifierTest.java android/app/CatalogOffIndexFixtureTest.java android/app/CatalogRecoveryAdversarialTest.java android/app/CatalogSemanticGateFixTest.java android/app/CatalogProgressTest.java android/app/CatalogReadyRepairTest.java android/app/CatalogRepairCrashTest.java android/app/CatalogStoragePolicyTest.java android/app/CatalogCompanionSpecTest.java android/app/CatalogCompanionGateTest.java
python3 android/app/test-catalog-db-semantics.py
for check in CatalogReceiptTest CatalogPartWriterTest CatalogTrustStoreTest CatalogVerifiedResolverTest CatalogDownloadControllerTest CatalogNativeTransportTest CatalogStampVerifierTest CatalogOffIndexFixtureTest CatalogRecoveryAdversarialTest CatalogSemanticGateFixTest CatalogProgressTest CatalogReadyRepairTest CatalogRepairCrashTest CatalogStoragePolicyTest CatalogCompanionSpecTest CatalogCompanionGateTest; do
    java -cp "$work/tests:$json" "org.microcore.genesis.lab.$check"
done
javac --release 8 -encoding UTF-8 -cp "$json" -d "$work/tests" android/app/CatalogSnapshot{,Test}.java android/app/ArchiveCatalog{,Test}.java android/app/UnifiedCatalogSearch{,Test}.java android/app/UnifiedSourceQuery{,Test}.java android/app/CatalogDirectory{,Test}.java android/app/DtcReferenceQuery{,Test}.java android/app/RawVehicleQuery{,Test}.java android/app/NationalRegistryQuery{,Test}.java android/app/HistoricalFuelQuery{,Test}.java android/app/PackedBarcode{,Test}.java android/app/PackedBarcodeShard{,Test}.java android/app/GeoCityScope{,Test}.java android/app/ServiceDraft{,Test}.java android/app/WorldSummary.java android/app/WorldRegistry{,Test}.java android/app/WorldReferenceRoute{,Test}.java android/app/CityBoundary{,Test}.java android/app/CityPickerQuery{,Test}.java android/app/CatalogPaneState{,Test}.java
java -cp "$work/tests:$json" org.microcore.genesis.lab.CatalogSnapshotTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.ArchiveCatalogTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.UnifiedCatalogSearchTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.UnifiedSourceQueryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.CatalogDirectoryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.DtcReferenceQueryTest
javac --release 8 -encoding UTF-8 -cp "$json" -d "$work/tests" android/app/WhatsAppActivationState{,Test}.java android/app/WhatsAppActivationContract{,Test}.java android/app/WhatsAppActivationHttp{,Test}.java android/app/KaretaApiOrigin{,Test}.java
for check in WhatsAppActivationStateTest WhatsAppActivationContractTest WhatsAppActivationHttpTest KaretaApiOriginTest; do
    java -cp "$work/tests:$json" "org.microcore.genesis.lab.$check"
done
java -cp "$work/tests:$json" org.microcore.genesis.lab.RawVehicleQueryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.NationalRegistryQueryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.HistoricalFuelQueryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.PackedBarcodeTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.PackedBarcodeShardTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.GeoCityScopeTest
javac --release 8 -encoding UTF-8 -cp "$work/tests:$json" -d "$work/tests" android/app/KatoGeoScope.java android/app/KatoGeoScopeTest.java
java -cp "$work/tests:$json" org.microcore.genesis.lab.KatoGeoScopeTest android/assets/kz-cities-kato-20261217.json
java -cp "$work/tests:$json" org.microcore.genesis.lab.ServiceDraftTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/WorldViewportState{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.WorldViewportStateTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/MasterMapViewport{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.MasterMapViewportTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.WorldRegistryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.WorldReferenceRouteTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.CityBoundaryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.CityPickerQueryTest
java -cp "$work/tests:$json" org.microcore.genesis.lab.CatalogPaneStateTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/TsbPackedLinks{,Test}.java android/app/ReferenceCacheInspector{,Test}.java android/app/RegistryQueryEpoch{,Test}.java android/app/CatalogRefreshState{,Test}.java android/app/ContactDiscoveryConsent{,Test}.java android/app/ContactDiscoveryBatch{,Test}.java android/app/ContactDiscoveryResult{,Test}.java android/app/ContactDiscoveryProgress{,Test}.java android/app/ContactDiscoveryDelta{,Test}.java android/app/ContactDiscoverySession{,Test}.java android/app/MainTabModel{,Test}.java android/app/ShellMetrics{,Test}.java android/app/CityDialogMetrics{,Test}.java android/app/HermesGesture{,Test}.java android/app/HermesSymptoms{,Test}.java android/app/HermesTiming{,Test}.java android/app/HermesIntakeText{,Test}.java android/app/HermesObservation{,Test}.java android/app/HomePalette{,Test}.java android/app/ThemePalette{,Test}.java android/app/ThemeRoles{,Test}.java android/app/ThemeSelection{,Test}.java android/app/ThemeChoiceDraft{,Test}.java android/app/BodyFont.java android/app/FirstSetupFlow{,Test}.java android/app/FirstSetupLayout.java android/app/VisualPreferenceState{,Test}.java android/app/PaintBindings{,Test}.java android/app/ScopedThemePreview{,Test}.java android/app/DashboardTones{,Test}.java android/app/FlatContentTokens{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.RegistryQueryEpochTest
java -cp "$work/tests" org.microcore.genesis.lab.ReferenceCacheInspectorTest
java -cp "$work/tests" org.microcore.genesis.lab.TsbPackedLinksTest
java -cp "$work/tests" org.microcore.genesis.lab.CatalogRefreshStateTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoveryConsentTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoveryBatchTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoveryResultTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoveryProgressTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoveryDeltaTest
java -cp "$work/tests" org.microcore.genesis.lab.ContactDiscoverySessionTest
java -cp "$work/tests" org.microcore.genesis.lab.MainTabModelTest
java -cp "$work/tests" org.microcore.genesis.lab.ShellMetricsTest
java -cp "$work/tests" org.microcore.genesis.lab.CityDialogMetricsTest
java -cp "$work/tests" org.microcore.genesis.lab.HermesGestureTest
for check in HermesSymptomsTest HermesTimingTest HermesIntakeTextTest HermesObservationTest; do java -cp "$work/tests" "org.microcore.genesis.lab.$check"; done
java -cp "$work/tests" org.microcore.genesis.lab.HomePaletteTest
java -cp "$work/tests" org.microcore.genesis.lab.ThemePaletteTest
java -cp "$work/tests" org.microcore.genesis.lab.ThemeRolesTest
java -cp "$work/tests" org.microcore.genesis.lab.ThemeSelectionTest
java -cp "$work/tests" org.microcore.genesis.lab.ThemeChoiceDraftTest
java -cp "$work/tests" org.microcore.genesis.lab.VisualPreferenceStateTest
java -cp "$work/tests" org.microcore.genesis.lab.FirstSetupFlowTest
java -cp "$work/tests" org.microcore.genesis.lab.PaintBindingsTest
java -cp "$work/tests" org.microcore.genesis.lab.ScopedThemePreviewTest
java -cp "$work/tests" org.microcore.genesis.lab.DashboardTonesTest
java -cp "$work/tests" org.microcore.genesis.lab.FlatContentTokensTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/ServiceTileDesign{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.ServiceTileDesignTest
javac --release 8 -encoding UTF-8 -cp "$work/tests" -d "$work/tests" android/app/ServiceDomain{,Test}.java android/app/ProfessionTileDesign{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.ServiceDomainTest
java -cp "$work/tests" org.microcore.genesis.lab.ProfessionTileDesignTest
javac --release 8 -encoding UTF-8 -d "$work/tests" android/app/SectionBackPolicy{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.SectionBackPolicyTest
javac --release 8 -encoding UTF-8 -cp "$zxing" -d "$work/tests" \
    android/app/ReconnectPlan{,Test}.java android/app/QrInvite{,Test}.java android/app/PlatformPolicy{,Test}.java android/app/CityProjection{,Test}.java android/app/OrderLabStatus{,Test}.java android/app/OrderStatusRetry{,Test}.java
java -cp "$work/tests" org.microcore.genesis.lab.ReconnectPlanTest
java -cp "$work/tests:$zxing" org.microcore.genesis.lab.QrInviteTest
java -cp "$work/tests" org.microcore.genesis.lab.PlatformPolicyTest
java -cp "$work/tests" org.microcore.genesis.lab.CityProjectionTest
java -cp "$work/tests" org.microcore.genesis.lab.OrderLabStatusTest
java -cp "$work/tests" org.microcore.genesis.lab.OrderStatusRetryTest
# ELM pilot tests use synthetic adapter streams only.
javac --release 8 -encoding UTF-8 -cp "$pires" -d "$work/tests" android/app/{ObdPilot,ObdPilotTest,ElmWire,ElmWireTest,TomiwaReadDecoder,ObdDecode,ObdDecodeTest,ObdScan,ObdScanTest,ObdLive,ObdLiveTest,ObdTelemetry,ObdTelemetryTest,ObdTelemetryPlot,ObdTelemetryPlotTest,DiagnosticLocalization,DiagnosticLocalizationTest,DiagnosticHypotheses,DiagnosticHypothesesTest}.java
for check in ObdPilotTest ElmWireTest ObdDecodeTest ObdScanTest ObdLiveTest ObdTelemetryTest ObdTelemetryPlotTest DiagnosticLocalizationTest DiagnosticHypothesesTest; do
    java -cp "$work/tests:$pires" "org.microcore.genesis.lab.$check"
done
# Native-only navigation: source identifiers must never open a web page.
if grep -nE 'new[[:space:]]+WebView|\.loadUrl\(|ACTION_VIEW.*https?://' android/app/*.java; then
    echo 'Unexpected website navigation in native APK' >&2
    exit 1
fi
# Compile the complete explicit Android pilot and existing app as one source set.
# Tests are deliberately excluded from the DEX payload.
runtime_sources=()
for src in android/app/*.java; do
    case "$src" in *Test.java) continue;; esac
    runtime_sources+=("$src")
done
javac --release 8 -encoding UTF-8 -cp "$android:$zxing:$pires" -d "$work/classes" "${runtime_sources[@]}"
mkdir -p "$work/pilot-tests"
pilot_tests=(CatalogGeoScopeTest IgnitionPreviewStatusTest ObdAdapterChoiceTest CatalogFamilyRetentionTest CatalogObdScopeTest CatalogSeedScopeTest CatalogSemanticGateFixTest CatalogCompanionSpecTest CatalogMetadataRevocationTest CatalogMeteredGateTest CatalogSetupGuideTest CatalogReadSelectionTest CatalogReaderSourceTest CatalogFamilyStampCacheTest CatalogFamilyStampIoTest CatalogStorageInventoryTest CatalogMapProjectionGuardTest CatalogPassiveCeremonyTest CatalogCheckedNativeTest CatalogClientWatchTest CatalogCommandSequenceTest CatalogExplicitAllConsentTest CatalogLanRouteTest CatalogLifecycleGateTest CatalogNetworkLeaseTest CatalogPairMutationTest CatalogPilotLifecycleTest CatalogPilotRouteFlowTest CatalogPilotWorkerTest CatalogPreOpenCancelTest CatalogPriorityTest CatalogRouteCommandsTest CatalogRouteEpochTest CatalogRouteReplyGateTest CatalogRouteTokenTest CatalogSessionRotatorTest CatalogTransferUiPolicyTest CatalogWorkerTransportTest CatalogReceiptTest)
pilot_sources=()
for test_name in "${pilot_tests[@]}"; do pilot_sources+=("android/app/$test_name.java"); done
javac --release 8 -encoding UTF-8 -cp "$work/classes:$android:$json" -d "$work/pilot-tests" "${pilot_sources[@]}"
for test_name in "${pilot_tests[@]}"; do
    java -cp "$work/pilot-tests:$work/classes:$json" "org.microcore.genesis.lab.$test_name"
done
# Local demo role settings are isolated from the live account. SharedPreferences
# tests use only the Android interface via a contract double, not Android runtime.
mkdir -p "$work/master-tests"
master_tests=(MasterOfferCatalogScopeTest MasterPublicSettingsTest MasterCalendarTest MasterExchangeDemoTest DemoSessionStateTest DemoSessionStoreTest)
master_sources=()
for test_name in "${master_tests[@]}"; do master_sources+=("android/app/$test_name.java"); done
javac --release 8 -encoding UTF-8 -cp "$work/classes:$android:$json" -d "$work/master-tests" "${master_sources[@]}"
for test_name in "${master_tests[@]}"; do
    java -cp "$work/master-tests:$work/classes:$json:$android" "org.microcore.genesis.lab.$test_name"
done
mapfile -d '' classes < <(find "$work/classes" -type f -name '*.class' -print0)
"$tools/d8" --min-api 28 --lib "$android" --output "$work/payload" "$zxing" "$pires" "${classes[@]}"
cp android/zxing-LICENSE.txt "$work/payload/assets/zxing-LICENSE.txt"
cp android/licenses/{pires-obd-java-api-LICENSE.txt,Tomiwa-obd-LICENSE.txt,Tomiwa-obd-NOTICE.txt,Google-Material-Symbols-LICENSE.txt} "$work/payload/assets/"
cp android/assets/osk-overview.png "$work/payload/assets/osk-overview.png"
cp android/assets/kz-cities-kato-20261217.json "$work/payload/assets/kz-cities-kato-20261217.json"
echo "2ba02e68b152868aef9ba28e24b3648c7d457fe6f25c761f2c2c53fb61a73fc8  android/assets/fonts/fredoka.ttf" | sha256sum -c
echo "5c9e7eee5c6b25f4b05b8d53b2e470ea4962f9ced742d044a98f7d95d1375bab  android/licenses/Fredoka-LICENSE.txt" | sha256sum -c
mkdir -p "$work/payload/assets/fonts"
cp android/assets/fonts/fredoka.ttf "$work/payload/assets/fonts/fredoka.ttf"
cp android/licenses/Fredoka-LICENSE.txt "$work/payload/assets/"
sha256sum -c android/assets/fonts/body-fonts.sha256
cp android/assets/fonts/ibm-plex.ttf "$work/payload/assets/fonts/ibm-plex.ttf"
cp android/assets/fonts/inter.ttf "$work/payload/assets/fonts/inter.ttf"
cp android/assets/fonts/golos.ttf "$work/payload/assets/fonts/golos.ttf"
cp android/assets/fonts/noto.ttf "$work/payload/assets/fonts/noto.ttf"
cp android/assets/fonts/montserrat.ttf "$work/payload/assets/fonts/montserrat.ttf"
cp android/licenses/IBM-Plex-Sans-LICENSE.txt "$work/payload/assets/IBM-Plex-Sans-LICENSE.txt"
cp android/licenses/Inter-LICENSE.txt "$work/payload/assets/Inter-LICENSE.txt"
cp android/licenses/Golos-Text-LICENSE.txt "$work/payload/assets/Golos-Text-LICENSE.txt"
cp android/licenses/Noto-Sans-LICENSE.txt "$work/payload/assets/Noto-Sans-LICENSE.txt"
cp android/licenses/Montserrat-LICENSE.txt "$work/payload/assets/Montserrat-LICENSE.txt"

# Package only the approved local artwork. The app never fetches branding at runtime.
brand=android/assets/brand
manifest=android/app/AndroidManifest.xml
"$tools/aapt2" compile --dir android/res -o "$work/base-res.zip"
res=("$work/base-res.zip")
if [[ -e "$brand/kareta_logo_full.png" || -e "$brand/kareta_logo_icon.png" || ${MICROCORE_REQUIRE_KARETA_BRAND:-0} == 1 ]]; then
    for name in kareta_logo_full kareta_logo_icon; do
        if [[ ! -s "$brand/$name.png" ]]; then
            echo "Missing approved Kareta artwork: $brand/$name.png" >&2
            exit 1
        fi
    done
    mkdir -p "$work/brand-res/drawable-nodpi"
    cp "$brand/"kareta_logo_{full,icon}.png "$work/brand-res/drawable-nodpi/"
    "$tools/aapt2" compile --dir "$work/brand-res" -o "$work/brand.zip"
    sed 's|@drawable/kareta_placeholder|@drawable/kareta_logo_icon|' "$manifest" > "$work/manifest.xml"
    manifest="$work/manifest.xml"
    res+=(-R "$work/brand.zip")
fi
# Owner-supplied reference art for private demo builds only. Never ship it by default.
if [[ -n ${MICROCORE_REFERENCE_ART_DIR:-} ]]; then
    mkdir -p "$work/reference-res/drawable-nodpi"
    for name in promo-oil promo-plumbing; do
        src="$MICROCORE_REFERENCE_ART_DIR/$name.jpg"
        test -s "$src" || { echo "Missing private reference image: $name.jpg" >&2; exit 1; }
        cp "$src" "$work/reference-res/drawable-nodpi/reference_${name//-/_}.jpg"
    done
    "$tools/aapt2" compile --dir "$work/reference-res" -o "$work/reference.zip"
    res+=(-R "$work/reference.zip")
fi
"$tools/aapt2" link -I "$android" --manifest "$manifest" -o "$work/raw.apk" "${res[@]}"
(cd "$work/payload" && zip -q -0 "$work/raw.apk" classes.dex lib/arm64-v8a/libmicrocore_android.so assets/zxing-LICENSE.txt assets/osk-overview.png assets/pires-obd-java-api-LICENSE.txt assets/Tomiwa-obd-LICENSE.txt assets/Tomiwa-obd-NOTICE.txt assets/Google-Material-Symbols-LICENSE.txt assets/kz-cities-kato-20261217.json assets/fonts/fredoka.ttf assets/Fredoka-LICENSE.txt assets/fonts/ibm-plex.ttf assets/fonts/inter.ttf assets/fonts/golos.ttf assets/fonts/noto.ttf assets/fonts/montserrat.ttf assets/IBM-Plex-Sans-LICENSE.txt assets/Inter-LICENSE.txt assets/Golos-Text-LICENSE.txt assets/Noto-Sans-LICENSE.txt assets/Montserrat-LICENSE.txt)
"$tools/zipalign" -f -P 16 4 "$work/raw.apk" "$work/aligned.apk"

# Explicitly lab-only signing key. Keep this file to update an installed lab APK
# from the same builder without deleting the app and losing its test identity.
(
    umask 077
    if [[ ! -f "$out/lab-signing.p12" ]]; then
        keytool -genkeypair -storetype PKCS12 -keystore "$out/lab-signing.p12" \
            -storepass android -keypass android -alias microcore-lab -keyalg RSA \
            -keysize 2048 -validity 3650 -dname 'CN=MicroCore Lab Only'
    fi
)
"$tools/apksigner" sign --ks "$out/lab-signing.p12" --ks-pass pass:android \
    --ks-key-alias microcore-lab --out "$work/signed.apk" "$work/aligned.apk"
"$tools/apksigner" verify --verbose "$work/signed.apk"
"$tools/zipalign" -c -P 16 4 "$work/signed.apk"
mv -- "$work/signed.apk" "$out/MicroCore-Test.apk"
printf 'APK: %s\n' "$out/MicroCore-Test.apk"
