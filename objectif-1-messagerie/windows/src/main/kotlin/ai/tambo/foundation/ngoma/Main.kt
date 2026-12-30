package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.bridge.AccountBridge
import ai.tambo.foundation.ngoma.bridge.AccountBridgeTm
import ai.tambo.foundation.ngoma.bridge.MessagingBridge
import ai.tambo.foundation.ngoma.bridge.MessagingBridgeTm
import ai.tambo.foundation.ngoma.bridge.VideoBridge
import ai.tambo.foundation.ngoma.bridge.VideoBridgeTm
import ai.tambo.foundation.ngoma.ui.ME
import ai.tambo.foundation.ngoma.ui.NGomaApp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

// Point de bascule mock -> TModeler.
// Les trois modules sont branchés sur la base TModeler (plus aucun mock).
object Bridges {
    val account: AccountBridge = AccountBridgeTm { ME = it }   // ME = id de l'utilisateur connecté (0 = personne)
    val messaging: MessagingBridge = MessagingBridgeTm(account)
    val video: VideoBridge = VideoBridgeTm(account)
}

fun main() {
    NGomaTm.start()
    Seed.runIfEmpty()   // données de démonstration, seulement si la base est vide
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "NGoma",
            icon = painterResource("ngoma.png"),
            state = rememberWindowState(size = DpSize(1100.dp, 720.dp)),
        ) {
            NGomaApp(Bridges.account, Bridges.messaging, Bridges.video)
        }
    }
}
