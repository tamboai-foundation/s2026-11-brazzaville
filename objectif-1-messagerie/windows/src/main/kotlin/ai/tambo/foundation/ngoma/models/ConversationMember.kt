
package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class ConversationMember : TModel<ConversationMember>() {

    var user = ModelField(User::class)
    var conversation = ModelField(Conversation::class)
    var joinedAt = TimeField()

    @TMignore var user_ by user
    @TMignore var conversation_ by conversation
    @TMignore var joinedAt_ by joinedAt

    companion object {
        val tms by lazy { Tms(ConversationMember::class) }
    }
}
