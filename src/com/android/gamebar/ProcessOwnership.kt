package com.android.gamebar

object ProcessOwnership {
    fun belongsTo(packageName: String, processName: String, packages: List<String>): Boolean =
        if (packages.isNotEmpty()) packageName in packages
        else processName == packageName || processName.startsWith("$packageName:")
}
