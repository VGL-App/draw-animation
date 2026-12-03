plugins {
    alias(libs.plugins.template.android.feature)
}

android {
    namespace = "com.vgl.draw.animation.feature.onboarding"
}

dependencies {
    implementation(project(":core:data"))
}
