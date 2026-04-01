package com.appcloner.domain.pipeline

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApkExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Copies the source APK to a working directory in cacheDir.
     * Returns the working directory containing the copied APK.
     *
     * For split APKs, copies all splits into the working directory.
     */
    fun extractApk(apkPath: String, splitPaths: Array<String>?): File {
        val workDir = File(context.cacheDir, "cloned_apks/${UUID.randomUUID()}")
        workDir.mkdirs()

        // Copy base APK
        val sourceFile = File(apkPath)
        val destFile = File(workDir, "base.apk")

        FileInputStream(sourceFile).use { input ->
            FileOutputStream(destFile).use { output ->
                val buffer = ByteArray(65536) // 64KB chunks for large APKs
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                }
            }
        }

        // Copy split APKs if present
        splitPaths?.forEachIndexed { index, splitPath ->
            val splitSource = File(splitPath)
            val splitDest = File(workDir, "split_$index.apk")

            FileInputStream(splitSource).use { input ->
                FileOutputStream(splitDest).use { output ->
                    val buffer = ByteArray(65536)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                }
            }
        }

        return workDir
    }

    /**
     * Cleans up the working directory after the pipeline completes.
     */
    fun cleanup(workDir: File) {
        workDir.deleteRecursively()
    }
}
