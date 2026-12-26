plugins {
    alias(libs.plugins.template.android.feature)
}

android {
    namespace = "com.vgl.draw.animation.feature.editor"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:lessons"))
    implementation(project(":core:project"))
}
