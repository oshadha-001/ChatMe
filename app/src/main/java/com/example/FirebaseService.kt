package com.example

import android.util.Log
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object FirebaseService {
    private const val TAG = "FirebaseService"
    const val BASE_URL = "https://chatme-d6416-default-rtdb.asia-southeast1.firebasedatabase.app/"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaTypeOrNull()

    // Retrieve messages for a given room (e.g. "global" or direct message channel)
    fun getMessages(roomId: String, encryptionKey: String): List<Message> {
        if (roomId.isBlank()) return emptyList()
        val url = "$BASE_URL/rooms/$roomId/messages.json?limitToLast=40"
        val request = Request.Builder().url(url).get().build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e(TAG, "Failed to get messages: ${response.code}")
                    return emptyList()
                }
                val bodyStr = response.body?.string() ?: return emptyList()
                if (bodyStr == "null" || bodyStr.trim().isEmpty()) {
                    return emptyList()
                }

                val messagesList = mutableListOf<Message>()
                val jsonObject = JSONObject(bodyStr)
                val keys = jsonObject.keys()

                while (keys.hasNext()) {
                    val id = keys.next()
                    val msgJson = jsonObject.getJSONObject(id)
                    val senderId = msgJson.optString("senderId", "")
                    val senderName = msgJson.optString("senderName", "Anonymous")
                    val ciphertext = msgJson.optString("ciphertext", "")
                    val iv = msgJson.optString("iv", "")
                    val timestamp = msgJson.optLong("timestamp", 0L)
                    val mediaType = msgJson.optString("mediaType", "").let { if (it.isEmpty()) null else it }
                    val mediaData = msgJson.optString("mediaData", "").let { if (it.isEmpty()) null else it }

                    // Decrypt E2E
                    val decryptedText = if (ciphertext.isNotEmpty() && iv.isNotEmpty()) {
                        CryptoUtils.decrypt(ciphertext, iv, encryptionKey)
                    } else {
                        ""
                    }

                    messagesList.add(
                        Message(
                            id = id,
                            senderId = senderId,
                            senderName = senderName,
                            ciphertext = ciphertext,
                            iv = iv,
                            timestamp = timestamp,
                            mediaType = mediaType,
                            mediaData = mediaData,
                            decryptedText = decryptedText,
                            isE2EVerified = ciphertext.isNotEmpty()
                        )
                    )
                }

                // Sort by timestamp
                messagesList.sortBy { it.timestamp }
                return messagesList
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error fetching messages: ${e.message}", e)
            return emptyList()
        }
    }

    // Sends an encrypted message to the specific room
    fun sendMessage(
        roomId: String,
        senderId: String,
        senderName: String,
        plainText: String,
        encryptionKey: String,
        mediaType: String? = null,
        mediaData: String? = null
    ): Boolean {
        if (roomId.isBlank()) return false
        // 1. Encrypt first
        val encrypted = CryptoUtils.encrypt(plainText, encryptionKey)
        
        // 2. Build JSON
        val msgJson = JSONObject().apply {
            put("senderId", senderId)
            put("senderName", senderName)
            put("ciphertext", encrypted.ciphertext)
            put("iv", encrypted.iv)
            put("timestamp", System.currentTimeMillis())
            put("mediaType", mediaType ?: "")
            put("mediaData", mediaData ?: "")
        }

        val url = "$BASE_URL/rooms/$roomId/messages.json"
        val body = msgJson.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder().url(url).post(body).build()

        return try {
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error sending message: ${e.message}", e)
            false
        }
    }

    // Check calling signal node for a user
    fun checkCallSignal(userId: String): CallSignal? {
        if (userId.isBlank()) return null
        val url = "$BASE_URL/calls/$userId.json"
        val request = Request.Builder().url(url).get().build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyStr = response.body?.string() ?: return null
                if (bodyStr == "null" || bodyStr.trim().isEmpty()) {
                    return null
                }

                val obj = JSONObject(bodyStr)
                val status = obj.optString("status", "idle")
                if (status == "idle" || status == "ended" || status == "declined") {
                    return null
                }

                return CallSignal(
                    id = userId,
                    status = status,
                    callerId = obj.optString("callerId", ""),
                    callerName = obj.optString("callerName", ""),
                    receiverId = obj.optString("receiverId", ""),
                    receiverName = obj.optString("receiverName", ""),
                    channelId = obj.optString("channelId", ""),
                    encryptionKeyHash = obj.optString("encryptionKeyHash", ""),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            }
        } catch (e: Throwable) {
            Log.v(TAG, "Error checking call signal: ${e.message}")
            return null
        }
    }

    // Put outgoing call signals
    fun initiateCall(
        targetUserId: String,
        callerId: String,
        callerName: String,
        receiverName: String,
        encryptionKeyHash: String
    ): Boolean {
        if (targetUserId.isBlank()) return false
        val payload = JSONObject().apply {
            put("status", "ringing")
            put("callerId", callerId)
            put("callerName", callerName)
            put("receiverId", targetUserId)
            put("receiverName", receiverName)
            put("channelId", "sec_ch_" + System.currentTimeMillis() % 10000)
            put("encryptionKeyHash", encryptionKeyHash)
            put("timestamp", System.currentTimeMillis())
        }

        // We set signals on BOTH the caller and receiver paths, ensuring fast peer states!
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        
        // Push signaling records to both nodes
        val reqReceiver = Request.Builder().url("$BASE_URL/calls/$targetUserId.json").put(body).build()
        val reqCaller = Request.Builder().url("$BASE_URL/calls/$callerId.json").put(body).build()

        return try {
            client.newCall(reqReceiver).execute().use { res1 ->
                client.newCall(reqCaller).execute().use { res2 ->
                    res1.isSuccessful && res2.isSuccessful
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error initiating call: ${e.message}")
            false
        }
    }

    // Set call status (e.g. user accepted/declined/ended)
    fun setCallStatus(userId: String, status: String): Boolean {
        if (userId.isBlank()) return false
        val payload = JSONObject().apply {
            put("status", status)
        }
        val url = "$BASE_URL/calls/$userId.json"
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder().url(url).patch(body).build()

        return try {
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error setting call status: ${e.message}")
            false
        }
    }

    // Completely clear call signals to revert back to IDLE
    fun clearCallSignal(userId: String): Boolean {
        if (userId.isBlank()) return false
        val url = "$BASE_URL/calls/$userId.json"
        val request = Request.Builder().url(url).delete().build()

        return try {
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error clearing call signal: ${e.message}")
            false
        }
    }
}
