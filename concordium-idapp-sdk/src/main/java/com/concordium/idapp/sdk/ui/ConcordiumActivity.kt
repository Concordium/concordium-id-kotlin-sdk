@file:OptIn(ExperimentalMaterial3Api::class)

package com.concordium.idapp.sdk.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color.Companion.White
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.concordium.idapp.sdk.R
import com.concordium.idapp.sdk.api.ConcordiumIDAppPopup
import com.concordium.idapp.sdk.common.Constants
import com.concordium.idapp.sdk.common.Constants.REQUEST_VP_V1
import com.concordium.idapp.sdk.common.handleAppDeepLink
import com.concordium.idapp.sdk.ui.model.StepItem
import com.concordium.idapp.sdk.ui.model.UiState
import com.concordium.idapp.sdk.ui.model.UserJourneyStep
import com.concordium.idapp.sdk.ui.model.UserJourneyStep.Account
import com.concordium.idapp.sdk.ui.model.UserJourneyStep.Connect
import com.concordium.idapp.sdk.ui.model.UserJourneyStep.IdVerification
import com.concordium.idapp.sdk.ui.theme.ConcordiumSdkAppTheme
import kotlinx.coroutines.launch

internal class ConcordiumSdkActivity : ComponentActivity() {

    companion object {
        const val KEY_STEP = "key_step"
        const val KEY_CODE = "key_code"
        const val KEY_URI = "key_uri"
        const val KEY_REQUEST_METHOD = "key_request_method"

        fun createIntent(
            context: Context,
            step: String,
            code: String? = null,
            walletConnectUri: String? = null,
            requestMethod: String? = null,
        ) = Intent(context, ConcordiumSdkActivity::class.java).apply {
            putExtra(KEY_STEP, step)
            putExtra(KEY_CODE, code)
            putExtra(KEY_URI, walletConnectUri)
            putExtra(KEY_REQUEST_METHOD, requestMethod)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
    }

    private val viewModel: ConcordiumViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            ConcordiumIDAppPopup.shouldCloseApp.collect {
                if (it) {
                    finish()
                }
            }
        }
        hideStartAnimation()

        if (savedInstanceState == null) {
            viewModel.initialize(intent)
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ConcordiumSdkAppTheme {
                uiState?.let {
                    SdkBottomSheet(
                        uiState = it,
                        onPopupClose = { this@ConcordiumSdkActivity.finish() },
                        onCreateAccount = { ConcordiumIDAppPopup.onCreateAccountCallbackHolder.invoke() },
                        onGenerateProof = { ConcordiumIDAppPopup.onGenerateProofCallbackHolder.invoke() },
                    )
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        hideFinishTransition()
    }

    private fun hideStartAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                0,
                0,
            )
        } else {
            overridePendingTransition(0, 0)
        }
    }

    private fun hideFinishTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE, 0, // Enter animation
                0  // Exit animation
            )
        } else {
            overridePendingTransition(0, 0)
        }
    }
}

@Composable
internal fun SdkBottomSheet(
    uiState: UiState,
    onPopupClose: () -> Unit,
    onCreateAccount: () -> Unit,
    onGenerateProof: () -> Unit,
    modifier: Modifier = Modifier,
    showBottomSheet: Boolean = true,
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
    )

    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = onPopupClose,
            sheetState = sheetState,
            dragHandle = null,
            modifier = Modifier.wrapContentSize() // 90% of screen height
        ) {
            BackHandler(enabled = true) {
                // Do nothing (ignore back press)
            }
            SdkScreen(
                uiState = uiState,
                onPopupClose = onPopupClose,
                modifier = modifier,
                onCreateAccount = onCreateAccount,
                onGenerateProof = onGenerateProof,
            )
        }
    }
}

@Composable
internal fun SdkScreen(
    uiState: UiState,
    onPopupClose: () -> Unit,
    modifier: Modifier = Modifier,
    onCreateAccount: () -> Unit = {},
    onGenerateProof: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(White),
    ) {
        HeaderSection(onClose = onPopupClose)
        StepperSection(
            currentStep = uiState.journeyStep,
            requestMethod = uiState.requestMethod,
        )
        ContentSection(
            userJourneyStep = uiState.journeyStep,
            walletConnectUri = uiState.walletConnectUri,
            requestMethod = uiState.requestMethod,
            onCreateAccount = onCreateAccount,
            onGenerateProof = onGenerateProof,
        )
        BottomSection(
            step = uiState.journeyStep,
            codeText = uiState.codeText,
            requestMethod = uiState.requestMethod,
        )
    }
}

@Composable
internal fun ContentSection(
    userJourneyStep: UserJourneyStep,
    walletConnectUri: String = "",
    requestMethod: String = "",
    onCreateAccount: () -> Unit = {},
    onGenerateProof: () -> Unit = {},
) {
    val context = LocalContext.current
    when (userJourneyStep) {
        Connect -> {
            QRCodeSection(walletConnectUri = walletConnectUri, deepLinkInvoke = {
                handleAppDeepLink("${Constants.MOBILE_URI_LINK}$walletConnectUri", context)
            })
        }

        IdVerification -> IdVerificationSection(
            isProofRequest = requestMethod == REQUEST_VP_V1,
            onCreateAccount = onCreateAccount,
            onGenerateProof = onGenerateProof,
        )

        Account -> {}
    }
}

@Composable
internal fun BottomSection(
    step: UserJourneyStep,
    codeText: String = "",
    requestMethod: String = "",
) {
    when (step) {
        Connect -> PlayStoreSection(infoText = stringResource(R.string.info_text_play_store))
        IdVerification -> {
            if (requestMethod != REQUEST_VP_V1) {
                MatchCodeSection(
                    instruction = stringResource(R.string.message_match_code_in_IDapp),
                    codeText = codeText,
                )
            }
        }

        Account -> {}
    }
}

@Composable
internal fun StepperSection(
    requestMethod: String = "",
    currentStep: UserJourneyStep, modifier: Modifier = Modifier,
) {
    StepperView(
        modifier = modifier.wrapContentWidth(),
        items = listOf(
            StepItem(selected = true, label = stringResource(R.string.step_connect_pair_app)),
            StepItem(
                selected = IdVerification <= currentStep,
                label = stringResource(R.string.step_complete_id_verification)
            ),
            StepItem(
                selected = Account <= currentStep,
                label = stringResource(
                    if (requestMethod == REQUEST_VP_V1) {
                        R.string.step_generate_proof
                    } else {
                        R.string.step_create_account
                    }
                )
            ),
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun DeepLinkInvokePreview() {
    ConcordiumSdkAppTheme {
        SdkBottomSheet(
            uiState = UiState(
                journeyStep = Connect,
                walletConnectUri = "1234"
            ),
            onPopupClose = {},
            onCreateAccount = {},
            onGenerateProof = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountCreateInvokePreview() {
    ConcordiumSdkAppTheme {
        SdkBottomSheet(
            uiState = UiState(
                journeyStep = IdVerification,
                codeText = "1234",
            ),
            onPopupClose = {},
            onCreateAccount = {},
            onGenerateProof = {},
        )
    }
}