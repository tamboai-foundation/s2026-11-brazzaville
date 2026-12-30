package ai.tambo.foundation.ngoma.models

import ai.tambo.tmodeler.field.advanced.BoolField
import ai.tambo.tmodeler.field.advanced.EnumField
import ai.tambo.tmodeler.field.advanced.ModelField
import ai.tambo.tmodeler.field.common.IntField      // TODO: vérifier le chemin d'import d'IntField
import ai.tambo.tmodeler.field.common.TextField
import ai.tambo.tmodeler.model.TMignore
import ai.tambo.tmodeler.model.TModel
import ai.tambo.tmodeler.ms.Tms

// ------------------------------------------------------------------
// NGoma — SI-M01 : 10 modèles TModeler (dossier de conception v1.0)
//
// - La clé primaire "id" de chaque entité = _id fourni par TModel.
// - Dates = Long en millisecondes epoch (comme dans les DTOs des Bridges),
//   donc IntField (une valeur Long). Jamais de FloatField pour un timestamp.
// - Tous les TextField / BoolField / IntField ont un .default(...) :
//   une valeur null lue en base ferait planter la lecture.
// - Les champs « facultatifs » sont : une relation non renseignée
//   (tester x.available()), ou editedAt nullable.
// - Unicités composites (conversation+user, message+user, post+user,
//   comment+user) : non exprimables par un champ, vérifiées dans les
//   Bridges avant écriture (règle R22 du dossier).
// ------------------------------------------------------------------

enum class MediaKind { NONE, IMAGE, VIDEO }

/** 4.1 Personne inscrite. identifier = téléphone OU e-mail, unique. */
class User : TModel<User>() {
    var identifier   = TextField().unique().notNull().default("")
    var name         = TextField().notNull().default("")
    var bio          = TextField().default("")
    var passwordHash = TextField().notNull().default("")   // PBKDF2, jamais exposé à l'UI
    var salt         = TextField().notNull().default("")   // sel aléatoire propre à l'utilisateur
    var joinedAt     = IntField().default(0)

    @TMignore var identifier_   by identifier
    @TMignore var name_         by name
    @TMignore var bio_          by bio
    @TMignore var passwordHash_ by passwordHash
    @TMignore var salt_         by salt
    @TMignore var joinedAt_     by joinedAt

    companion object { val tms by lazy { Tms(User::class) } }
}

/** 4.2 Fil de discussion. Les réglages personnels sont sur ConversationMember. */
class Conversation : TModel<Conversation>() {
    var title     = TextField().default("")
    var createdAt = IntField().default(0)

    @TMignore var title_     by title
    @TMignore var createdAt_ by createdAt

    companion object { val tms by lazy { Tms(Conversation::class) } }
}

/** 4.3 Lien User <-> Conversation + réglages PAR utilisateur. Unique (conversation, user). */
class ConversationMember : TModel<ConversationMember>() {
    var conversation = ModelField(Conversation::class)
    var user         = ModelField(User::class)
    var joinedAt     = IntField().default(0)
    var pinned       = BoolField().default(false)
    var muted        = BoolField().default(false)
    var archived     = BoolField().default(false)
    var lastReadAt   = IntField().default(0)        // sert à calculer les non-lus

    @TMignore var conversation_ by conversation
    @TMignore var user_         by user
    @TMignore var joinedAt_     by joinedAt
    @TMignore var pinned_       by pinned
    @TMignore var muted_        by muted
    @TMignore var archived_     by archived
    @TMignore var lastReadAt_   by lastReadAt

    companion object { val tms by lazy { Tms(ConversationMember::class) } }
}

/**
 * 4.4 Message. replyTo = message de la MÊME conversation (auto-référence, facultative).
 * Suppression = soft delete (deleted = true ; le DTO renvoie text = "").
 */
class Message : TModel<Message>() {
    var conversation = ModelField(Conversation::class)
    var author       = ModelField(User::class)
    var text         = TextField().notNull().default("")
    var time         = IntField().default(0)
    var replyTo      = ModelField(Message::class)   // facultatif : replyTo.available()
    var editedAt     = IntField().nullable()        // null = jamais modifié
    var deleted      = BoolField().default(false)

    @TMignore var conversation_ by conversation
    @TMignore var author_       by author
    @TMignore var text_         by text
    @TMignore var time_         by time
    @TMignore var replyTo_      by replyTo
    @TMignore var editedAt_     by editedAt
    @TMignore var deleted_      by deleted

    companion object { val tms by lazy { Tms(Message::class) } }
}

/** 4.5 Réaction emoji. Unique (message, user) : une réaction par personne. */
class MessageReaction : TModel<MessageReaction>() {
    var message = ModelField(Message::class)
    var user    = ModelField(User::class)
    var emoji   = TextField().notNull().default("")
    var time    = IntField().default(0)

    @TMignore var message_ by message
    @TMignore var user_    by user
    @TMignore var emoji_   by emoji
    @TMignore var time_    by time

    companion object { val tms by lazy { Tms(MessageReaction::class) } }
}

/** 4.6 Publication : légende non vide OU média. mediaKind cohérent avec mediaPath. */
class Post : TModel<Post>() {
    var author    = ModelField(User::class)
    var caption   = TextField().default("")
    var mediaPath = TextField().default("")         // nom / chemin du fichier ; "" = pas de média
    var mediaKind = EnumField(MediaKind.values()).default(MediaKind.NONE)
    var time      = IntField().default(0)
    var editedAt  = IntField().nullable()

    @TMignore var author_    by author
    @TMignore var caption_   by caption
    @TMignore var mediaPath_ by mediaPath
    @TMignore var mediaKind_ by mediaKind
    @TMignore var time_      by time
    @TMignore var editedAt_  by editedAt

    companion object { val tms by lazy { Tms(Post::class) } }
}

/** 4.7 « J'aime » sur une publication. Unique (post, user), toggle. */
class PostLike : TModel<PostLike>() {
    var post = ModelField(Post::class)
    var user = ModelField(User::class)
    var time = IntField().default(0)

    @TMignore var post_ by post
    @TMignore var user_ by user
    @TMignore var time_ by time

    companion object { val tms by lazy { Tms(PostLike::class) } }
}

/**
 * 4.8 Commentaire (ou réponse si parent renseigné).
 * Réponses sur 1 seul niveau : le parent doit être une racine, du même post.
 * Soft delete : un commentaire supprimé reste affiché s'il a des réponses vivantes.
 */
class PostComment : TModel<PostComment>() {
    var post     = ModelField(Post::class)
    var author   = ModelField(User::class)
    var text     = TextField().notNull().default("")
    var time     = IntField().default(0)
    var parent   = ModelField(PostComment::class)   // facultatif : parent.available()
    var editedAt = IntField().nullable()
    var deleted  = BoolField().default(false)

    @TMignore var post_     by post
    @TMignore var author_   by author
    @TMignore var text_     by text
    @TMignore var time_     by time
    @TMignore var parent_   by parent
    @TMignore var editedAt_ by editedAt
    @TMignore var deleted_  by deleted

    companion object { val tms by lazy { Tms(PostComment::class) } }
}

/** 4.9 « J'aime » sur un commentaire. Unique (comment, user), toggle. */
class CommentLike : TModel<CommentLike>() {
    var comment = ModelField(PostComment::class)
    var user    = ModelField(User::class)
    var time    = IntField().default(0)

    @TMignore var comment_ by comment
    @TMignore var user_    by user
    @TMignore var time_    by time

    companion object { val tms by lazy { Tms(CommentLike::class) } }
}

/** 4.10 Utilisateur connecté : UNE seule ligne (_id = 1), pour restoreSession(). */
class Session : TModel<Session>() {
    var user       = ModelField(User::class)
    var loggedInAt = IntField().default(0)

    @TMignore var user_       by user
    @TMignore var loggedInAt_ by loggedInAt

    companion object { val tms by lazy { Tms(Session::class) } }
}