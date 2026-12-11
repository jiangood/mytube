package com.jiangood.mytube.link

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.jiangood.mytube.R
import com.jiangood.mytube.data.extractor.MyTubeDownloader
import com.jiangood.mytube.ui.theme.MyTubeTheme

class RecaptchaActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: "https://www.youtube.com"
        CookieManager.getInstance().setAcceptCookie(true)

        setContent {
            MyTubeTheme {
                RecaptchaScreen(
                    url = url,
                    onDone = {
                        CookieManager.getInstance().flush()
                        RecaptchaStore.setCookie(
                            CookieManager.getInstance().getCookie("https://www.youtube.com"),
                        )
                        RecaptchaStore.clearChallenge()
                        setResult(RESULT_OK)
                        finish()
                    },
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        const val EXTRA_URL = "verification_url"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
// reCAPTCHA verification requires JavaScript; this WebView only loads the
// verification URL supplied by the extractor.
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RecaptchaScreen(
    url: String,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.verification)) },
                actions = {
                    TextButton(onClick = onDone) {
                        Text(stringResource(R.string.done))
                    }
                },
            )
        },
    ) { padding ->
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = MyTubeDownloader.USER_AGENT
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    loadUrl(url)
                }
            },
            modifier = Modifier.padding(padding),
        )
    }
}

