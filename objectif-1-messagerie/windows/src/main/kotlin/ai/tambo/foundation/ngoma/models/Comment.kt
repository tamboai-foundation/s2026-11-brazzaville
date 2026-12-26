
package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

class Comment : TModel<Comment>() {

    var text = TextField().default("")
    var author = ModelField(User::class)
    var post = ModelField(Post::class)
    var parent = ModelField(Comment::class)
    var createdAt = TimeField()
    var editedAt = TimeField()
    var isDeleted = BoolField()

    @TMignore var text_ by text
    @TMignore var author_ by author
    @TMignore var post_ by post
    @TMignore var parent_ by parent
    @TMignore var createdAt_ by createdAt
    @TMignore var editedAt_ by editedAt
    @TMignore var isDeleted_ by isDeleted

    companion object {
        val tms by lazy{ Tms(Comment::class) }
    }
}
