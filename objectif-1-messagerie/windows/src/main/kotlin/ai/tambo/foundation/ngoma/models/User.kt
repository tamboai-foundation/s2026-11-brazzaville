package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms
import ai.tambo.tmodeler.field.media.FileField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.field.advanced.BoolField
class User : TModel<User>() {

    var username = TextField().default("").unique()
    var fullName = TextField().default("")
    var email = TextField().default("").unique()
    var phone = TextField().default("")
    var passwordHash = TextField().default("")
    var bio = TextField().default("")
    var avatar = FileField()
    var isActive = BoolField()
    var createdAt = TimeField()
    var updatedAt = TimeField()
    @TMignore var username_ by username
    @TMignore var fullName_ by fullName
    @TMignore var email_ by email
    @TMignore var phone_ by phone
    @TMignore var passwordHash_ by passwordHash
    @TMignore var bio_ by bio
    @TMignore var avatar_ by avatar
    @TMignore var isActive_ by isActive
    @TMignore var createdAt_ by createdAt
    @TMignore var updatedAt_ by updatedAt
    companion object {
        val tms by lazy { Tms(User::class) }
    }
}

