plugins {
    alias(libs.plugins.template.android.feature)
}

android {
    namespace = "com.vgl.draw.animation.feature.lessons"
}

dependencies {
    implementation(project(":core:lessons"))
    implementation(project(":core:project"))
}
