//package ai.tambo.foundation.ngoma
//
//import ai.tambo.foundation.ngoma.models.Note
//import ai.tambo.tmodeler.db.Tdb
//import ai.tambo.tmodeler.extension.synchronization.core.TServerConfigBase
//import ai.tambo.tmodeler.modeler.TModeler
//import java.io.File
//
//object NGomaTm {
//    // Incrémenter pour repartir d'une base vide.
//    const val DB_VERSION = 1
//
//    fun start() {
//        File("./data/").mkdirs()
//        TModeler.start().connect(
//            Tdb.Builder()
//                .type(Tdb.Type.SQLITE)
//                .dbDir("./data/")
//                .dbName("ngoma-$DB_VERSION")
//                .server(TServerConfigBase())
//                .accept(Note().clazz().getPackage())
//                .start()!!
//        )
//        Note.tms.commit()
//    }
//}

package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.models.CommentLike
import ai.tambo.foundation.ngoma.models.Conversation
import ai.tambo.foundation.ngoma.models.ConversationMember
import ai.tambo.foundation.ngoma.models.Message
import ai.tambo.foundation.ngoma.models.MessageReaction
import ai.tambo.foundation.ngoma.models.Note
import ai.tambo.foundation.ngoma.models.Post
import ai.tambo.foundation.ngoma.models.PostComment
import ai.tambo.foundation.ngoma.models.PostLike
import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.db.Tdb
import ai.tambo.tmodeler.extension.synchronization.core.TServerConfigBase
import ai.tambo.tmodeler.modeler.TModeler
import java.io.File

object NGomaTm {
    // Incrémenter pour repartir d'une base vide (modèles modifiés, données résiduelles).
    // 2 : ajout des 10 modèles du SI (F1-15).
    const val DB_VERSION = 2

    fun start() {
        File("./data/").mkdirs()
        TModeler.start().connect(
            Tdb.Builder()
                .type(Tdb.Type.SQLITE)
                .dbDir("./data/")
                .dbName("ngoma-$DB_VERSION")
                .server(TServerConfigBase())
                .accept(Note().clazz().getPackage())   // package ...ngoma.models : Note + les 10 modèles du SI
                .start()!!
        )
        Note.tms.commit()
        User.tms.commit()
        Conversation.tms.commit()
        ConversationMember.tms.commit()
        Message.tms.commit()
        MessageReaction.tms.commit()
        Post.tms.commit()
        PostLike.tms.commit()
        PostComment.tms.commit()
        CommentLike.tms.commit()
        Session.tms.commit()
    }
}
