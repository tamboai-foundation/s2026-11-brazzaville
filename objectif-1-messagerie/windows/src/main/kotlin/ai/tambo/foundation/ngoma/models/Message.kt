package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Message : TModel<Message>() {

    var text = TextField().default("")
    var author = ModelField(User::class)
    var conversation = ModelField(Conversation::class)
    var replyTo = ModelField(Message::class)
    var sentAt = TimeField()
    var editedAt = TimeField()
    var isDeleted = BoolField()

    @TMignore var text_ by text
    @TMignore var author_ by author
    @TMignore var conversation_ by conversation
    @TMignore var replyTo_ by replyTo
    @TMignore var sentAt_ by sentAt
    @TMignore var editedAt_ by editedAt
    @TMignore var isDeleted_ by isDeleted

    companion object {
        val tms by lazy { Tms(Message::class) }
    }
}

