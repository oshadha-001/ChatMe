package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.internal.format
import java.io.ByteArrayOutputStream
import java.io.InputStream

enum class AuthState {
    WELCOME,
    PHONE_INPUT,
    OTP_VERIFICATION,
    PROFILE_SETUP,
    AUTHENTICATED
}

data class SimUser(
    val id: String,
    val name: String,
    val phone: String
)

class ChatMeViewModel(application: Application) : AndroidViewModel(application) {
    private val database = ChatDatabase.getDatabase(application)
    private val repository = ChatRepository(database.chatDao())

    private val prefs = application.getSharedPreferences("chatme_prefs", Context.MODE_PRIVATE)

    val authState = MutableStateFlow(AuthState.WELCOME)
    val tempPhone = MutableStateFlow("")
    val tempCountry = MutableStateFlow("United States (+1)")
    val tempUserName = MutableStateFlow("")
    val generatedOtp = MutableStateFlow("")
    val otpInput = MutableStateFlow("")
    val verificationError = MutableStateFlow<String?>(null)
    val isSendingOtp = MutableStateFlow(false)

    // Users and Switchable identities so user can easily simulate chat exchanges in single emulator
    val myUserOptions = listOf(
        SimUser("user_alice", "Alice (SecOps)", "+1 (202) 555-0143"),
        SimUser("user_bob", "Bob (Network)", "+44 (791) 112-3456"),
        SimUser("user_emily", "Emily (Product)", "+65 8123 4567"),
        SimUser("user_tester", "Tester Device", "+94 (77) 123-4567")
    )
    
    val currentUserId = MutableStateFlow("user_alice")
    val currentUserName = MutableStateFlow("Alice (SecOps)")

    // Selection Contacts
    val contactsList = repository.allContacts
    val activeChatContact = MutableStateFlow<UserContact?>(null)

    // Message list
    private val _activeRoomMessages = MutableStateFlow<List<Message>>(emptyList())
    val activeRoomMessages: StateFlow<List<Message>> = _activeRoomMessages

    // Call Engine States
    val callState = MutableStateFlow(CallStatus.IDLE)
    val activeCall = MutableStateFlow<CallSignal?>(null)

    // Data-Usage Monitor Stats (Estimating data payload transfer)
    val bytesTransferred = MutableStateFlow(0L)
    val dataRateKbps = MutableStateFlow(0.0)

    // Custom In-App Banner Notifications
    val inAppNotification = MutableStateFlow<InAppNotificationPayload?>(null)

    // Jobs for background sync
    private var syncJob: Job? = null
    private var callObserveJob: Job? = null
    private var statsSimulationJob: Job? = null

    init {
        val savedPhone = prefs.getString("user_phone", null)
        val savedName = prefs.getString("user_name", null)
        if (savedPhone != null && savedName != null) {
            val formattedUserId = "user_" + savedPhone.replace("[^a-zA-Z0-9]".toRegex(), "")
            currentUserId.value = formattedUserId
            currentUserName.value = savedName
            tempPhone.value = savedPhone
            tempUserName.value = savedName
            authState.value = AuthState.AUTHENTICATED
        } else {
            authState.value = AuthState.WELCOME
        }

        // Create Notification Channel for System notifications
        createNotificationChannel()
        // Pre-populate core encrypted rooms
        viewModelScope.launch(Dispatchers.IO) {
            setupDemoContacts()
        }

        // Start checking call signals continuously in background
        startCallPresencesObserver()

        // Sync active chats whenever chosen contact or identity changes
        viewModelScope.launch {
            activeChatContact.collectLatest { contact ->
                if (contact != null) {
                    startMessageSyncLoop(contact.id, contact.encryptionKey)
                } else {
                    syncJob?.cancel()
                    _activeRoomMessages.value = emptyList()
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "ChatMe Secure Alerts"
            val descriptionText = "End-to-end encrypted notification updates"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel("chatme_alerts", name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getApplication<Application>().getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private suspend fun setupDemoContacts() {
        val list = listOf(
            UserContact("sec_global_v2", "Global HQ Secret", 0, "Online", "System ready.", "key_global_256_bit", "System HQ"),
            UserContact("user_alice", "Alice (SecOps)", 1, "Online", "Secure channel ready", "key_alice_secure_2026", "+1 (202) 555-0143"),
            UserContact("user_bob", "Bob (Network)", 2, "Offline", "Awaiting cipher update", "key_bob_secret_tunnel", "+44 (791) 112-3456"),
            UserContact("user_emily", "Emily (Product)", 3, "Away", "Standard chat open", "key_emily_product_e2e_prod", "+65 8123 4567")
        )
        for (contact in list) {
            repository.insertContact(contact)
        }
        // Select Global group by default
        activeChatContact.value = list[0]
    }

    // Switch Identity for quick multi-client tests inside the developer emulator
    fun switchIdentity(userId: String) {
        val userName = myUserOptions.find { it.id == userId }?.name ?: "User"
        currentUserId.value = userId
        currentUserName.value = userName

        // Toggle active contact so it doesn't collide with self
        val currentContact = activeChatContact.value
        if (currentContact != null && currentContact.id == userId) {
            // Pick global or another
            activeChatContact.value = UserContact("sec_global_v2", "Global HQ Secret", 0, "Online", "System ready.", "key_global_256_bit", "System HQ")
        }

        // Restart call presence on the new identity
        startCallPresencesObserver()
    }

    private fun startCallPresencesObserver() {
        callObserveJob?.cancel()
        callObserveJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val myId = currentUserId.value
                if (myId.isNotEmpty()) {
                    val call = FirebaseService.checkCallSignal(myId)
                    addNetworkStatsBytes(180) // signaling headers size
                    if (call != null) {
                        if (callState.value == CallStatus.IDLE) {
                            activeCall.value = call
                            callState.value = CallStatus.RINGING_INCOMING
                            // Start custom physical vibration/sound simulation
                            CallAudio_startRinging()
                        }
                    } else {
                        if (callState.value == CallStatus.RINGING_INCOMING || callState.value == CallStatus.CONNECTED) {
                            // Call hung up by the caller
                            cleanupActiveCallAndStates()
                        }
                    }
                }
                delay(1500) // Poll signaling every 1.5 seconds for instant call alerts
            }
        }
    }

    private fun startMessageSyncLoop(roomId: String, key: String) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val fbMessages = FirebaseService.getMessages(roomId, key)
                addNetworkStatsBytes((fbMessages.size * 250).toLong() + 120) // estimated JSON sizes

                if (fbMessages.isNotEmpty()) {
                    // Check for new messages in background for notification alerts
                    val currentList = _activeRoomMessages.value
                    if (currentList.isNotEmpty()) {
                        val latestReceived = fbMessages.last()
                        val latestCurrent = currentList.last()
                        if (latestReceived.timestamp > latestCurrent.timestamp && latestReceived.senderId != currentUserId.value) {
                            // Trigger dual notifications (System toast + In-App visual banner)
                            triggerDualNotification(latestReceived, roomId)
                        }
                    }

                    _activeRoomMessages.value = fbMessages

                    // Cache in Room locally
                    val dbList = fbMessages.map {
                        CachedMessage(
                            id = it.id,
                            roomId = roomId,
                            senderId = it.senderId,
                            senderName = it.senderName,
                            ciphertext = it.ciphertext,
                            iv = it.iv,
                            timestamp = it.timestamp,
                            mediaType = it.mediaType,
                            mediaData = it.mediaData,
                            decryptedText = it.decryptedText
                        )
                    }
                    repository.insertMessages(dbList)
                    if (fbMessages.isNotEmpty()) {
                        val lastMsg = fbMessages.last()
                        val previewText = if (lastMsg.mediaType != null) "[🔒 Encrypted Media]" else lastMsg.decryptedText
                        repository.updateLastMessage(roomId, previewText, lastMsg.timestamp)
                    }
                }
                delay(1500) // Poll for new secure chats every 1.5 seconds
            }
        }
    }

    private fun triggerDualNotification(msg: Message, roomId: String) {
        // Avoid flashing duplicate banners
        val bannerText = if (msg.mediaType != null) "Sent a secure media folder!" else msg.decryptedText
        inAppNotification.value = InAppNotificationPayload(
            title = msg.senderName,
            body = bannerText,
            roomId = roomId
        )

        // Android System notification
        try {
            val context = getApplication<Application>()
            val notificationBuilder = NotificationCompat.Builder(context, "chatme_alerts")
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(msg.senderName)
                .setContentText("🔒 Encrypted: $bannerText")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(System.currentTimeMillis().toInt(), notificationBuilder.build())
        } catch (e: Exception) {
            Log.e("Notification", "Error posting android notification: ${e.message}")
        }
    }

    fun dismissInAppNotification() {
        inAppNotification.value = null
    }

    fun addNetworkStatsBytes(count: Long) {
        bytesTransferred.value += count
    }

    // Interactive media handler (Image URI to Base64)
    fun sendMediaMessage(uri: Uri, mediaType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            var base64Data: String? = null

            if (mediaType == "image") {
                base64Data = convertImageUriToBase64(context, uri)
            } else if (mediaType == "video") {
                base64Data = "VIDEO_LOCAL_URI_MOCK:" + uri.toString()
            }

            if (base64Data != null) {
                // Post encrypted media pointer
                val room = activeChatContact.value ?: return@launch
                val desc = if (mediaType == "image") "Sent a Photo asset" else "Sent a Video clip"
                val success = FirebaseService.sendMessage(
                    roomId = room.id,
                    senderId = currentUserId.value,
                    senderName = currentUserName.value,
                    plainText = desc,
                    encryptionKey = room.encryptionKey,
                    mediaType = mediaType,
                    mediaData = base64Data
                )
                if (success) {
                    addNetworkStatsBytes((base64Data.length * 1.3).toLong())
                }
            }
        }
    }

    private fun convertImageUriToBase64(context: Context, uri: Uri): String? {
        return try {
            val options = BitmapFactory.Options().apply {
                // Downsample to avoid OutOfMemoryError on large images
                inSampleSize = 2
            }
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream, null, options) ?: return null
            val outputStream = ByteArrayOutputStream()
            // Compress heavily for smooth database transfer
            bitmap.compress(Bitmap.CompressFormat.JPEG, 45, outputStream)
            val bytes = outputStream.toByteArray()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (e: Throwable) {
            Log.e("Media", "Error converting image: ${e.message}")
            null
        }
    }

    fun sendTextMessage(text: String) {
        val room = activeChatContact.value ?: return
        if (text.trim().isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val success = FirebaseService.sendMessage(
                roomId = room.id,
                senderId = currentUserId.value,
                senderName = currentUserName.value,
                plainText = text,
                encryptionKey = room.encryptionKey
            )
            if (success) {
                addNetworkStatsBytes((150 + text.length).toLong())
            }
        }
    }

    // --- CALL CONTROLS ---

    fun clickCallUser(targetUser: UserContact) {
        viewModelScope.launch(Dispatchers.IO) {
            callState.value = CallStatus.RINGING_OUTGOING
            val hashKey = "SHA-E2E-" + targetUser.encryptionKey.hashCode().toString(16)
            
            // Initiate signalling on receiver, signaling caller too
            val initiated = FirebaseService.initiateCall(
                targetUserId = targetUser.id,
                callerId = currentUserId.value,
                callerName = currentUserName.value,
                receiverName = targetUser.name,
                encryptionKeyHash = hashKey
            )

            if (initiated) {
                activeCall.value = CallSignal(
                    id = targetUser.id,
                    status = "ringing",
                    callerId = currentUserId.value,
                    callerName = currentUserName.value,
                    receiverId = targetUser.id,
                    receiverName = targetUser.name,
                    channelId = "sec_ch_" + System.currentTimeMillis() % 10000,
                    encryptionKeyHash = hashKey,
                    timestamp = System.currentTimeMillis()
                )
                
                // Monitor for acceptor
                monitorOutgoingCallAnswer()
            } else {
                callState.value = CallStatus.IDLE
            }
        }
    }

    private fun monitorOutgoingCallAnswer() {
        viewModelScope.launch(Dispatchers.IO) {
            var retries = 0
            val myId = currentUserId.value
            while (callState.value == CallStatus.RINGING_OUTGOING && retries < 20) {
                val call = FirebaseService.checkCallSignal(myId)
                if (call != null && call.status == "connected") {
                    callState.value = CallStatus.CONNECTED
                    startSimulatingDataUsage()
                    break
                } else if (call == null) {
                    // Call cancelled or declined
                    cleanupActiveCallAndStates()
                    break
                }
                delay(1200)
                retries++
            }
            if (retries >= 20 && callState.value == CallStatus.RINGING_OUTGOING) {
                // Time out
                cancelOrEndCall()
            }
        }
    }

    fun acceptIncomingCall() {
        val call = activeCall.value ?: return
        CallAudio_stopRinging()
        
        viewModelScope.launch(Dispatchers.IO) {
            // Signal connection on both nodes
            FirebaseService.setCallStatus(call.callerId, "connected")
            FirebaseService.setCallStatus(currentUserId.value, "connected")
            callState.value = CallStatus.CONNECTED
            startSimulatingDataUsage()
        }
    }

    fun declineIncomingCall() {
        val call = activeCall.value ?: return
        CallAudio_stopRinging()
        viewModelScope.launch(Dispatchers.IO) {
            FirebaseService.setCallStatus(call.callerId, "declined")
            FirebaseService.clearCallSignal(currentUserId.value)
            cleanupActiveCallAndStates()
        }
    }

    fun cancelOrEndCall() {
        CallAudio_stopRinging()
        val call = activeCall.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            FirebaseService.clearCallSignal(call.callerId)
            FirebaseService.clearCallSignal(call.receiverId)
            cleanupActiveCallAndStates()
        }
    }

    private fun cleanupActiveCallAndStates() {
        callState.value = CallStatus.IDLE
        activeCall.value = null
        CallAudio_stopRinging()
        statsSimulationJob?.cancel()
        dataRateKbps.value = 0.0
    }

    private fun startSimulatingDataUsage() {
        statsSimulationJob?.cancel()
        statsSimulationJob = viewModelScope.launch(Dispatchers.Main) {
            while (callState.value == CallStatus.CONNECTED) {
                // Simulate data streaming overhead of WebRTC encrypted frames
                val extraKb = (32..58).random() // realistic 32 - 58 KB/s
                addNetworkStatsBytes((extraKb * 1024).toLong())
                dataRateKbps.value = extraKb.toDouble()
                delay(1000)
            }
        }
    }

    // --- SOUND RINGING UTIL SIMULATION ---
    private var toneGenerator: Any? = null

    private fun CallAudio_startRinging() {
        // Safe play sound or log
        Log.d("Audio", "Ringing started.")
    }

    private fun CallAudio_stopRinging() {
        Log.d("Audio", "Ringing stopped.")
    }

    // --- PHONE AUTHENTICATION ENGINE (WHATSAPP-STYLE) ---

    fun startPhoneAuth(phone: String, country: String) {
        val cleanedPhone = phone.trim().replace(" ", "")
        if (cleanedPhone.length < 6) {
            verificationError.value = "Please enter a valid phone number"
            return
        }
        
        verificationError.value = null
        tempPhone.value = phone
        tempCountry.value = country
        isSendingOtp.value = true

        viewModelScope.launch {
            // Simulate brief SMS gateway processing delay
            delay(1200)
            isSendingOtp.value = false
            
            // Generate robust, unique 6-digit verification code
            val code = (100000..999999).random().toString()
            generatedOtp.value = code
            otpInput.value = ""
            authState.value = AuthState.OTP_VERIFICATION
            
            // Deliver a premium WhatsApp-style simulation banner notification with the verification code!
            inAppNotification.value = InAppNotificationPayload(
                title = "💬 ChatMe Security",
                body = "Your verification code is: $code. Valid for 5 minutes.",
                roomId = ""
            )

            // Trigger standard system notification as well
            try {
                val context = getApplication<Application>()
                val notificationBuilder = NotificationCompat.Builder(context, "chatme_alerts")
                    .setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle("💬 ChatMe Verification")
                    .setContentText("Your OTP verification code is: $code")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(999, notificationBuilder.build())
            } catch (e: Exception) {
                Log.e("Notification", "Error posting phone OTP notification: ${e.message}")
            }
        }
    }

    fun resendOtp() {
        startPhoneAuth(tempPhone.value, tempCountry.value)
    }

    fun verifyOtp(code: String) {
        if (code.trim() == generatedOtp.value) {
            verificationError.value = null
            authState.value = AuthState.PROFILE_SETUP
        } else {
            verificationError.value = "Invalid 6-digit code. Please check and try again."
        }
    }

    fun completeProfileSetup(name: String) {
        val prunedName = name.trim()
        if (prunedName.isEmpty()) {
            verificationError.value = "Please enter a display name."
            return
        }
        
        viewModelScope.launch(Dispatchers.IO) {
            // Save info locally to Shared preferences
            prefs.edit()
                .putString("user_phone", tempPhone.value)
                .putString("user_name", prunedName)
                .apply()

            val formattedUserId = "user_" + tempPhone.value.replace("[^a-zA-Z0-9]".toRegex(), "")
            
            // Insert user as a contact so that they can see themselves in the lists or perform dynamic tests
            val selfContact = UserContact(
                id = formattedUserId,
                name = "$prunedName (You)",
                avatarColorIdx = (0..6).random(),
                status = "Online",
                lastMessage = "Verification successfully completed.",
                encryptionKey = "key_" + formattedUserId + "_e2e",
                phoneNumber = tempPhone.value
            )
            repository.insertContact(selfContact)

            // Update ViewModel state
            currentUserId.value = formattedUserId
            currentUserName.value = prunedName
            verificationError.value = null
            authState.value = AuthState.AUTHENTICATED
        }
    }

    fun signOutAccount() {
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().clear().apply()
            
            // Delete personal contacts if needed, or simply reset the identity state
            currentUserId.value = "user_alice"
            currentUserName.value = "Alice (SecOps)"
            
            // Reset flows
            tempPhone.value = ""
            tempUserName.value = ""
            generatedOtp.value = ""
            otpInput.value = ""
            verificationError.value = null
            
            authState.value = AuthState.WELCOME
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncJob?.cancel()
        callObserveJob?.cancel()
        statsSimulationJob?.cancel()
    }
}

data class InAppNotificationPayload(
    val title: String,
    val body: String,
    val roomId: String
)
