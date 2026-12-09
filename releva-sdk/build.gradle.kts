import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
}

android {
    namespace = "ai.releva.sdk"
    compileSdk = 35

    defaultConfig {
        minSdk = 24

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    testOptions {
        targetSdk = 35
        unitTests {
            // StoryViewerActivityTest builds a real AppCompatActivity under Robolectric,
            // which needs the merged manifest and AppCompat's own theme resources; without
            // this, Robolectric falls back to bare AOSP resources and every setContentView
            // call throws.
            isIncludeAndroidResources = true
        }
    }

    lint {
        targetSdk = 35
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

// Host apps build this module from source with their own Kotlin plugin, and KGP 2.3 rejects
// `android { kotlinOptions { } }`. Keep the target in step with `compileOptions` above.
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_1_8)
    }
}

dependencies {
    // Kotlin
    implementation("org.jetbrains.kotlin:kotlin-stdlib:1.9.20")
    // firebase-common, via firebase-messaging below, has an api edge on
    // kotlinx-coroutines-play-services 1.10.2, so core resolves to 1.10.2 whatever is declared
    // here; -test links against core's internals and is supported only at the matching version.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // AndroidX
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.lifecycle:lifecycle-process:2.6.2")
    // BannerDisplayManager uses ViewModelProvider directly, so this is declared rather than
    // taken from appcompat's and fragment's transitive edge on it. Same version as the
    // lifecycle artifacts above; it was already on the compile classpath.
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.6.2")
    implementation("androidx.fragment:fragment-ktx:1.6.2")
    implementation("com.google.android.material:material:1.11.0")

    // Networking
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Firebase (optional - for push notifications). 26.0.2 is what Firebase Android BoM 35.2.0
    // resolves firebase-messaging to.
    compileOnly("com.google.firebase:firebase-messaging:26.0.2")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.11.1")
    // Firebase Messaging is compileOnly for consumers, but the FCM service's own tests
    // need RemoteMessage on the test classpath to drive onMessageReceived.
    testImplementation("com.google.firebase:firebase-messaging:26.0.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}

publishing {
    publications {
        create<MavenPublication>("release") {
            groupId = "ai.releva"
            artifactId = "releva-sdk"
            version = "1.10.0"

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}
