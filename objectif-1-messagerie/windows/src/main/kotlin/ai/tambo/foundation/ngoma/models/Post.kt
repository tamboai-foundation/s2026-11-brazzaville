
package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.field.media.FileField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.advanced.TimeField
import ai.tambo.tmodeler.field.advanced.EnumField
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.ms.Tms

enum class MediaKind {
    NONE,
    IMAGE,
    VIDEO
}

class Post : TModel<Post>() {

    var caption = TextField().default("")
    var media = FileField()
    var mediaKind = EnumField(arrayOf(MediaKind.NONE, MediaKind.IMAGE, MediaKind.VIDEO))
    var author = ModelField(User::class)
    var publishedAt = TimeField()
    var editedAt = TimeField()

    @TMignore var caption_ by caption
    @TMignore var media_ by media
    @TMignore var mediaKind_ by mediaKind
    @TMignore var author_ by author
    @TMignore var publishedAt_ by publishedAt
    @TMignore var editedAt_ by editedAt

    companion object {
        val tms by lazy { Tms(Post::class) }
    }
}