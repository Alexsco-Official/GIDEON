// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application") version "8.1.1" apply false
    id("com.android.library") version "8.1.1" apply false
    id("org.jetbrains.kotlin.android") version "1.8.21" apply false
    // Added for the workspace event system — version pinned to match
    // the Kotlin plugin above exactly. If you ever bump Kotlin, this
    // must move with it or the module-level apply below breaks.
    id("org.jetbrains.kotlin.plugin.serialization") version "1.8.21" apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}
