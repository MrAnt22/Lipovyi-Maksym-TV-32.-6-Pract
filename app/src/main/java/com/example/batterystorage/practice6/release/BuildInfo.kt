package com.example.batterystorage.practice6.release

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.batterystorage.BuildConfig
import java.io.File
import java.security.MessageDigest

/** Відомості про поточну збірку — для перевірки релізу прямо на пристрої. */
data class BuildInfo(
    val applicationId: String,
    val versionName: String,
    val versionCode: Long,
    val buildType: String,
    val flavor: String,
    val debuggable: Boolean,
    val minified: Boolean,
    val minSdk: Int,
    val targetSdk: Int,
    val device: String,
    val androidVersion: String,
    val apkBytes: Long,
    val signerSha256: String?,
    val installer: String?,
    /** Ім’я цього класу під час виконання: у release-збірці R8 перейменовує його (обфускація). */
    val runtimeClassName: String
) {
    val obfuscated: Boolean get() = !runtimeClassName.startsWith("com.example.batterystorage.practice6.release")

    companion object {
        fun read(context: Context): BuildInfo {
            val pm = context.packageManager
            val pkg = context.packageName
            @Suppress("DEPRECATION")
            val pi = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            else pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            val certs = if (Build.VERSION.SDK_INT >= 28) pi.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
            else @Suppress("DEPRECATION") pi.signatures?.map { it.toByteArray() }
            val ai = context.applicationInfo
            @Suppress("DEPRECATION")
            val installer = runCatching {
                if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName else pm.getInstallerPackageName(pkg)
            }.getOrNull()
            return BuildInfo(
                applicationId = pkg,
                versionName = BuildConfig.VERSION_NAME,
                versionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong(),
                buildType = BuildConfig.BUILD_TYPE,
                flavor = BuildConfig.FLAVOR,
                debuggable = ai.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
                minified = BuildConfig.MINIFIED,
                minSdk = if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else 0,
                targetSdk = ai.targetSdkVersion,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                apkBytes = File(ai.sourceDir).length(),
                signerSha256 = certs?.firstOrNull()?.let(::sha256),
                installer = installer,
                runtimeClassName = BuildInfo::class.java.name
            )
        }

        /** SHA-256 відбиток сертифіката у форматі AA:BB:… (так його показує keytool і Play Console). */
        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
    }
}
