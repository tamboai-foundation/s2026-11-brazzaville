package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Session : TModel<Session>() {

    var user = ModelField(User::class).nullable()
    var loggedInAt = IntField()

    @TMignore var user_ by user
    @TMignore var loggedInAt_ by loggedInAt

    companion object {
        val tms by lazy { Tms(Session::class) }
    }
}