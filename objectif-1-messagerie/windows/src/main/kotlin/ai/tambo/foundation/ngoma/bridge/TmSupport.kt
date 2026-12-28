package ai.tambo.foundation.ngoma.bridge

import ai.tambo.foundation.ngoma.models.CommentLike
import ai.tambo.foundation.ngoma.models.ConversationMember
import ai.tambo.foundation.ngoma.models.MessageReaction
import ai.tambo.foundation.ngoma.models.PostLike
import ai.tambo.foundation.ngoma.models.Session
import ai.tambo.foundation.ngoma.models.Post as PostModel
import ai.tambo.foundation.ngoma.models.PostComment as PostCommentModel
import ai.tambo.foundation.ngoma.models.User as UserModel
import ai.tambo.tmodeler.field.operation.*
import ai.tambo.tmodeler.ms.ext.*
import ai.tambo.tmodeler.scheduler.TmsScope
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// ------------------------------------------------------------------
// Outils partagés par les bridges TModeler (compte, messagerie, vidéos).
// ------------------------------------------------------------------

/** Erreur « métier » à afficher à l'utilisateur (mauvais mot de passe, identifiant déjà pris…). */
class AuthException(message: String) : Exception(message)

/** R2 : PBKDF2-HMAC-SHA256 + sel aléatoire (JDK pur, aucune dépendance). */
object Passwords {
    private const val ITERATIONS = 120_000
    private val b64 = Base64.getEncoder()

    fun newSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.let { b64.encodeToString(it) }

    fun hash(password: String, salt: String): String {
        val spec = PBEKeySpec(password.toCharArray(), Base64.getDecoder().decode(salt), ITERATIONS, 256)
        return b64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)
    }

    /** Comparaison à temps constant. */
    fun verify(password: String, salt: String, expected: String): Boolean =
        MessageDigest.isEqual(hash(password, salt).toByteArray(), expected.toByteArray())
}

/** E-mail : insensible à la casse. Téléphone : tel quel. */
internal fun normalizeIdentifier(raw: String): String = raw.trim().let { if ('@' in it) it.lowercase() else it }

/** Politique §7 : un post se supprime en dur, avec ses likes, commentaires et likes de commentaires. */
context(TmsScope)
internal fun deletePostCascade(post: PostModel) {
    val ct = PostCommentModel.tms.lambda
    val comments = PostCommentModel.tms.with(ct).lazy().filter(ct.post eq post).build()
    comments.forEach { c ->
        val lt = CommentLike.tms.lambda
        CommentLike.tms.with(lt).lazy().filter(lt.comment eq c).build().forEach { it.delete() }
    }
    comments.forEach { it.delete() }
    val pt = PostLike.tms.lambda
    PostLike.tms.with(pt).lazy().filter(pt.post eq post).build().forEach { it.delete() }
    post.delete()
}

/** Politique §7 « suppression de compte ». Les messages de l'utilisateur sont conservés. */
context(TmsScope)
internal fun deleteUserData(userId: Long) {
    val u = UserModel.tms.get(userId) ?: return

    // Ses posts : hard + cascade.
    val pt = PostModel.tms.lambda
    PostModel.tms.with(pt).lazy().filter(pt.author eq u).build().forEach { deletePostCascade(it) }

    // Ses commentaires sous les posts d'autrui : soft (les réponses des autres restent valides).
    val ct = PostCommentModel.tms.lambda
    PostCommentModel.tms.with(ct).lazy().filter(ct.author eq u).build().forEach {
        if (!it.deleted_) { it.deleted_ = true; it.text_ = ""; it.update() }
    }

    // Ses likes, réactions et participations : hard.
    val pl = PostLike.tms.lambda
    PostLike.tms.with(pl).lazy().filter(pl.user eq u).build().forEach { it.delete() }
    val cl = CommentLike.tms.lambda
    CommentLike.tms.with(cl).lazy().filter(cl.user eq u).build().forEach { it.delete() }
    val mr = MessageReaction.tms.lambda
    MessageReaction.tms.with(mr).lazy().filter(mr.user eq u).build().forEach { it.delete() }
    val cm = ConversationMember.tms.lambda
    ConversationMember.tms.with(cm).lazy().filter(cm.user eq u).build().forEach { it.delete() }

    // Session vidée, puis le compte.
    Session.tms.all().forEach { it.delete() }
    u.delete()
}