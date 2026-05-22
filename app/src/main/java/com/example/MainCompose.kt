package com.example

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.sin

// Theme Custom Dark Colors
val ObsidianBg = Color(0xFF1C1B1F)
val ObsidianSurface = Color(0xFF2B2930)
val DeepCharcoal = Color(0xFF49454F)
val ElectricCyan = Color(0xFFD0BCFF)
val BrightEmerald = Color(0xFF4ADE80)
val DangerRed = Color(0xFFF2B8B5)
val SoftGray = Color(0xFFCAC4D0)
val ChatMePrimary = Color(0xFFD0BCFF)

// Convert Base64 string to dynamic ImageBitmap
fun base64ToImageBitmap(base64Str: String): ImageBitmap? {
    return try {
        val bytes = Base64.decode(base64Str, Base64.DEFAULT)
        val options = BitmapFactory.Options().apply { inSampleSize = 4 } // ensure base configurations
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        bitmap?.asImageBitmap()
    } catch (e: Throwable) {
        null
    }
}

// Map local generated colors
val AvatarColors = listOf(
    Color(0xFFD0BCFF),
    Color(0xFFEFB8C8),
    Color(0xFFF4B400),
    Color(0xFF4ADE80),
    Color(0xFFFFD740),
    Color(0xFFE91E63),
    Color(0xFF4DD0E1)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainCompose(viewModel: ChatMeViewModel) {
    val context = LocalContext.current
    val currentUserId by viewModel.currentUserId.collectAsState()
    val currentUserName by viewModel.currentUserName.collectAsState()
    
    val contacts by viewModel.contactsList.collectAsState(initial = emptyList())
    val activeChat by viewModel.activeChatContact.collectAsState()
    val messages by viewModel.activeRoomMessages.collectAsState()
    
    val callState by viewModel.callState.collectAsState()
    val activeCallSignal by viewModel.activeCall.collectAsState()
    val bytesTransferred by viewModel.bytesTransferred.collectAsState()
    val dataRateKbps by viewModel.dataRateKbps.collectAsState()
    val inAppNotification by viewModel.inAppNotification.collectAsState()

    val authState by viewModel.authState.collectAsState()
    val tempPhone by viewModel.tempPhone.collectAsState()
    val tempCountry by viewModel.tempCountry.collectAsState()
    val tempUserName by viewModel.tempUserName.collectAsState()
    val generatedOtp by viewModel.generatedOtp.collectAsState()
    val otpInput by viewModel.otpInput.collectAsState()
    val verificationError by viewModel.verificationError.collectAsState()
    val isSendingOtp by viewModel.isSendingOtp.collectAsState()

    var showIdentityDialog by remember { mutableStateOf(false) }
    var showCipherDialog by remember { mutableStateOf(false) }
    var expandedMessageId by remember { mutableStateOf<String?>(null) }
    var fullscreenImageBase64 by remember { mutableStateOf<String?>(null) }
    var fullscreenVideoUri by remember { mutableStateOf<String?>(null) }

    // Multi-photo/video attachment launcher
    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.sendMediaMessage(uri, "image")
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.sendMediaMessage(uri, "video")
        }
    }

    // Main App Scaffold
    if (authState != AuthState.AUTHENTICATED) {
        PhoneAuthWizard(viewModel)
    } else {
        Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianSurface,
                    titleContentColor = Color.White
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "🔐",
                                fontSize = 16.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ChatMe",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                            Text(
                                text = "Self: $currentUserName",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                },
                actions = {
                    // Encryption Cipher Keys summary
                    IconButton(
                        modifier = Modifier.testTag("cipher_details_button"),
                        onClick = { showCipherDialog = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Shield cipher keys",
                            tint = BrightEmerald
                        )
                    }

                    // Simulated Profile Swapping utility button
                    Button(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("switch_user_profile_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan.copy(alpha = 0.15f),
                            contentColor = ElectricCyan
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        onClick = { showIdentityDialog = true }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Switch profile",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Switch User", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier.fillMaxSize()
            ) {
                // Split Screen layout inside expanded screen or drawer scroller
                // Contact sidebar (Visible across compact/expanded simply by keeping it responsive)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1.1f)
                        .background(ObsidianSurface)
                        .border(
                            width = 0.5.dp,
                            color = Color.White.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(0.dp)
                        )
                ) {
                    Text(
                        text = "ENCRYPTED CHATS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        letterSpacing = 1.sp
                    )
                    
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)
                    ) {
                        items(contacts) { contact ->
                            val isActive = activeChat?.id == contact.id
                            val avatarColor = AvatarColors[kotlin.math.abs(contact.avatarColorIdx) % AvatarColors.size]
                            
                            Row(
                                modifier = Modifier
                                    .padding(vertical = 3.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(if (isActive) DeepCharcoal else Color.Transparent)
                                    .clickable { viewModel.activeChatContact.value = contact }
                                    .padding(vertical = 12.dp, horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(avatarColor.copy(alpha = 0.25f))
                                        .border(2.dp, avatarColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = contact.name.take(2).uppercase(),
                                        color = if (avatarColor == Color(0xFFD0BCFF) || avatarColor == Color(0xFFEFB8C8)) Color(0xFF381E72) else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                
                                Spacer(modifier = Modifier.width(10.dp))
                                
                                Column(
                                    modifier = Modifier.weight(1.0f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = contact.name,
                                                color = Color.White,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (contact.phoneNumber.isNotEmpty()) {
                                                Text(
                                                    text = contact.phoneNumber,
                                                    color = ElectricCyan,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        
                                        // E2E Secured lock indicator
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "E2E Secured key bound",
                                            tint = ElectricCyan.copy(alpha = 0.6f),
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                    
                                    Spacer(modifier = Modifier.height(2.dp))
                                    
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when (contact.status) {
                                                        "Online" -> BrightEmerald
                                                        "Away" -> Color.Yellow
                                                        else -> SoftGray
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (contact.lastMessage.isNotEmpty()) contact.lastMessage else contact.status,
                                            fontSize = 11.sp,
                                            color = SoftGray,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1.0f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Chat details viewport
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(2.0f)
                ) {
                    val activeRoom = activeChat
                    if (activeRoom != null) {
                        // Title bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DeepCharcoal)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val activeAvatarColor = AvatarColors[kotlin.math.abs(activeRoom.avatarColorIdx) % AvatarColors.size]
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(activeAvatarColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeRoom.name.take(1).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            
                            Spacer(modifier = Modifier.width(10.dp))
                            
                            Column(
                                modifier = Modifier.weight(1.0f)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = activeRoom.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    if (activeRoom.phoneNumber.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "(${activeRoom.phoneNumber})",
                                            fontSize = 11.sp,
                                            color = SoftGray,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                Text(
                                    text = "E2E Security Key: ${activeRoom.encryptionKey}",
                                    fontSize = 11.sp,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            // CALL TRIGGER ICON
                            IconButton(
                                modifier = Modifier.testTag("init_voice_call_btn"),
                                onClick = { viewModel.clickCallUser(activeRoom) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Place Secure encrypted Voice call",
                                    tint = ElectricCyan
                                )
                            }
                        }

                        // Message List
                        LazyColumn(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            reverseLayout = false,
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            items(messages) { message ->
                                val isMe = message.senderId == currentUserId
                                val bubbleBg = if (isMe) ChatMePrimary else DeepCharcoal
                                val align = if (isMe) Alignment.End else Alignment.Start
                                val isExpanded = expandedMessageId == message.id

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp),
                                    horizontalAlignment = align
                                ) {
                                    // Bubble top sender name
                                    Text(
                                        text = if (isMe) "You" else message.senderName,
                                        fontSize = 11.sp,
                                        color = SoftGray,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )

                                    // Bubble layout
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = bubbleBg),
                                        shape = RoundedCornerShape(
                                            topStart = 12.dp,
                                            topEnd = 12.dp,
                                            bottomStart = if (isMe) 12.dp else 2.dp,
                                            bottomEnd = if (isMe) 2.dp else 12.dp
                                        ),
                                        modifier = Modifier
                                            .widthIn(max = 240.dp)
                                            .clickable {
                                                expandedMessageId = if (isExpanded) null else message.id
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp)
                                        ) {
                                            // Handle media folder details
                                            if (message.mediaType != null && message.mediaData != null) {
                                                if (message.mediaType == "image") {
                                                    var bitmap by remember(message.id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
                                                    LaunchedEffect(message.id) {
                                                        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                            base64ToImageBitmap(message.mediaData)
                                                        }
                                                    }
                                                    if (bitmap != null) {
                                                        Image(
                                                            bitmap = bitmap!!,
                                                            contentDescription = "Encrypted image file payload",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(130.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .clickable { fullscreenImageBase64 = message.mediaData }
                                                        )
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                    }
                                                } else if (message.mediaType == "video") {
                                                    // Display thumbnail overlay
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(130.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color.Black)
                                                            .clickable { fullscreenVideoUri = message.mediaData },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PlayArrow,
                                                            contentDescription = "Encrypted Video File Folder",
                                                            tint = ElectricCyan,
                                                            modifier = Modifier.size(54.dp)
                                                        )
                                                        Text(
                                                            text = "E2E SECURE VIDEO",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = Color.White.copy(alpha = 0.5f),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomCenter)
                                                                .padding(bottom = 6.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                }
                                            }

                                            // Text Message Info
                                            Text(
                                                text = message.decryptedText,
                                                color = if (isMe) Color(0xFF381E72) else Color.White,
                                                fontSize = 13.sp
                                            )
                                            
                                            Spacer(modifier = Modifier.height(3.dp))

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "E2E Verified decryption",
                                                        tint = if (isMe) Color(0xFF381E72).copy(alpha = 0.8f) else BrightEmerald,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = "E2E Verified",
                                                        fontSize = 9.sp,
                                                        color = if (isMe) Color(0xFF381E72).copy(alpha = 0.8f) else BrightEmerald
                                                    )
                                                }
                                                
                                                Text(
                                                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp)),
                                                    fontSize = 9.sp,
                                                    color = if (isMe) Color(0xFF381E72).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.5f)
                                                )
                                            }
                                        }
                                    }

                                    // Expandable Cipher Block panel (Toggles on tap to prove E2E)
                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                                            border = BorderStroke(0.5.dp, ElectricCyan.copy(alpha = 0.3f)),
                                            modifier = Modifier
                                                .widthIn(max = 240.dp)
                                                .padding(top = 4.dp, bottom = 2.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "AES CIPHERTEXT ON FIREBASE:",
                                                    fontSize = 8.sp,
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                SelectionContainer {
                                                    Text(
                                                        text = message.ciphertext,
                                                        fontSize = 9.sp,
                                                        color = SoftGray,
                                                        maxLines = 4,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "INITIALIZATION VECTOR (IV):",
                                                    fontSize = 8.sp,
                                                    color = ElectricCyan,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                SelectionContainer {
                                                    Text(
                                                        text = message.iv,
                                                        fontSize = 9.sp,
                                                        color = SoftGray,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Message Inputs area
                        var currentTextLine by remember { mutableStateOf("") }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianSurface)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Picker photo
                            IconButton(
                                modifier = Modifier.testTag("pick_photo_icon_btn"),
                                onClick = { imageLauncher.launch("image/*") }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Attach local decrypted image file",
                                    tint = ElectricCyan
                                )
                            }

                            // Picker video
                            IconButton(
                                modifier = Modifier.testTag("pick_video_icon_btn"),
                                onClick = { videoLauncher.launch("video/*") }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Attach local video clip",
                                    tint = ElectricCyan
                                )
                            }

                            // Input Box
                            TextField(
                                modifier = Modifier
                                    .weight(1.0f)
                                    .testTag("chat_text_input_field"),
                                value = currentTextLine,
                                onValueChange = { currentTextLine = it },
                                placeholder = { Text("Encrypted Secure ChatMe...", color = SoftGray, fontSize = 13.sp) },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = DeepCharcoal,
                                    unfocusedContainerColor = DeepCharcoal,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = ElectricCyan,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                shape = RoundedCornerShape(18.dp),
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            // Send Button
                            IconButton(
                                modifier = Modifier.testTag("send_secure_text_btn"),
                                onClick = {
                                    if (currentTextLine.trim().isNotEmpty()) {
                                        viewModel.sendTextMessage(currentTextLine)
                                        currentTextLine = ""
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "Verify Encryption & Post Ciphertext",
                                    tint = ElectricCyan
                                )
                            }
                        }
                    } else {
                        // Empty states UI
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ObsidianBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Empty secure state layout",
                                    tint = ElectricCyan.copy(alpha = 0.3f),
                                    modifier = Modifier.size(76.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Welcome to ChatMe secure tunnel",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Select any contact on the left side to synchronize keys.",
                                    color = SoftGray,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 30.dp)
                                )
                            }
                        }
                    }
                }
            }

            // --- IN-APP BANNER NOTIFICATION DROP OVERLAY ---
            AnimatedVisibility(
                visible = inAppNotification != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(14.dp)
            ) {
                val banner = inAppNotification
                if (banner != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ChatMePrimary),
                        shape = RoundedCornerShape(12.dp),
                        elevation = CardDefaults.cardElevation(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // Jump directly to chatroom
                                val targetedContact = contacts.find { it.id == banner.roomId }
                                if (targetedContact != null) {
                                    viewModel.activeChatContact.value = targetedContact
                                }
                                viewModel.dismissInAppNotification()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "In-app secure incoming chat alert",
                                tint = Color(0xFF381E72),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1.0f)
                            ) {
                                Text(
                                    text = banner.title,
                                    color = Color(0xFF381E72),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "🔒 Encrypted: " + banner.body,
                                    color = Color(0xFF381E72).copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.dismissInAppNotification() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close banner",
                                    tint = Color(0xFF381E72).copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
                
                // Self auto-dismiss timer inside Compose
                LaunchedEffect(banner) {
                    if (banner != null) {
                        delay(4000)
                        viewModel.dismissInAppNotification()
                    }
                }
            }

            // --- FULLSCREEN INTERACTIVE CALL OVERLAYS (VoIP MODULE) ---
            if (callState != CallStatus.IDLE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg)
                        .clickable(enabled = false) {}, // Intercept touch events
                    contentAlignment = Alignment.Center
                ) {
                    val callInfo = activeCallSignal
                    val receiverName = callInfo?.receiverName ?: "Contact Profile"
                    val callerName = callInfo?.callerName ?: "Secure Peer"

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Secure Lock Header
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 28.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "E2E Secure Key Verified",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "END-TO-END ENCRYPTED VOIP CALL",
                                    color = ElectricCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(6.dp))
                            
                            Text(
                                text = "Cipher: AES-256 Symmetric Channel",
                                color = SoftGray,
                                fontSize = 10.sp
                            )
                        }

                        // Peer Avatar and Dynamic Visual Pulsing Waveforms
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val infiniteTransition = rememberInfiniteTransition()
                            val pulseScale by infiniteTransition.animateFloat(
                                initialValue = 0.9f,
                                targetValue = 1.35f,
                                animationSpec = infiniteRepeatable(
                                    animation = twistTween(800),
                                    repeatMode = RepeatMode.Reverse
                                )
                            )

                            // Avatar Frame
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .drawBehind {
                                        if (callState == CallStatus.CONNECTED) {
                                            drawCircle(
                                                color = BrightEmerald.copy(alpha = 0.15f),
                                                radius = size.minDimension / 2 * pulseScale,
                                                style = Stroke(width = 3.dp.toPx())
                                            )
                                        } else {
                                            drawCircle(
                                                color = ElectricCyan.copy(alpha = 0.15f),
                                                radius = size.minDimension / 2 * pulseScale,
                                                style = Stroke(width = 3.dp.toPx())
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                        .background(DeepCharcoal)
                                        .border(2.dp, ElectricCyan, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (callState == CallStatus.RINGING_INCOMING) callerName.take(1).uppercase() else receiverName.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Text(
                                text = if (callState == CallStatus.RINGING_INCOMING) callerName else receiverName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = when (callState) {
                                    CallStatus.RINGING_OUTGOING -> "Ringing using secure data packets..."
                                    CallStatus.RINGING_INCOMING -> "Incoming secure audio call invitation..."
                                    CallStatus.CONNECTED -> "Call Active (Secure connection established)"
                                    else -> ""
                                },
                                color = if (callState == CallStatus.CONNECTED) BrightEmerald else SoftGray,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Connected Active voice dynamic frequency visualizer & network bandwidth meters
                        if (callState == CallStatus.CONNECTED) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Live Waveform canvas drawings
                                val infiniteTransition = rememberInfiniteTransition()
                                val phase by infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = (2 * Math.PI).toFloat(),
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(2000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    )
                                )

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .background(Color.Transparent)
                                ) {
                                    val midY = size.height / 2
                                    val width = size.width
                                    if (width > 0f && width.isFinite()) {
                                        val path = Path()
                                        path.moveTo(0f, midY)

                                        val stepSize = 5
                                        val limit = minOf(width.toInt(), 5000)
                                        for (x in 0..limit step stepSize) {
                                            val angle = (x.toFloat() / width) * 2f * Math.PI.toFloat() * 3.5f + phase
                                            val y = midY + kotlin.math.sin(angle) * 14.dp.toPx()
                                            path.lineTo(x.toFloat(), y)
                                        }
                                        drawPath(
                                            path = path,
                                            color = BrightEmerald,
                                            style = Stroke(width = 2.dp.toPx())
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // MOBILE DATA SECURITY PANEL WITH BANDWIDTH NETWORK COUNTERS
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1.0f)
                                        ) {
                                            Text(
                                                text = "CONNECTION SPEED",
                                                fontSize = 9.sp,
                                                color = SoftGray,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = String.format("%.1f KB/s", dataRateKbps),
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1.0f)
                                        ) {
                                            Text(
                                                text = "PAYLOAD CONSUMED",
                                                fontSize = 9.sp,
                                                color = SoftGray,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val formattedSize = if (bytesTransferred > 1024 * 1024) {
                                                String.format("%.2f MB", bytesTransferred.toDouble() / (1024 * 1024))
                                            } else {
                                                String.format("%.1f KB", bytesTransferred.toDouble() / 1024)
                                            }
                                            Text(
                                                text = formattedSize,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1.1f)
                                        ) {
                                            Text(
                                                text = "VERIFICATION CODE",
                                                fontSize = 9.sp,
                                                color = SoftGray,
                                                fontWeight = FontWeight.Bold
                                            )
                                            // Simulated verification hash representation
                                            val verCode = callInfo?.encryptionKeyHash?.takeLast(8)?.uppercase() ?: "E2E-A43C"
                                            Text(
                                                text = "#$verCode",
                                                color = ElectricCyan,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Dummy spacing inside ringing
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        // Call action key buttons
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 20.dp)
                        ) {
                            if (callState == CallStatus.RINGING_INCOMING) {
                                // Decline button
                                IconButton(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(DangerRed)
                                        .testTag("decline_call_icon_btn"),
                                    onClick = { viewModel.declineIncomingCall() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Decline call request",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(50.dp))

                                // Accept button
                                IconButton(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(BrightEmerald)
                                        .testTag("accept_call_icon_btn"),
                                    onClick = { viewModel.acceptIncomingCall() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = "Accept encrypted call link",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            } else {
                                // For outgoing dialing or active calls -> Show End Call button
                                var isMuted by remember { mutableStateOf(false) }
                                var isSpeakerOn by remember { mutableStateOf(false) }

                                // Mute Button
                                IconButton(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(if (isMuted) Color.White.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f)),
                                    onClick = { isMuted = !isMuted }
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.Default.Close else Icons.Default.Check,
                                        contentDescription = "Mute audio pack stream",
                                        tint = Color.White
                                    )
                                }

                                Spacer(modifier = Modifier.width(30.dp))

                                // Main Hang Up button
                                IconButton(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(DangerRed)
                                        .testTag("hang_up_call_icon_btn"),
                                    onClick = { viewModel.cancelOrEndCall() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Abort encrypted calling connection",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(30.dp))

                                // Speaker Toggle
                                IconButton(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(if (isSpeakerOn) Color.White.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f)),
                                    onClick = { isSpeakerOn = !isSpeakerOn }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = "Toggle speaker audio output",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // --- FULLSCREEN MEDIA POPUP VIEWERS ---

    if (fullscreenImageBase64 != null) {
        Dialog(
            onDismissRequest = { fullscreenImageBase64 = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            fullscreenImageBase64?.let { base64str ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.95f))
                        .clickable { fullscreenImageBase64 = null },
                    contentAlignment = Alignment.Center
                ) {
                    var bitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
                    LaunchedEffect(Unit) {
                        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            base64ToImageBitmap(base64str)
                        }
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap!!,
                            contentDescription = "Full decrypted visual media content",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.0f)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Text("Error decapsulating media details", color = Color.White)
                    }
                }
            }
        }
    }

    if (fullscreenVideoUri != null) {
        Dialog(
            onDismissRequest = { fullscreenVideoUri = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            fullscreenVideoUri?.let { uriStr ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                        .background(Color.Black)
                        .clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (uriStr.startsWith("VIDEO_LOCAL_URI_MOCK:")) {
                        val realUri = Uri.parse(uriStr.substringAfter("VIDEO_LOCAL_URI_MOCK:"))
                        AndroidView(
                            factory = { ctx ->
                                val view = VideoView(ctx)
                                try {
                                    view.setVideoURI(realUri)
                                    view.setOnPreparedListener { it.start() }
                                } catch (e: Exception) {
                                    android.util.Log.e("VideoPlayer", "Cannot play mocked video uri: ${e.message}")
                                }
                                view
                            },
                            onRelease = { view ->
                                try {
                                    view.stopPlayback()
                                    view.suspend()
                                } catch (e: Exception) {
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Fallback cinematic videoplayer simulation
                        Text(
                            text = "Encrypted Local File Streaming NOT FOUND\n(Simulating premium playback playback)",
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                    
                    IconButton(
                        onClick = { fullscreenVideoUri = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close player", tint = Color.White)
                    }
                }
            }
        }
    }

    // Swapping Active Users Dialog (Simulator help!)
    if (showIdentityDialog) {
        AlertDialog(
            onDismissRequest = { showIdentityDialog = false },
            containerColor = ObsidianSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("SIMULATOR: SWITCH USER IDENTITY", color = Color(0xFFE6E1E5), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp) },
            text = {
                Column {
                    Text(
                        text = "Toggle your active identity immediately inside this single streaming screen window. This lets you chat back and forth and initiate/receive calls live!",
                        color = SoftGray,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    if (tempPhone.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .border(1.dp, DangerRed.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Authenticated Account", color = SoftGray, fontSize = 10.sp)
                                    Text(tempPhone, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.signOutAccount()
                                        showIdentityDialog = false
                                    }
                                ) {
                                    Text("Log out", color = DangerRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    
                    viewModel.myUserOptions.forEach { opt ->
                        val isCurrent = currentUserId == opt.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isCurrent) DeepCharcoal else Color.Transparent)
                                .clickable {
                                    viewModel.switchIdentity(opt.id)
                                    showIdentityDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isCurrent,
                                onClick = {
                                    viewModel.switchIdentity(opt.id)
                                    showIdentityDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = ElectricCyan)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(text = opt.name, color = Color(0xFFE6E1E5), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = "Mobile: " + opt.phone, color = ElectricCyan.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIdentityDialog = false }) {
                    Text("Close", color = ElectricCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Cryptographic Keys Verification Dialog
    if (showCipherDialog) {
        AlertDialog(
            onDismissRequest = { showCipherDialog = false },
            containerColor = ObsidianSurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = "Shield cipher", tint = BrightEmerald)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("E2E CRYPTOGRAPHIC CIPHER CODES", color = Color(0xFFE6E1E5), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
                }
            },
            text = {
                Column {
                    Text(
                        text = "Every message is encrypted on this Android client and decrypted only by recipients who hold the match key. The raw database payload on Firebase is always secure.",
                        color = SoftGray,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    contacts.forEach { contact ->
                        val keyHash = "AES-256-SHA-" + contact.encryptionKey.hashCode().toString(16).uppercase()
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DeepCharcoal),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = contact.name, color = Color(0xFFE6E1E5), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    if (contact.phoneNumber.isNotEmpty()) {
                                        Text(text = contact.phoneNumber, color = SoftGray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(text = "Security Signature: $keyHash", color = ElectricCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "Key: ${contact.encryptionKey}", color = SoftGray, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCipherDialog = false }) {
                    Text("Got It", color = ElectricCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// Inline tween spec helper for perfect transitions
fun twistTween(duration: Int): TweenSpec<Float> {
    return TweenSpec(durationMillis = duration, easing = LinearOutSlowInEasing)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneAuthWizard(viewModel: ChatMeViewModel) {
    val authState by viewModel.authState.collectAsState()
    val tempPhone by viewModel.tempPhone.collectAsState()
    val tempCountry by viewModel.tempCountry.collectAsState()
    val tempUserName by viewModel.tempUserName.collectAsState()
    val generatedOtp by viewModel.generatedOtp.collectAsState()
    val otpInput by viewModel.otpInput.collectAsState()
    val verificationError by viewModel.verificationError.collectAsState()
    val isSendingOtp by viewModel.isSendingOtp.collectAsState()
    val inAppNotification by viewModel.inAppNotification.collectAsState()

    var countryDropdownExpanded by remember { mutableStateOf(false) }
    val countries = listOf(
        "United States (+1)" to "+1",
        "Sri Lanka (+94)" to "+94",
        "United Kingdom (+44)" to "+44",
        "Singapore (+65)" to "+65",
        "Germany (+49)" to "+49",
        "Japan (+81)" to "+81",
        "Australia (+61)" to "+61"
    )

    var inputPhone by remember { mutableStateOf("") }
    var inputName by remember { mutableStateOf("") }
    var inputOtp by remember { mutableStateOf("") }
    var selectedAvatarIdx by remember { mutableStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        // Simulated incoming SMS push notification at the very top of the wizard!
        AnimatedVisibility(
            visible = inAppNotification != null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp, start = 8.dp, end = 8.dp)
                .fillMaxWidth()
                .zIndex(100f)
        ) {
            inAppNotification?.let { banner ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatMePrimary),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF381E72).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("💬", fontSize = 18.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = banner.title,
                                color = Color(0xFF381E72),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.2.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = banner.body,
                                color = Color(0xFF381E72).copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissInAppNotification() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close SMS pop",
                                tint = Color(0xFF381E72)
                            )
                        }
                    }
                }
            }
        }

        // Concentrated Responsive Authentication Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            when (authState) {
                AuthState.WELCOME -> {
                    Spacer(modifier = Modifier.height(30.dp))
                    
                    // Welcome logo badge
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ElectricCyan.copy(alpha = 0.15f), RoundedCornerShape(32.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔐", fontSize = 52.sp)
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Text(
                        text = "Welcome to ChatMe",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = (-0.5).sp
                        ),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "End-to-end encrypted chats and dynamic crypto calling. Simple, minimalist, fast visual communications.",
                        color = SoftGray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(44.dp))

                    // Terms and agree label
                    Text(
                        text = "Read our Privacy Policy. Tap \"Agree and Continue\" to setup cryptographic signatures & authenticate.",
                        color = SoftGray.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("agree_continue_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF381E72)),
                        shape = RoundedCornerShape(16.dp),
                        onClick = { viewModel.authState.value = AuthState.PHONE_INPUT }
                    ) {
                        Text(
                            text = "Agree and Continue",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                AuthState.PHONE_INPUT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.authState.value = AuthState.WELCOME }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Verify your number",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Enter your country code & phone number to retrieve credentials. ChatMe will deliver an encrypted OTC secure key code.",
                        color = SoftGray,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )

                    // Country Selection dropdown trigger
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { countryDropdownExpanded = true }
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(tempCountry, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Icon(imageVector = Icons.Default.KeyboardArrowDown, contentDescription = "Dropdown", tint = ElectricCyan)
                        }
                    }

                    DropdownMenu(
                        expanded = countryDropdownExpanded,
                        onDismissRequest = { countryDropdownExpanded = false },
                        modifier = Modifier.background(ObsidianSurface)
                    ) {
                        countries.forEach { pair ->
                            DropdownMenuItem(
                                text = { Text(pair.first, color = Color.White) },
                                onClick = {
                                    viewModel.tempCountry.value = pair.first
                                    countryDropdownExpanded = false
                                }
                            )
                        }
                    }

                    // Phone text input field
                    OutlinedTextField(
                        value = inputPhone,
                        onValueChange = { inputPhone = it },
                        placeholder = { Text("Phone number", color = SoftGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .testTag("phone_input_field"),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = DeepCharcoal,
                            cursorColor = ElectricCyan,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    verificationError?.let { err ->
                        Text(
                            text = err,
                            color = DangerRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 16.dp).align(Alignment.Start)
                        )
                    }

                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("phone_submit_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF381E72)),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !isSendingOtp,
                        onClick = {
                            viewModel.startPhoneAuth(inputPhone, tempCountry)
                        }
                    ) {
                        if (isSendingOtp) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color(0xFF381E72))
                        } else {
                            Text("Next", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AuthState.OTP_VERIFICATION -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.authState.value = AuthState.PHONE_INPUT }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enter code verification",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "We have delivered a simulated cryptographic SMS message with a 6-digit pin code. Input the numeric signature digits to verify.",
                        color = SoftGray,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    // One-click quick autofill card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ElectricCyan.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                            .border(1.dp, ElectricCyan.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                            .clickable {
                                inputOtp = generatedOtp
                                viewModel.verifyOtp(generatedOtp)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("⚡", fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Autofill Verification Code: $generatedOtp",
                                color = ElectricCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // OTP Input text box
                    OutlinedTextField(
                        value = inputOtp,
                        onValueChange = {
                            inputOtp = it
                            if (it.length == 6) {
                                viewModel.verifyOtp(it)
                            }
                        },
                        placeholder = { Text("6-digit code", color = SoftGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("otp_input_field"),
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                            letterSpacing = 4.sp
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = DeepCharcoal,
                            cursorColor = ElectricCyan,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    verificationError?.let { err ->
                        Text(
                            text = err,
                            color = DangerRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 16.dp).align(Alignment.Start)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TextButton(
                        onClick = { viewModel.resendOtp() }
                    ) {
                        Text("Resend Code", color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("verify_otp_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF381E72)),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            viewModel.verifyOtp(inputOtp)
                        }
                    ) {
                        Text("Verify and Continue", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }

                AuthState.PROFILE_SETUP -> {
                    Text(
                        text = "Set up your secure profile",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Text(
                        text = "Your cryptographic key signature will label all end-to-end encrypted packet payloads.",
                        color = SoftGray,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )

                    // Dynamic Avatar Picker Visuals
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(AvatarColors[selectedAvatarIdx].copy(alpha = 0.25f))
                            .border(3.dp, AvatarColors[selectedAvatarIdx], CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (inputName.isNotEmpty()) inputName.take(2).uppercase() else "??",
                            color = if (AvatarColors[selectedAvatarIdx] == Color(0xFFD0BCFF) || AvatarColors[selectedAvatarIdx] == Color(0xFFEFB8C8)) Color(0xFF381E72) else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Avatar Color Choices
                    Row(
                        modifier = Modifier.padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AvatarColors.forEachIndexed { index, color ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selectedAvatarIdx == index) 2.dp else 0.dp,
                                        color = Color.White,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedAvatarIdx = index }
                            )
                        }
                    }

                    // Display name input field
                    OutlinedTextField(
                        value = inputName,
                        onValueChange = { inputName = it },
                        placeholder = { Text("Your display name", color = SoftGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .testTag("profile_name_input_field"),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = DeepCharcoal,
                            cursorColor = ElectricCyan,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    verificationError?.let { err ->
                        Text(
                            text = err,
                            color = DangerRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 16.dp).align(Alignment.Start)
                        )
                    }

                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("setup_profile_finish_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF381E72)),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            viewModel.completeProfileSetup(inputName)
                        }
                    ) {
                        Text("Complete Setup", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                else -> {}
            }
        }
    }
}
