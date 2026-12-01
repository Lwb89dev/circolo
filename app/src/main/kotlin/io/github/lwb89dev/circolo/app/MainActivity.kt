package io.github.lwb89dev.circolo.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.lwb89dev.circolo.multiplayer.TableInvite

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
        // Only on a fresh start: a recreated activity still carries the intent it was started with.
        if (savedInstanceState == null) receive(intent)
        setContent { CircoloRoot(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onStart() {
        super.onStart()
        container.cameBack()
    }

    /** A table invite someone opened: it is shown, and followed only if the person says so. */
    private fun receive(intent: Intent?) {
        val link = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (TableInvite.parse(link) != null) container.invite.value = link
    }

    override fun onDestroy() {
        container.amber.detach(askSigner)
        super.onDestroy()
    }
}
