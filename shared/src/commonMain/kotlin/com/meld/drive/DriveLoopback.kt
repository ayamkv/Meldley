package com.meld.drive

interface DriveLoopbackSession {
    val redirectUri: String

    suspend fun awaitCode(
        expectedState: String,
        timeoutMs: Long = 180_000L,
    ): String

    fun close()
}

expect fun startDriveLoopbackServer(): DriveLoopbackSession?
