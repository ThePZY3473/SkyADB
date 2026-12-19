plugins { alias(libs.plugins.android.library) }

android {
    namespace = "io.github.rhythmcache.fastboot"
    compileSdk = 37
    defaultConfig { minSdk = 24 }
    compileOptions {
        // CI 目前使用 JDK 17，Kotlin 源码未使用 Java 21 API。
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { implementation(libs.kotlinx.coroutines.android) }
dependencies { testImplementation(libs.junit) }
