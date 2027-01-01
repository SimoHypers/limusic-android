package com.simohypers.limusic.data.listentogether

import java.io.File

/** How this device appears in the desktop's device list. */
expect fun deviceName(): String

/** Milliseconds since boot, deep sleep included. */
expect fun elapsedRealtime(): Long

/** The app's own folder that no backup takes. */
expect fun noBackupDir(): File
