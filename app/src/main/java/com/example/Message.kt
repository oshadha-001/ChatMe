package com.example

data class Message(
    val id: String,
    val senderId: String,
    val senderName: String,
    val ciphertext: String,
    val iv: String,
    val timestamp: Long,
    val mediaType: String?, // "image" / "video" / null
    val mediaData: String?, // Base64 encoded media or thumbnail path
    val decryptedText: String,
    val isE2EVerified: Boolean = true
)
