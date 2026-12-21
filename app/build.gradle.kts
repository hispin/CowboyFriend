plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    //the check of the size of the code (a function, a class), run by ./gradlew check; see config/detekt/detekt.yml
    alias(libs.plugins.detekt)
    id("com.google.gms.google-services")
    //TODO make general kotlin_version
    kotlin("plugin.serialization") version "1.9.0"
}



android {
    namespace="com.israel.cowboyfriend"
    compileSdk=36

    defaultConfig {
        applicationId="com.israel.cowboyfriend"
        minSdk=26
        targetSdk=36
        versionCode=13
        versionName="13.0"

        testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner"
    }


    buildTypes {
        release {
            isMinifyEnabled=false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        //the build that is sent to the testers by Firebase App Distribution (cattleBeta, sheepBeta): the release build, and the code that checks for a
        //newer version and installs it (see the dependencies). NOT for Google Play, which does not allow an app to update itself
        create("beta") {
            initWith(getByName("release"))
        }
    }
    //one app for every species, from the same code. what differs is in app/src/cattle and app/src/sheep (the values of the species in Species.kt, and in
    //sheep also the texts, colors, icons and graphics); everything else is shared, in app/src/main
    flavorDimensions += "species"
    productFlavors {
        //the cattle app, as it was: the package, the version and the resources of defaultConfig and of main
        create("cattle") {
            dimension="species"
            //the variant that Android Studio opens with
            isDefault=true
        }
        //the sheep app: its own package (so it is installed next to the cattle app and has its own listing in the store) and its own versions
        create("sheep") {
            dimension="species"
            applicationId="com.israel.cowboyfriend.sheep"
            versionCode=5
            versionName="5.0"
        }
    }

    compileOptions {
        sourceCompatibility=JavaVersion.VERSION_11
        targetCompatibility=JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget="11"
    }
    buildFeatures {
        viewBinding=true
    }
//    buildFeatures {
//        compose=true
//    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    //implementation(libs.firebase.common.ktx)
    //only the cattle app, and the code does not use it
    "cattleImplementation"(libs.firebase.firestore)
    //the check for a newer version in the settings (Firebase App Distribution): the calls are in every build, the code that does the work is only in
    //the beta build; in the other builds a call answers "not implemented"
    implementation("com.google.firebase:firebase-appdistribution-api:16.0.0-beta21")
    "betaImplementation"("com.google.firebase:firebase-appdistribution:16.0.0-beta21")
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.runtime)
    implementation(libs.play.services.location)
    testImplementation(libs.junit)
    //the json classes of Android are not in the unit tests of the computer: the offline tests (CowJson, LocalSummary) need these
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    implementation(libs.circleimageview)


    ///////supbase libraries
    // Core Supabase BOM (Bill of Materials)
    implementation(platform(libs.bom))
    implementation(libs.postgrest.kt)

    // Add specific modules you need
    implementation(libs.supabase.postgrest.kt)
    implementation(libs.auth.kt)
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")

    implementation(libs.ktor.client.okhttp)
    /////////////////

    //implementation(libs.ktor.client.android)
    implementation("javax.inject:javax.inject:1@jar")
    //implementation("androidx.hilt:hilt-navigation-compose:1.3.0")
    implementation("androidx.hilt:hilt-lifecycle-viewmodel-compose:1.3.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")

    //Image Processing
    implementation("com.github.bumptech.glide:glide:5.0.7")

    //map box
    implementation("com.mapbox.maps:android-ndk27:11.14.4")
    implementation("com.mapbox.mapboxsdk:mapbox-sdk-geojson:6.9.0")
    implementation("com.google.android.gms:play-services-maps:20.0.0")

    implementation("androidx.viewpager2:viewpager2:1.1.0")
    //pull down on the list of the cows to read it again
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("com.google.android.material:material:1.14.0")

    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0") // Use the latest version

    implementation("androidx.media3:media3-exoplayer:1.9.2")
    implementation("androidx.media3:media3-ui:1.9.2")
    implementation("androidx.media3:media3-exoplayer-dash:1.9.2")

    //offline: sends the changes that were made without a network when the network comes back, also when the app is closed
    implementation("androidx.work:work-runtime-ktx:2.10.1")

}

//google-services.json in app/ knows the cattle app only. the sheep app is in its own Firebase project: its file is src/sheep/google-services.json,
//and while it is not there the step is off for the sheep variants (the app builds, only the check for updates does not work)
val sheepFirebaseFile = file("src/sheep/google-services.json")
tasks.matching { it.name.startsWith("processSheep") && it.name.endsWith("GoogleServices") }.configureEach { enabled = sheepFirebaseFile.exists() }

// ----- the check of the size of the code (run by ./gradlew check) -----

//detekt: a function up to 80 lines and a class up to 40 functions (config/detekt/detekt.yml). what is bigger today is in the baseline and does not fail the build
detekt {
    buildUponDefaultConfig = false
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline = file("detekt-baseline.xml")
    source.setFrom("src/main/java")
    parallel = true
}

//the length of a file: up to 600 lines. detekt has no rule for it, so this task counts the lines. the files that are bigger today are in
//config/file-length-baseline.txt with their size today ("path=lines"): such a file fails the build when it grows, a new big file fails at once
val maxFileLines = 600
val checkFileLength = tasks.register("checkFileLength") {
    group = "verification"
    description = "Fails when a source file has more than $maxFileLines lines (the files of config/file-length-baseline.txt may not grow)"
    val sourceFiles = fileTree("src/main") { include("**/*.kt", "**/*.java") }
    val baselineFile = rootProject.file("config/file-length-baseline.txt")
    val projectPath = projectDir
    inputs.files(sourceFiles)
    inputs.files(baselineFile)
    doLast {
        //"path=lines" of the files that were too big when the check was added (the lines that start with # are notes)
        val allowed = HashMap<String, Int>()
        if (baselineFile.exists()) {
            baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                val parts = line.split("=")
                if (parts.size == 2) allowed[parts[0].trim()] = parts[1].trim().toInt()
            }
        }
        val problems = ArrayList<String>()
        sourceFiles.forEach { file ->
            val lines = file.useLines { it.count() }
            if (lines <= maxFileLines) return@forEach
            val path = file.relativeTo(projectPath).invariantSeparatorsPath
            val limit = allowed[path]
            when {
                limit == null -> problems.add("$path has $lines lines (the limit is $maxFileLines): split it")
                lines > limit -> problems.add("$path grew to $lines lines (it had $limit when the check was added, the limit is $maxFileLines): split it, do not add to it")
            }
        }
        if (problems.isNotEmpty()) throw GradleException(problems.joinToString("\n", "Files that are too long:\n"))
    }
}
tasks.named("check") { dependsOn(checkFileLength) }