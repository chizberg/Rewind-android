plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.secrets)
}

android {
    namespace = "com.chizberg.rewind"
    compileSdk {
        version =
            release(36) {
                minorApiLevel = 1
            }
    }

    defaultConfig {
        applicationId = "com.chizberg.rewind"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // Where the colorization graphs are served from (manifest.json + one zip per model). Not
        // a secret, so it rides as a Gradle property rather than through local.properties: pass
        // -Prewind.colorizationModelsUrl=… (or set it in ~/.gradle/gradle.properties) to point a
        // build at another bucket. The default is the iOS host's Android prefix.
        val colorizationModelsUrl =
            providers
                .gradleProperty("rewind.colorizationModelsUrl")
                .getOrElse("https://rewind-models.y2nkvndwk7.workers.dev/models/android/v1")
        buildConfigField("String", "COLORIZATION_MODELS_URL", "\"$colorizationModelsUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // R8 on (the AGP 9 template ships this off — that was never a decision, just the
            // default). Measured on-device before/after in .claude/perf-plan.md: the unoptimized
            // cold start spent ~250ms of its 485ms first frame in class loading/JIT. App keep
            // rules live in src/main/keepRules/ (the AGP 9 source-folder convention); libraries
            // bring their own consumer rules.
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // Builds LocaleConfig from the res/values-* folders, which is what puts the app into the
        // system's per-app language picker (Settings > Apps > Rewind > Language). Without it the
        // translations only ever follow the system locale. `res/resources.properties` names the
        // locale the unqualified values/ folder holds (en).
        generateLocaleConfig = true
    }
}

secrets {
    // Keys live in local.properties (gitignored). secrets.defaults.properties holds committed
    // placeholders so the project builds on a fresh checkout / CI without the real keys.
    // Each key is exposed as both a manifest placeholder (${MAPS_API_KEY}) and a BuildConfig
    // field (BuildConfig.GOOGLE_REST_API_KEY). Mirrors iOS Secrets.xcconfig -> Info.plist.
    defaultPropertiesFileName = "secrets.defaults.properties"
}

spotless {
    // Spotless defaults ktlint's editorConfigPath to the *subproject* dir, so the root
    // .editorconfig (shared with the IDE and detekt) was ignored. Point at it explicitly.
    // Standard props (indent, max_line_length, code style) then come from the file, but Spotless
    // does NOT forward per-rule enable/disable toggles from .editorconfig — those must go through
    // editorConfigOverride (known diffplug/spotless behavior). Naming is left to detekt (which
    // exempts @Composable by default); mirrors iOS swiftlint disabling identifier_name/type_name.
    val editorConfig = "$rootDir/.editorconfig"
    val ktlintOverrides = mapOf("ktlint_standard_function-naming" to "disabled")
    kotlin {
        target("src/**/*.kt")
        ktlint().setEditorConfigPath(editorConfig).editorConfigOverride(ktlintOverrides)
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint().setEditorConfigPath(editorConfig).editorConfigOverride(ktlintOverrides)
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom("$rootDir/config/detekt/detekt.yml")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    // M10: Favorites/JsonPreference persistence (androidx.datastore:datastore-preferences-core is
    // the JVM/multiplatform artifact — works off java.io.File, no Context — see plan.md §5).
    implementation(libs.androidx.datastore.preferences.core)
    implementation(libs.okhttp)
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)
    // M13.5: the user's own location — FusedLocationProviderClient, the Android counterpart of
    // iOS's CLLocationManager (listed under M6 in plan.md, actually landed with the location button).
    implementation(libs.play.services.location)
    // M12: place search — Places SDK for Android (New): autocomplete predictions + fetchPlace,
    // billed per session token. Runs on the same MAPS_API_KEY as the map (see
    // secrets.defaults.properties), so no new secret is introduced.
    implementation(libs.places)
    // M14: the comparison screen's camera half — Preview + ImageCapture bound to the screen's
    // lifecycle (iOS AVCaptureSession + AVCapturePhotoOutput), with camera-view's PreviewView as
    // the surface the composition hands it.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // M15: which language a description is written in — the on-device counterpart of iOS's
    // NLLanguageRecognizer. The model ships inside the artifact (no Play Services download), so
    // detection works offline; the translation itself is the Cloud Translation REST call.
    implementation(libs.mlkit.language.id)
    // M16: the in-app review prompt — Play's counterpart of iOS `AppStore.requestReview(in:)`.
    // Play throttles and may silently drop the flow; the app never learns whether anything was
    // shown, exactly as StoreKit never tells iOS either.
    implementation(libs.play.review.ktx)
    // Colorization: the two graphs iOS runs on Core ML, here as ONNX on ONNX Runtime's CPU
    // provider (see app/OrtColorizationModels.kt).
    implementation(libs.onnxruntime.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // The full-screen photo viewer (M9's "telephoto or hand-rolled" call): pan bounded to the
    // image's own edges, fling with decay, double-tap and quick zoom — the system photo-viewer
    // behaviour iOS gets from UIScrollView and a `transformable` Modifier does not have.
    implementation(libs.telephoto.zoomable.image.coil)
    // Systrace sections around the annotation icon pipeline ("Rewind:*" in a Perfetto capture);
    // runtime-tracing additionally names every recomposition in Studio's System Trace.
    implementation(libs.androidx.tracing.ktx)
    debugImplementation(libs.androidx.compose.runtime.tracing)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.turbine)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
