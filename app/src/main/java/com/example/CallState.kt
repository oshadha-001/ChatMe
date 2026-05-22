package com.example

enum class CallStatus {
    IDLE,
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTED
}

data class CallSignal(
    val id: String = "", // recipient or caller key
    val status: String = "idle", // "ringing", "connected", "ended", "declined"
    val callerId: String = "",
    val callerName: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val channelId: String = "",
    val encryptionKeyHash: String = "",
    val timestamp: Long = 0L
)
