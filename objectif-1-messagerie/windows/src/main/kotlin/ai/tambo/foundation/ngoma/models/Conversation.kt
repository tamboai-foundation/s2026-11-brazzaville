package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Conversation : TModel<Conversation>() {

    var title = TextField()
    var createdAt = IntField()

    @TMignore var title_ by title
    @TMignore var createdAt_ by createdAt

    companion object {
        val tms by lazy { Tms(Conversation::class) }
    }
}