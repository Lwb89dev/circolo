package io.github.lwb89dev.circolo.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
    private val signerApp = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        container.amber.deliver(result.data.takeIf { result.resultCode == RESULT_OK })
    }
    private val askSigner: (Intent) -> Unit = signerApp::launch
    private val container get() = (application as CircoloApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container.amber.attach(askSigner)
        setContent { CircoloRoot(container) }
    }

    override fun onDestroy() {
        container.amber.detach(askSigner)
        super.onDestroy()
    }
}
