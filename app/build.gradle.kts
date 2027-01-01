import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import com.android.build.api.variant.FilterConfiguration
import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties
import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import java.util.zip.ZipFile
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

// Play Together reads its Firebase settings from google-services.json at runtime.
// Put the file from the Firebase console in this folder (app/google-services.json);
// it is copied into the app's assets before every build. No Firebase Gradle plugin needed.
val copyGoogleServices = tasks.register<Copy>("copyGoogleServices") {
    from(file("google-services.json"))
    into(file("src/main/assets"))
}
tasks.named("preBuild") { dependsOn(copyGoogleServices) }

// These libraries are not packed into the APK; the app downloads each one when its feature is first used
// (see RemoteNativeLib.kt). This copies them out of their AARs into remote-libs/ (upload those files to the
// GitHub release named there) and records their SHA-256, so the app only loads the bytes this build expects.
val webrtcCoordinate = "io.getstream:stream-webrtc-android:1.3.8"
val tdlibCoordinate = "com.github.tdlibx:td:1.8.56"
val onnxCoordinate = "com.microsoft.onnxruntime:onnxruntime-android:1.18.0"
val translateCoordinate = "com.google.mlkit:translate:17.0.3"

val remoteLibNames = mutableSetOf<String>()
val remoteLibManifest: String = run {
    val outDir = rootProject.file("remote-libs").apply { mkdirs() }
    val rows = mutableListOf<String>()
    listOf(
        "webrtc" to webrtcCoordinate, "tdlib" to tdlibCoordinate,
        "onnx" to onnxCoordinate, "translate" to translateCoordinate
    ).forEach { (group, coordinate) ->
        val version = coordinate.substringAfterLast(':')
        val aar = configurations.detachedConfiguration(dependencies.create("$coordinate@aar")).singleFile
        ZipFile(aar).use { zip ->
            val libs = zip.entries().asSequence().filter {
                it.name.startsWith("jni/") && it.name.endsWith(".so") && !it.name.endsWith("libc++_shared.so")
            }.toList()
            check(libs.any { it.name.startsWith("jni/arm64-v8a/") }) { "No arm64 native library in $coordinate" }
            libs.forEach { entry ->
                val (_, abi, lib) = entry.name.split('/')
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                val upload = "$group-$version-$abi-$lib"
                outDir.resolve(upload).writeBytes(bytes)
                val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                rows += "$group|$abi|$lib|$upload|$sha"
                remoteLibNames += lib
            }
        }
    }
    rows.joinToString(";")
}

// The libraries inside those AARs call System.loadLibrary themselves. Send those calls through NativeRedirect,
// which loads the downloaded file instead.
abstract class NativeLoadRedirect : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun isInstrumentable(classData: ClassData) =
        listOf("org.drinkless.", "ai.onnxruntime.", "com.google.").any { classData.className.startsWith(it) }

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
        val api = instrumentationContext.apiVersion.get()
        return object : ClassVisitor(api, nextClassVisitor) {
            override fun visitMethod(
                access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?
            ): MethodVisitor = object : MethodVisitor(api, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                override fun visitMethodInsn(opcode: Int, owner: String?, name: String?, descriptor: String?, isInterface: Boolean) {
                    val isLoad = owner == "java/lang/System" && name == "loadLibrary"
                    val target = if (isLoad) "com/beatraxus/app/utils/NativeRedirect" else owner
                    super.visitMethodInsn(opcode, target, name, descriptor, isInterface)
                }
            }
        }
    }
}

configure<ApplicationExtension> {
    namespace = "com.beatraxus.app"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.beatraxus.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 56
        versionName = "3.4.4.10-beta"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
        }

        // Missing keys no longer abort Gradle sync (fresh clone / Code on the Go). Last.fm features
        // just stay inactive until the keys are added to local.properties.
        val lastFmKey = localProperties.getProperty("LASTFM_API_KEY", "")
        val lastFmSecret = localProperties.getProperty("LASTFM_SECRET", "")
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastFmKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastFmSecret\"")

        val telegramApiId = localProperties.getProperty("TELEGRAM_API_ID", "0")
        val telegramApiHash = localProperties.getProperty("TELEGRAM_API_HASH", "")
        buildConfigField("String", "TELEGRAM_API_ID", "\"$telegramApiId\"")
        buildConfigField("String", "TELEGRAM_API_HASH", "\"$telegramApiHash\"")
        
        val paxsenixApiKey = localProperties.getProperty("PAXSENIX_API_KEY", "")
        buildConfigField("String", "PAXSENIX_API_KEY", "\"$paxsenixApiKey\"")

        val dropboxAppKey = localProperties.getProperty("DROPBOX_APP_KEY", "")
        buildConfigField("String", "DROPBOX_APP_KEY", "\"$dropboxAppKey\"")
        manifestPlaceholders["DROPBOX_APP_KEY"] = dropboxAppKey

        val boxClientId = localProperties.getProperty("BOX_CLIENT_ID", "")
        val boxClientSecret = localProperties.getProperty("BOX_CLIENT_SECRET", "")
        buildConfigField("String", "BOX_CLIENT_ID", "\"$boxClientId\"")
        buildConfigField("String", "BOX_CLIENT_SECRET", "\"$boxClientSecret\"")

        val googleClientId = localProperties.getProperty("GOOGLE_CLIENT_ID", "")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$googleClientId\"")

        val googleWebClientId = localProperties.getProperty("GOOGLE_WEB_CLIENT_ID", "")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")

        val tmdbApiKey = localProperties.getProperty("TMDB_API_KEY", "")
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbApiKey\"")
        // Optional TMDB-only reverse proxy (see tools/tmdb-proxy/worker.js) for ISPs that block TMDB. Empty = DoH/direct only.
        val tmdbProxyUrl = localProperties.getProperty("TMDB_PROXY_URL", "")
        buildConfigField("String", "TMDB_PROXY_URL", "\"$tmdbProxyUrl\"")

        val openSubtitlesApiKey = localProperties.getProperty("OPENSUBTITLES_API_KEY", "")
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"$openSubtitlesApiKey\"")

        // Optional: a Jamendo client ID (free, devportal.jamendo.com) built into the app. Leave it out of
        // local.properties and users enter their own ID when they add the Jamendo add-on.
        val jamendoClientId = localProperties.getProperty("JAMENDO_CLIENT_ID", "").trim()
        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"$jamendoClientId\"")

        val llmApiKey = localProperties.getProperty("LLM_API_KEY", "")
        val llmEndpoint = localProperties.getProperty("LLM_ENDPOINT", "https://api.openai.com/v1/chat/completions")
        val llmProvider = localProperties.getProperty("LLM_PROVIDER", "openai")
        val llmModel = localProperties.getProperty("LLM_MODEL", "gemini-2.0-flash")
        buildConfigField("String", "LLM_API_KEY", "\"$llmApiKey\"")
        buildConfigField("String", "LLM_ENDPOINT", "\"$llmEndpoint\"")
        buildConfigField("String", "LLM_PROVIDER", "\"$llmProvider\"")
        buildConfigField("String", "LLM_MODEL", "\"$llmModel\"")

        buildConfigField("String", "REMOTE_LIBS", "\"$remoteLibManifest\"")

        manifestPlaceholders["redirectSchemeName"] = "beatraxus"
        manifestPlaceholders["redirectHostName"] = "auth"
    }

    // Use the release keystore only if local.properties points to a real file. Otherwise (phone,
    // fresh clone) fall back to the auto-generated debug keystore so the APK still builds.
    val releaseStoreFile = localProperties.getProperty("RELEASE_STORE_FILE")
        ?.takeIf { it.isNotBlank() }
        ?.let { file(it) }
        ?.takeIf { it.exists() }
    val hasReleaseSigning = releaseStoreFile != null

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD")
                keyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            
            matchingFallbacks += listOf("debug", "release")
        }
        debug {
            isDebuggable = true
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            version = "3.31.0"
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            // Downloaded on first use (see RemoteNativeLib.kt).
            remoteLibNames.forEach { excludes += "**/$it" }
            // ffmpeg-kit and NextLib each ship the C++ runtime and FFmpeg native libraries.
            pickFirsts += "**/libc++_shared.so"
            pickFirsts += "**/libavcodec.so"
            pickFirsts += "**/libavformat.so"
            pickFirsts += "**/libavutil.so"
            pickFirsts += "**/libswresample.so"
            pickFirsts += "**/libswscale.so"
            pickFirsts += "**/libavfilter.so"
            pickFirsts += "**/libavdevice.so"
            pickFirsts += "**/libpostproc.so"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "META-INF/*.kotlin_module"
            // BouncyCastle data for algorithms the app does not use (Picnic signatures, cert path messages).
            excludes += "org/bouncycastle/pqc/**/*.properties"
            excludes += "org/bouncycastle/x509/*.properties"
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi"
        )
    }
}

androidComponents {
    onVariants { variant ->
        variant.instrumentation.transformClassesWith(NativeLoadRedirect::class.java, InstrumentationScope.ALL) {}
        variant.instrumentation.setAsmFramesComputationMode(FramesComputationMode.COPY_FRAMES)

        variant.outputs.forEach { output ->
            val appName = "Beatraxus"
            val variantName = variant.name
            val versionName = output.versionName.get()
            val abi = output.filters.find { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }?.identifier ?: "universal"
            
            (output as? com.android.build.api.variant.impl.VariantOutputImpl)?.let { impl ->
                impl.outputFileName.set("${appName}-${versionName}-${abi}-${variantName}.apk")
            }
        }
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    // Installs the baseline profiles (this app's and the ones Compose/Media3 ship) on first run, so the app is
    // precompiled instead of interpreted/JIT-compiled while it opens. Needed for sideloaded APKs, where the
    // Play Store does not do this.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("com.google.android.material:material:1.12.0")

    val lifecycleVersion = "2.8.7"
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-service:$lifecycleVersion")

    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.ui:ui-text-google-fonts")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")

    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.media:media:1.7.0")
    
    // 1.7.1 matches NextLib 1.7.1-0.9.0 below (NextLib is compiled against that exact Media3 line).
    val media3Version = "1.7.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-effect:$media3Version")
    // HLS (.m3u8) and DASH (.mpd) streams from add-ons (Stremio catalogs, media servers, radio).
    // DefaultMediaSourceFactory picks these up automatically when they are on the classpath.
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    // NextLib (the FFmpeg decoders behind Next Player): software VIDEO decoders (AV1/dav1d, HEVC, H.264, VP9, VP8)
    // plus AUDIO decoders (AC3, EAC3, DTS, MLP/TrueHD, ...). Replaces the Jellyfin audio-only extension, so a 4K
    // AV1 10-bit MKV still plays on phones without a hardware AV1 decoder, like MX Player's software decoder.
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.7.1-0.9.0")

    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-video:2.6.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    val retrofitVersion = "2.9.0"
    implementation("com.squareup.retrofit2:retrofit:$retrofitVersion")
    implementation("com.squareup.retrofit2:converter-gson:$retrofitVersion")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Play Together: free peer-to-peer song transfer (WebRTC data channel)
    implementation(webrtcCoordinate)
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    implementation("com.airbnb.android:lottie-compose:6.3.0")
    implementation("sh.calvin.reorderable:reorderable:2.3.2")

    val roomVersion = "2.7.0-alpha11"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.security:security-crypto:1.1.0")

    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.core:core-splashscreen:1.0.1")

    implementation(files("libs/ffmpeg-kit-full-gpl-6.0-2.aar"))
    implementation("com.arthenica:smart-exception-java:0.2.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    // Android's org.json is stubbed in local unit tests; use the real implementation instead.
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    implementation("com.google.android.gms:play-services-cast-framework:21.4.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    // Play Together: same-place song transfer (Bluetooth / Wi-Fi Direct)
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
    
    // ONNX Runtime Mobile for AI inference
    implementation(onnxCoordinate)

    // Offline translation of auto subtitles (speech itself is recognised by whisper.cpp, see src/main/cpp/whisper).
    implementation(translateCoordinate)

    implementation("com.google.apis:google-api-services-drive:v3-rev20240903-2.0.0") {
        exclude(group = "org.apache.httpcomponents")
    }
    implementation("com.google.api-client:google-api-client-android:2.5.0")
    implementation("com.google.http-client:google-http-client-android:1.45.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation(tdlibCoordinate)

    // Dropbox
    implementation("com.dropbox.core:dropbox-core-sdk:8.0.1")
    implementation("com.dropbox.core:dropbox-android-sdk:8.0.1")

    // Box
    implementation("com.box:box-android-sdk:5.0.0")

    // Nextcloud (WebDAV) — no vendor SDK needed, use Sardine (pure WebDAV client)
    implementation("com.github.thegrizzlylabs:sardine-android:0.8")

    // SMB/CIFS
    implementation("com.hierynomus:smbj:0.13.0")

    // FTP/SFTP
    implementation("commons-net:commons-net:3.11.1")       // FTP
    implementation("com.hierynomus:sshj:0.38.0")           // SFTP (SSH-based)
    
    configurations.all {
        exclude(group = "xpp3", module = "xpp3")
        exclude(group = "xmlpull", module = "xmlpull")
    }
}
