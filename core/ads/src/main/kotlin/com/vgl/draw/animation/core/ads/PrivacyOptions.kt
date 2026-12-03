package com.vgl.draw.animation.core.ads

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

// Skeleton for the tests written first (plan T-016, step 3).
@Composable
fun rememberPrivacyOptions(): (() -> Unit)? = null

@Composable
internal fun rememberPrivacyOptions(required: StateFlow<Boolean>, open: () -> Unit): (() -> Unit)? = null
