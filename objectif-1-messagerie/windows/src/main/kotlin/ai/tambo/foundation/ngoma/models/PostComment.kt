package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class PostComment : TModel<PostComment>() {

    var post = ModelField(Post::class)
    var author = ModelField(User::class)
    var text = TextField()
    var time = IntField()
    var parent = ModelField(PostComment::class).nullable()
    var editedAt = IntField().nullable()
    var deleted = BoolField().default(false)

    @TMignore var post_ by post
    @TMignore var author_ by author
    @TMignore var text_ by text
    @TMignore var time_ by time
    @TMignore var parent_ by parent
    @TMignore var editedAt_ by editedAt
    @TMignore var deleted_ by deleted

    companion object {
        val tms by lazy { Tms(PostComment::class) }
    }
}