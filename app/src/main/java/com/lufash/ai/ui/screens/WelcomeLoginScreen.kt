package com.lufash.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lufash.ai.ui.components.GlassButtonVariant
import com.lufash.ai.ui.components.GlassCard
import com.lufash.ai.ui.components.GlassCardVariant
import com.lufash.ai.ui.components.GlassGradientButton
import com.lufash.ai.ui.components.GlassLogoHalo
import com.lufash.ai.ui.theme.LufashColors

/**
 * First-launch Welcome & Login screen with three options:
 * 1. Continue with Mobile Number (OTP flow)
 * 2. Continue with Google Account (official Credential Manager + Firebase Authentication)
 * 3. Continue as Guest (full access to the exact same model selector & generation workspace)
 */
@Composable
fun WelcomeLoginScreen(
    isGoogleSignInLoading: Boolean,
    authErrorMessage: String?,
    onContinueWithMobile: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onContinueAsGuest: () -> Unit,
    workflowStatusLabel: String? = null,
    authErrorTitle: String? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassCard(
                variant = GlassCardVariant.Active,
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlassLogoHalo(size = 82.dp, spin = true)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Welcome to Lufash AI",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = LufashColors.InkPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Create cinematic AI videos with your imagination.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LufashColors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!authErrorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LufashColors.StatusWarningBg)
                            .border(1.dp, LufashColors.StatusWarningBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("welcome_auth_error_banner"),
                    ) {
                        if (!authErrorTitle.isNullOrBlank()) {
                            Text(
                                text = authErrorTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.StatusWarning,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Text(
                            text = authErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = LufashColors.StatusWarning,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // 1. Continue with Mobile Number
                GlassGradientButton(
                    onClick = onContinueWithMobile,
                    enabled = !isGoogleSignInLoading,
                    fullWidth = true,
                    minHeight = 50.dp,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.testTag("welcome_mobile_login_button"),
                ) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Continue with Mobile Number")
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Continue with Google Account (official Credential Manager + Firebase Auth)
                GlassGradientButton(
                    onClick = onContinueWithGoogle,
                    enabled = !isGoogleSignInLoading,
                    fullWidth = true,
                    minHeight = 50.dp,
                    variant = GlassButtonVariant.Subtle,
                    modifier = Modifier.testTag("welcome_google_login_button"),
                ) {
                    if (isGoogleSignInLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = LufashColors.AccentPinkSoft,
                        )
                        Text(workflowStatusLabel?.takeIf { it.isNotBlank() } ?: "Signing in with Google…")
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(LufashColors.GlassWhite.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "G",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LufashColors.AccentRoyalPurple,
                            )
                        }
                        Text("Continue with Google Account")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = LufashColors.SlateBorder)
                Spacer(modifier = Modifier.height(14.dp))

                // 3. Continue as Guest (full access to main generation studio, stays signed in until Logout)
                GlassGradientButton(
                    onClick = onContinueAsGuest,
                    enabled = !isGoogleSignInLoading,
                    fullWidth = true,
                    minHeight = 52.dp,
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier.testTag("welcome_guest_button"),
                ) {
                    Icon(Icons.Filled.PersonOutline, contentDescription = null, modifier = Modifier.size(19.dp))
                    Text("Continue as Guest")
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Google and Guest sessions stay signed in across restarts until you log out.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LufashColors.InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
