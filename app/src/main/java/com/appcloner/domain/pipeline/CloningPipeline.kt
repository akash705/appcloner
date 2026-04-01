package com.appcloner.domain.pipeline

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.appcloner.data.model.CloningProgress
import com.appcloner.data.model.InstalledApp
import com.appcloner.util.PackageNameGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import com.appcloner.data.model.InstallResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloningPipeline @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apkExtractor: ApkExtractor,
    private val manifestPatcher: ManifestPatcher,
    private val apkSigner: ApkSigner,
    private val apkInstaller: ApkInstaller,
    private val packageNameGenerator: PackageNameGenerator
) {
    companion object {
        private const val TAG = "CloningPipeline"
    }

    var lastClonePackageName: String? = null
        private set

    fun clone(
        app: InstalledApp,
        existingClonePackages: Set<String>,
        customLabel: String? = null
    ): Flow<CloningProgress> = flow {
        var workDir: File? = null

        try {
            val clonePackage = packageNameGenerator.generateClonePackageName(
                app.packageName,
                existingClonePackages
            )
            lastClonePackageName = clonePackage
            Log.d(TAG, "Cloning ${app.packageName} -> $clonePackage")

            // Step 1: Extract APK(s)
            emit(CloningProgress.Extracting)
            val splitPaths = getSplitPaths(app.packageName)
            Log.d(TAG, "Split APKs: ${splitPaths?.size ?: 0}")
            workDir = apkExtractor.extractApk(app.apkPath, splitPaths)

            // Step 2: Patch all manifests (base + splits)
            emit(CloningProgress.Patching)
            val patchedApks = manifestPatcher.patchAllApks(workDir, app.packageName, clonePackage, customLabel)
            Log.d(TAG, "Patched ${patchedApks.size} APK(s)")

            // Step 3: Sign all APKs
            emit(CloningProgress.Signing)
            val signedApks = apkSigner.signAllApks(patchedApks, workDir)
            Log.d(TAG, "Signed ${signedApks.size} APK(s)")

            // Step 4: Install all APKs in one session
            emit(CloningProgress.Installing)
            apkInstaller.installApks(signedApks)

            // Wait for install result from InstallReceiver OR poll for package
            // Race: either we get a result callback or we detect the package is installed
            var finalResult: String? = null // null = success, non-null = error

            coroutineScope {
                val resultJob = async {
                    // Listen for InstallReceiver callback
                    withTimeoutOrNull(60_000) {
                        ApkInstaller.pendingResults.first()
                    }
                }

                val pollJob = async {
                    // Also poll for package installation
                    for (i in 1..30) {
                        delay(2000)
                        if (isPackageInstalled(clonePackage)) return@async true
                    }
                    false
                }

                // Wait for whichever finishes first
                val installResult = resultJob.await()
                val polledInstalled = if (pollJob.isCompleted) pollJob.await() else false

                when {
                    installResult is InstallResult.Success || polledInstalled -> {
                        finalResult = null // success
                    }
                    installResult is InstallResult.Failure -> {
                        finalResult = installResult.message ?: "Installation failed."
                    }
                    else -> {
                        // Check one more time
                        if (!isPackageInstalled(clonePackage)) {
                            finalResult = "Installation timed out. Did you tap 'Install' on the system prompt?"
                        }
                    }
                }

                pollJob.cancel()
                resultJob.cancel()
            }

            if (finalResult == null) {
                Log.d(TAG, "Clone $clonePackage installed successfully!")
                emit(CloningProgress.Complete)
            } else {
                Log.e(TAG, "Clone failed: $finalResult")
                emit(CloningProgress.Failed(finalResult!!))
            }

        } catch (e: Exception) {
            Log.e(TAG, "Cloning failed", e)
            emit(CloningProgress.Failed(e.message ?: "Unknown error"))
        } finally {
            workDir?.let { apkExtractor.cleanup(it) }
        }
    }.flowOn(Dispatchers.IO)

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun getSplitPaths(packageName: String): Array<String>? {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            appInfo.splitSourceDirs
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
