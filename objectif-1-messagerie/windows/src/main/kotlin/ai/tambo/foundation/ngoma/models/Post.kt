package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Post : TModel<Post>() {

    var author = ModelField(User::class)
    var caption = TextField().default("")
    var mediaPath = TextField().default("")
    var mediaKind = TextField().default("NONE")
    var time = IntField()
    var editedAt = IntField().nullable()

    @TMignore var author_ by author
    @TMignore var caption_ by caption
    @TMignore var mediaPath_ by mediaPath
    @TMignore var mediaKind_ by mediaKind
    @TMignore var time_ by time
    @TMignore var editedAt_ by editedAt

    companion object {
        val tms by lazy { Tms(Post::class) }
    }
}