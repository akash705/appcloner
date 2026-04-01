package com.appcloner.data.model

sealed class CloningProgress {
    data object Extracting : CloningProgress()
    data object Patching : CloningProgress()
    data object Signing : CloningProgress()
    data object Installing : CloningProgress()
    data object Complete : CloningProgress()
    data class Failed(val error: String) : CloningProgress()

    val progressPercent: Int
        get() = when (this) {
            is Extracting -> 10
            is Patching -> 35
            is Signing -> 60
            is Installing -> 85
            is Complete -> 100
            is Failed -> 0
        }

    val stepLabel: String
        get() = when (this) {
            is Extracting -> "Extracting APK..."
            is Patching -> "Patching manifest..."
            is Signing -> "Signing APK..."
            is Installing -> "Installing clone..."
            is Complete -> "Clone installed!"
            is Failed -> "Failed: $error"
        }
}

sealed class InstallResult {
    data object Success : InstallResult()
    data class PendingUserAction(val confirmIntent: android.content.Intent) : InstallResult()
    data class Failure(val status: Int, val message: String?) : InstallResult()
}
