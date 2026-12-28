package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class User : TModel<User>() {

    var identifier = TextField().unique()
    var name = TextField()
    var bio = TextField().default("")
    var passwordHash = TextField()
    var salt = TextField()
    var joinedAt = IntField()

    @TMignore var identifier_ by identifier
    @TMignore var name_ by name
    @TMignore var bio_ by bio
    @TMignore var passwordHash_ by passwordHash
    @TMignore var salt_ by salt
    @TMignore var joinedAt_ by joinedAt

    companion object {
        val tms by lazy { Tms(User::class) }
    }
}
