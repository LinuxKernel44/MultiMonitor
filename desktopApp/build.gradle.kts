import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

kotlin { jvmToolchain(17) }

compose.desktop {
    application {
        mainClass = "app.multimonitor.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.AppImage)
            packageName = "multimonitor"
            packageVersion = "0.1.0"
            description = "Monitor and control your servers over WireGuard"
            vendor = "LinuxKernel44"
            linux { debMaintainer = "linuxkernel44@users.noreply.github.com"; menuGroup = "Network"; appCategory = "Network" }
            windows { menuGroup = "MultiMonitor"; upgradeUuid = "6f1d3e72-5a4b-4c1e-9d0a-2b7c8e4f1a90"; perUserInstall = true; shortcut = true }
        }
        buildTypes.release.proguard { isEnabled = false }
    }
}
