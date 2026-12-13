package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.onGoogleSignInClicked
import com.example.ui.theme.CharcoalInk
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.LavenderTint
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.OrbBlush
import com.example.ui.theme.OrbPlum
import com.example.ui.theme.PeachAccent
import com.example.ui.theme.PureSurface
import com.example.ui.theme.SoftCanvas

/**
 * Radiant floating orb inspired directly by the user's design reference.
 * Reusable across AuthScreen, Onboarding, and the Home Live Hero Card.
 */
@Composable
fun ReplayAuraOrb(
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    showEyes: Boolean = true
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Soft ambient lavender-peach halo beneath the orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        IndigoPrimary.copy(alpha = 0.24f),
                        PeachAccent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(center.x, center.y + radius * 0.25f),
                    radius = radius * 1.15f
                ),
                radius = radius * 1.15f,
                center = Offset(center.x, center.y + radius * 0.2f)
            )

            // Main iridescent sphere (blush + periwinkle + apricot + plum core)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbPlum,
                        OrbBlush.copy(alpha = 0.92f),
                        IndigoPrimary.copy(alpha = 0.78f),
                        Color.White.copy(alpha = 0.85f)
                    ),
                    center = Offset(center.x - radius * 0.1f, center.y + radius * 0.05f),
                    radius = radius * 0.95f
                ),
                radius = radius * 0.84f,
                center = center
            )

            // Warm apricot lower-left light bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        PeachAccent.copy(alpha = 0.88f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - radius * 0.3f, center.y + radius * 0.45f),
                    radius = radius * 0.58f
                ),
                radius = radius * 0.84f,
                center = center
            )

            // Cool periwinkle upper-right rim bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        IndigoPrimary.copy(alpha = 0.78f),
                        Color.Transparent
                    ),
                    center = Offset(center.x + radius * 0.44f, center.y - radius * 0.2f),
                    radius = radius * 0.62f
                ),
                radius = radius * 0.84f,
                center = center
            )

            // Specular highlight arc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - radius * 0.34f, center.y - radius * 0.42f),
                    radius = radius * 0.45f
                ),
                radius = radius * 0.84f,
                center = center
            )

            if (showEyes) {
                // Playful dual chevron/soundwave peaks matching the reference character
                val eyeW = radius * 0.16f
                val eyeH = radius * 0.26f
                val eyeY = center.y - radius * 0.05f
                val leftX = center.x - radius * 0.22f
                val rightX = center.x + radius * 0.22f

                listOf(leftX, rightX).forEach { ex ->
                    val path = Path().apply {
                        moveTo(ex, eyeY - eyeH * 0.6f)
                        lineTo(ex + eyeW * 0.85f, eyeY + eyeH * 0.48f)
                        quadraticTo(ex, eyeY + eyeH * 0.22f, ex - eyeW * 0.85f, eyeY + eyeH * 0.48f)
                        close()
                    }
                    drawPath(path = path, color = Color.White.copy(alpha = 0.96f), style = Fill)
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    autoAttemptSilentSignIn: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(autoAttemptSilentSignIn) {
        if (autoAttemptSilentSignIn) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = { /* Interactive button remains visible */ },
                scope = scope
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SoftCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("auth_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top subtle pill badge
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PureSurface,
                border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = IndigoPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "REPLAY • Live Cloud Journal",
                        style = MaterialTheme.typography.labelMedium,
                        color = IndigoPrimary
                    )
                }
            }

            // Center editorial title + floating iridescent orb
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("Your ")
                        withStyle(SpanStyle(color = IndigoPrimary)) {
                            append("Live Music")
                        }
                        append("\nJournal for\nEvery Spin")
                    },
                    style = MaterialTheme.typography.displayMedium.copy(
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = CharcoalInk,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))

                Box(contentAlignment = Alignment.Center) {
                    ReplayAuraOrb(size = 220.dp, showEyes = true)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PureSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-8).dp, y = 10.dp)
                    ) {
                        Text(
                            text = "Live!",
                            style = MaterialTheme.typography.titleSmall,
                            color = CharcoalInk,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Bottom description + primary pill CTA matching reference
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Sync live Spotify playback, archive your full listening history in Firebase, and unlock monthly Wrapped stories.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PureSurface,
                        contentColor = CharcoalInk
                    ),
                    border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.2f)),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = IndigoPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.titleMedium,
                            color = CharcoalInk
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = IndigoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
