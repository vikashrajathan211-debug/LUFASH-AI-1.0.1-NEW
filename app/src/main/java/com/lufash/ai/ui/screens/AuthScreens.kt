package com.lufash.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lufash.ai.R
import com.lufash.ai.data.VideoModels
import com.lufash.ai.ui.components.BadgeTone
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassIconChipButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.components.GlassTopBar
import com.lufash.ai.ui.components.StatusBadge
import com.lufash.ai.ui.theme.LufashColors
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    isGoogleSignInLoading: Boolean = false,
    onOpenEmailOtp: () -> Unit,
    onOpenPhoneOtp: () -> Unit,
    onShowNotice: (String) -> Unit,
) {
    var notice by remember { mutableStateOf<String?>(null) }
    var adminName by remember { mutableStateOf("") }
    var adminPhone by remember { mutableStateOf("") }
    var adminPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("login_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.sign_in_title),
                style = MaterialTheme.typography.titleMedium,
                color = LufashColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(text = "GOOGLE AUTH READY", tone = BadgeTone.Success, showDot = true)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero header card
                GlassCard(variant = GlassCardVariant.Active, contentPadding = PaddingValues(20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GlassLogoHalo(size = 76.dp, spin = true)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Lufash AI Studio",
                            style = MaterialTheme.typography.headlineSmall,
                            color = LufashColors.InkPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sign in securely with your Google Account via official Google Credential Manager, or continue as Guest to access diagnostics and Cinema Mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (!notice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = notice!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.StatusWarningBg)
                                .border(1.dp, LufashColors.StatusWarningBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    GlassGradientButton(
                        onClick = onContinueWithGoogle,
                        enabled = !isGoogleSignInLoading,
                        fullWidth = true,
                        variant = GlassButtonVariant.Subtle,
                        modifier = Modifier.testTag("login_google_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(LufashColors.GoogleBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "G",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.GoogleBlue,
                            )
                        }
                        Text(if (isGoogleSignInLoading) "Signing in with Google…" else "Continue with Google")
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    GlassGradientButton(
                        onClick = onOpenPhoneOtp,
                        fullWidth = true,
                        variant = GlassButtonVariant.Subtle,
                        modifier = Modifier.testTag("login_phone_button"),
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Continue with Mobile Number")
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    GlassGradientButton(
                        onClick = onOpenEmailOtp,
                        fullWidth = true,
                        variant = GlassButtonVariant.Subtle,
                        modifier = Modifier.testTag("login_email_button"),
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Continue with Email")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = LufashColors.SlateBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    GlassGradientButton(
                        onClick = onContinueAsGuest,
                        fullWidth = true,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier.testTag("login_guest_button"),
                    ) {
                        Icon(Icons.Filled.PersonOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Continue as Guest (Local Mode)")
                    }
                }

                // Visually distinct Admin Access card (honestly disabled in Mobile-Only phase)
                GlassCard(variant = GlassCardVariant.Admin, contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = LufashColors.AccentIndigoAdmin,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Admin Access",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.AccentIndigoDeep,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(text = "SERVER DISABLED", tone = BadgeTone.Admin)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Admin PIN authentication requires the backend auth service, which is disabled during the Mobile-Only phase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = adminName,
                        onValueChange = { adminName = it },
                        label = { Text("Admin Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_name_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = adminPhone,
                        onValueChange = { adminPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                        label = { Text("Registered Mobile Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_phone_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = adminPin,
                        onValueChange = { adminPin = it },
                        label = { Text("Admin Login Code") },
                        singleLine = true,
                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPin = !showPin },
                                modifier = Modifier.testTag("admin_pin_visibility_button"),
                            ) {
                                Icon(
                                    imageVector = if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPin) "Hide login code" else "Show login code",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_pin_input"),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassGradientButton(
                        onClick = {
                            val msg = "Admin PIN sign-in is disabled in Mobile-Only phase because no remote auth server is connected."
                            notice = msg
                            onShowNotice(msg)
                        },
                        fullWidth = true,
                        variant = GlassButtonVariant.Admin,
                        modifier = Modifier.testTag("admin_signin_button"),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Sign In as Admin")
                    }
                }
            }
        }
    }
}

@Composable
fun EmailOtpLoginScreen(
    onBack: () -> Unit,
    onShowNotice: (String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(1) }
    var cooldown by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000L)
            cooldown -= 1
        }
    }

    val isEmailValid = remember(email) {
        val trimmed = email.trim()
        trimmed.contains("@") && trimmed.substringAfter("@").contains(".") && trimmed.length >= 6
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("email_otp_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.email_verification_title),
                style = MaterialTheme.typography.titleMedium,
                color = LufashColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(text = "STEP $step/2", tone = BadgeTone.Info)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(variant = GlassCardVariant.Warning, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LufashColors.StatusWarning, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Email OTP Delivery Disabled (Mobile-Only)",
                            style = MaterialTheme.typography.labelLarge,
                            color = LufashColors.StatusWarning,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "No verification email will be sent and no login will be simulated because SMTP/Resend server integration is disabled in this phase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )
                }

                GlassCard(contentPadding = PaddingValues(18.dp)) {
                    if (step == 1) {
                        Text(
                            text = "Enter your email address",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email address") },
                            placeholder = { Text("name@example.com") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_otp_input"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        GlassGradientButton(
                            onClick = {
                                if (!isEmailValid) {
                                    statusMessage = "Enter a valid email address."
                                    return@GlassGradientButton
                                }
                                cooldown = 60
                                step = 2
                                val msg = "Email OTP backend is disabled in Mobile-Only phase. No real code was dispatched to ${email.trim()}."
                                statusMessage = msg
                                onShowNotice(msg)
                            },
                            fullWidth = true,
                            modifier = Modifier.testTag("email_otp_send_button"),
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Check Email OTP Status")
                        }
                    } else {
                        Text(
                            text = "6-digit verification code",
                            style = MaterialTheme.typography.titleSmall,
                            color = LufashColors.InkPrimary,
                        )
                        Text(
                            text = "Target: ${email.trim()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.InkMuted,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("6-digit code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_otp_code_input"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        GlassGradientButton(
                            onClick = {
                                if (otpCode.length != 6) {
                                    statusMessage = "Enter a 6-digit code to validate the format."
                                    return@GlassGradientButton
                                }
                                val msg = "Verification blocked: server-side Email OTP verification is disabled in Mobile-Only phase."
                                statusMessage = msg
                                onShowNotice(msg)
                            },
                            fullWidth = true,
                            modifier = Modifier.testTag("email_otp_verify_button"),
                        ) {
                            Text("Verify Code")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassGradientButton(
                                onClick = { step = 1 },
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("email_otp_change_button"),
                            ) {
                                Text("Change Email")
                            }
                            GlassGradientButton(
                                onClick = {
                                    cooldown = 60
                                    val msg = "Resend unavailable: Email OTP service is disabled in Mobile-Only phase."
                                    statusMessage = msg
                                    onShowNotice(msg)
                                },
                                enabled = cooldown == 0,
                                variant = GlassButtonVariant.Subtle,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("email_otp_resend_button"),
                            ) {
                                Text(if (cooldown > 0) "Wait ${cooldown}s" else "Resend")
                            }
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LufashColors.StatusWarningBg)
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PhoneOtpLoginScreen(
    isLinkMode: Boolean,
    onBack: () -> Unit,
    onShowNotice: (String) -> Unit,
) {
    var selectedCountry by remember { mutableStateOf(VideoModels.SUPPORTED_COUNTRY_CODES.first()) }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var phoneDigits by remember { mutableStateOf("") }
    var cooldown by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000L)
            cooldown -= 1
        }
    }

    val validLength = phoneDigits.length in selectedCountry.minDigits..selectedCountry.maxDigits
    val maskedPreview = remember(selectedCountry, phoneDigits) {
        if (phoneDigits.length >= 4) {
            "${selectedCountry.dialCode} ${"•".repeat((phoneDigits.length - 4).coerceAtLeast(2))}${phoneDigits.takeLast(4)}"
        } else {
            "${selectedCountry.dialCode} ${phoneDigits.ifEmpty { "••••••••••" }}"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            GlassIconChipButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.back_content_description),
                modifier = Modifier.testTag("phone_otp_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(if (isLinkMode) R.string.link_phone_title else R.string.phone_signin_title),
                style = MaterialTheme.typography.titleMedium,
                color = LufashColors.InkPrimary,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(text = "SMS OFF", tone = BadgeTone.Warning)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(variant = GlassCardVariant.Warning, contentPadding = PaddingValues(14.dp)) {
                    Text(
                        text = "SMS OTP Disabled in Mobile-Only Phase",
                        style = MaterialTheme.typography.labelLarge,
                        color = LufashColors.StatusWarning,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "You can validate international number formatting below, but real SMS OTP delivery requires Firebase Phone Auth / server setup which is intentionally disabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LufashColors.InkSecondary,
                    )
                }

                GlassCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "Country Code & Mobile Number",
                        style = MaterialTheme.typography.titleSmall,
                        color = LufashColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LufashColors.GlassWhite.copy(alpha = 0.92f))
                                .border(1.dp, LufashColors.SlateBorder, RoundedCornerShape(12.dp))
                                .clickable { countryMenuExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .testTag("phone_country_picker"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${selectedCountry.name} (${selectedCountry.dialCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LufashColors.InkPrimary,
                            )
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select country code")
                        }
                        DropdownMenu(
                            expanded = countryMenuExpanded,
                            onDismissRequest = { countryMenuExpanded = false },
                        ) {
                            VideoModels.SUPPORTED_COUNTRY_CODES.forEach { country ->
                                DropdownMenuItem(
                                    text = { Text("${country.name} (${country.dialCode}) · ${country.minDigits}-${country.maxDigits} digits") },
                                    onClick = {
                                        selectedCountry = country
                                        phoneDigits = phoneDigits.take(country.maxDigits)
                                        countryMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = phoneDigits,
                        onValueChange = { phoneDigits = it.filter { ch -> ch.isDigit() }.take(selectedCountry.maxDigits) },
                        label = { Text("Mobile digits (${selectedCountry.minDigits}-${selectedCountry.maxDigits})") },
                        prefix = { Text("${selectedCountry.dialCode} ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_digits_input"),
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(LufashColors.GlassCool)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Masked E.164:", style = MaterialTheme.typography.labelSmall, color = LufashColors.InkMuted)
                        Text(maskedPreview, style = MaterialTheme.typography.labelLarge, color = LufashColors.InkPrimary)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    GlassGradientButton(
                        onClick = {
                            if (!validLength) {
                                statusMessage = "Enter ${selectedCountry.minDigits}–${selectedCountry.maxDigits} digits for ${selectedCountry.name}."
                                return@GlassGradientButton
                            }
                            cooldown = 60
                            val msg = "SMS OTP delivery is disabled in Mobile-Only phase. No message was sent to $maskedPreview."
                            statusMessage = msg
                            onShowNotice(msg)
                        },
                        enabled = cooldown == 0,
                        fullWidth = true,
                        modifier = Modifier.testTag("phone_otp_send_button"),
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(if (cooldown > 0) "Cooldown (${cooldown}s)" else "Check SMS OTP Status")
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(LufashColors.StatusWarningBg)
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}
