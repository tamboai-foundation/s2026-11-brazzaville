//package ai.tambo.foundation.ngoma
//
//import ai.tambo.foundation.ngoma.bridge.AccountBridge
//import ai.tambo.foundation.ngoma.bridge.AccountBridgeMock
//import ai.tambo.foundation.ngoma.bridge.MessagingBridge
//import ai.tambo.foundation.ngoma.bridge.MessagingBridgeMock
//import ai.tambo.foundation.ngoma.bridge.VideoBridge
//import ai.tambo.foundation.ngoma.bridge.VideoBridgeMock
//import ai.tambo.foundation.ngoma.ui.NGomaApp
//import androidx.compose.ui.res.painterResource
//import androidx.compose.ui.unit.DpSize
//import androidx.compose.ui.unit.dp
//import androidx.compose.ui.window.Window
//import androidx.compose.ui.window.application
//import androidx.compose.ui.window.rememberWindowState
//
//// Point de bascule mock -> TModeler : remplacer ces trois instances par des implémentations TModeler.
//object Bridges {
//    val account: AccountBridge = AccountBridgeMock()
//    val messaging: MessagingBridge = MessagingBridgeMock()
//    val video: VideoBridge = VideoBridgeMock()
//}
//
//fun main() {
//    NGomaTm.start()
//    application {
//        Window(
//            onCloseRequest = ::exitApplication,
//            title = "NGoma",
//            icon = painterResource("ngoma.png"),
//            state = rememberWindowState(size = DpSize(1100.dp, 720.dp)),
//        ) {
//            NGomaApp(Bridges.account, Bridges.messaging, Bridges.video)
//        }
//    }
//}

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.bridge.AccountBridge
import ai.tambo.foundation.ngoma.bridge.AccountBridgeTm
import ai.tambo.foundation.ngoma.bridge.MessagingBridge
import ai.tambo.foundation.ngoma.bridge.MessagingBridgeMock
import ai.tambo.foundation.ngoma.bridge.VideoBridge
import ai.tambo.foundation.ngoma.bridge.VideoBridgeMock
import ai.tambo.foundation.ngoma.ui.ME
import ai.tambo.foundation.ngoma.ui.NGomaApp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

// Point de bascule mock -> TModeler.
// Étape 1 : le compte est réel ; la messagerie et les vidéos restent en mock jusqu'à leur bridge Tm.
object Bridges {
    val account: AccountBridge = AccountBridgeTm { ME = it }   // ME = id de l'utilisateur connecté (0 = personne)
    val messaging: MessagingBridge = MessagingBridgeMock()
    val video: VideoBridge = VideoBridgeMock()
}

fun main() {
    NGomaTm.start()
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
