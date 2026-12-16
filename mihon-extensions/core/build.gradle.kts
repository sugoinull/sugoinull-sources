plugins {
    id("com.android.library")
}

android {
    compileSdk = 34
    namespace = "eu.kanade.tachiyomi.extension.core"

    defaultConfig {
        minSdk = 21
    }

    sourceSets {
        named("main") {
            manifest.srcFile("AndroidManifest.xml")
            res.setSrcDirs(listOf("res"))
        }
    }

    libraryVariants.all {
        generateBuildConfigProvider?.configure {
            enabled = false
        }
    }
}
