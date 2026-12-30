package ai.tambo.foundation.ngoma.bridge

import ai.tambo.foundation.ngoma.models.CommentLike
import ai.tambo.foundation.ngoma.models.MediaKind
import ai.tambo.foundation.ngoma.models.PostLike
import ai.tambo.foundation.ngoma.models.Post as PostModel
import ai.tambo.foundation.ngoma.models.PostComment as PostCommentModel
import ai.tambo.foundation.ngoma.models.User as UserModel
import ai.tambo.tmodeler.field.operation.*
import ai.tambo.tmodeler.ms.ext.*
import ai.tambo.tmodeler.scheduler.TGate
import ai.tambo.tmodeler.scheduler.TmsScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

// ------------------------------------------------------------------
// Lecture / projection (toujours dans le contexte de données TmsScope)
// ------------------------------------------------------------------

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

/** R14 : NONE sans fichier ; IMAGE si l'extension est celle d'une image ; VIDEO sinon. */
private fun kindOf(path: String?): MediaKind = when {
    path.isNullOrBlank() -> MediaKind.NONE
    path.trim().substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS -> MediaKind.IMAGE
    else -> MediaKind.VIDEO
}

/** postId -> ensemble des ids des utilisateurs qui ont aimé (une seule requête pour tout le fil). */
context(TmsScope)
private fun postLikes(): Map<Long, Set<Int>> =
    PostLike.tms.all().filter { it.post.available() && it.user.available() }
        .groupBy({ it.post_._id_ }, { it.user_._id_.toInt() })
        .mapValues { it.value.toSet() }

/** commentId -> ensemble des ids des utilisateurs qui ont aimé. */
context(TmsScope)
private fun commentLikes(): Map<Long, Set<Int>> =
    CommentLike.tms.all().filter { it.comment.available() && it.user.available() }
        .groupBy({ it.comment_._id_ }, { it.user_._id_.toInt() })
        .mapValues { it.value.toSet() }

context(TmsScope)
private fun PostModel.toDto(likes: Set<Int>) = Post(
    id = _id_,
    authorId = if (author.available()) author_._id_.toInt() else 0,   // auteur supprimé : repli côté UI
    caption = caption_,
    mediaPath = mediaPath_,
    time = time_,
    edited = (editedAt.exists() && editedAt_ > 0L),
    likes = likes,
)

context(TmsScope)
private fun PostCommentModel.toDto(likes: Set<Int>) = PostComment(
    id = _id_,
    postId = post_._id_,
    authorId = if (author.available()) author_._id_.toInt() else 0,
    text = if (deleted_) "" else text_,
    time = time_,
    parentId = if (parent.available()) parent_._id_ else null,
    edited = (editedAt.exists() && editedAt_ > 0L),
    deleted = deleted_,
    likes = likes,
)

/** Fil d'actualité : toutes les publications, la plus récente en premier. */
context(TmsScope)
private fun buildFeed(): List<Post> {
    val likes = postLikes()
    return PostModel.tms.all()
        .sortedWith(compareByDescending<PostModel> { it.time_ }.thenByDescending { it._id_ })
        .map { it.toDto(likes[it._id_] ?: emptySet()) }
}

/** Commentaires d'une publication, du plus ancien au plus récent. */
context(TmsScope)
private fun buildComments(post: PostModel): List<PostComment> {
    val t = PostCommentModel.tms.lambda
    val rows = PostCommentModel.tms.with(t).lazy().filter(t.post eq post).build()
    val likes = commentLikes()
    return rows.sortedBy { it.time_ }.map { it.toDto(likes[it._id_] ?: emptySet()) }
}

/**
 * Implémentation TModeler des publications (module 3). Règles R13 à R19 :
 * R13 légende OU média · R14 type du média · R15 édition = légende seule · R16 un like par personne (bascule) ·
 * R17 réponses sur 1 niveau, même publication · R18 auteur seul · R19 commentaire supprimé = suppression logique.
 * Suppression d'une publication : en dur, avec ses likes, commentaires et likes de commentaires.
 *
 * Réactivité : StateFlow en cache, re-requête et ré-émission après chaque modification.
 */
class VideoBridgeTm(private val account: AccountBridge) : VideoBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val feed = MutableStateFlow<List<Post>>(emptyList())
    override val posts: StateFlow<List<Post>> = feed

    private val commentFlows = ConcurrentHashMap<Long, MutableStateFlow<List<PostComment>>>()
    private val loaded = ConcurrentHashMap.newKeySet<Long>()

    private fun meId(): Int? = account.user.value?.id

    init {
        // Au démarrage et à chaque changement d'utilisateur : recharger le fil et les commentaires ouverts.
        scope.launch {
            account.user.collect {
                loaded.clear()
                refreshFeed()
                commentFlows.keys.forEach { reloadComments(it) }
            }
        }
    }

    // ---------- rechargements ----------
    private suspend fun refreshFeed() {
        feed.value = TGate.dataResult(emptyList<Post>()) { buildFeed() }
    }

    private suspend fun reloadComments(postId: Long) {
        val list: List<PostComment> = TGate.dataResult(emptyList()) {
            val p = PostModel.tms.get(postId)
            if (p == null) emptyList() else buildComments(p)
        }
        commentFlows.getOrPut(postId) { MutableStateFlow(emptyList()) }.value = list
    }

    // ---------- lecture ----------
    override fun comments(postId: Long): StateFlow<List<PostComment>> {
        val f = commentFlows.getOrPut(postId) { MutableStateFlow(emptyList()) }
        if (loaded.add(postId)) scope.launch { reloadComments(postId) }
        return f
    }

    // ---------- publications ----------
    /** Synchrone : l'interface a besoin de la publication créée. R13, R14. */
    override fun publish(caption: String, mediaPath: String?): Post {
        val me = meId() ?: throw IllegalStateException("Aucun utilisateur connecté.")
        val text = caption.trim()
        val kind = kindOf(mediaPath)
        require(text.isNotEmpty() || kind != MediaKind.NONE) { "Une publication doit contenir une légende ou un média." }
        return runBlocking {
            val r: Result<Post> = TGate.dataResult(Result.failure(IllegalStateException("Base de données indisponible."))) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val p = PostModel()
                    p.author_ = u
                    p.caption_ = text
                    p.mediaPath_ = if (kind == MediaKind.NONE) "" else (mediaPath ?: "").trim()
                    p.mediaKind_ = kind
                    p.time_ = System.currentTimeMillis()          // R20
                    p.save()
                    p.toDto(emptySet())
                }
            }
            val post = r.getOrThrow()
            refreshFeed()
            post
        }
    }

    /** R15 : on ne modifie que la légende. R18 : auteur seul. */
    override fun editPost(postId: Long, caption: String) {
        val me = meId() ?: return
        val text = caption.trim()
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val p = PostModel.tms.get(postId) ?: error("publication introuvable")
                    check(p.author.available() && p.author_._id_ == me.toLong()) { "R18 : seul l'auteur modifie sa publication" }
                    check(text.isNotEmpty() || p.mediaKind_ != MediaKind.NONE) { "R13 : légende ou média obligatoire" }
                    p.caption_ = text
                    p.editedAt_ = System.currentTimeMillis()
                    p.update()
                }.onFailure { it.printStackTrace() }
                Unit
            }
            refreshFeed()
        }
    }

    /** R18 : auteur seul. Suppression en dur avec cascade (likes, commentaires, likes de commentaires). */
    override fun removePost(postId: Long) {
        val me = meId() ?: return
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val p = PostModel.tms.get(postId) ?: error("publication introuvable")
                    check(p.author.available() && p.author_._id_ == me.toLong()) { "R18 : seul l'auteur supprime sa publication" }
                    deletePostCascade(p)
                }.onFailure { it.printStackTrace() }
                Unit
            }
            commentFlows[postId]?.value = emptyList()
            refreshFeed()
        }
    }

    /** R16 : un like par (utilisateur, publication), en bascule. */
    override fun toggleLike(postId: Long) {
        val me = meId() ?: return
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val p = PostModel.tms.get(postId) ?: error("publication introuvable")
                    val t = PostLike.tms.lambda
                    val existing = PostLike.tms.with(t).lazy().filter((t.post eq p) and (t.user eq u)).build().firstOrNull()
                    if (existing != null) existing.delete()
                    else {
                        val l = PostLike()
                        l.post_ = p
                        l.user_ = u
                        l.time_ = System.currentTimeMillis()
                        l.save()
                    }
                }.onFailure { it.printStackTrace() }
                Unit
            }
            refreshFeed()
        }
    }

    // ---------- commentaires ----------
    /** R17 : une réponse vise un commentaire de la même publication, sur 1 seul niveau (rattachée à la racine). */
    override fun addComment(postId: Long, text: String, parentId: Long?) {
        val me = meId() ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val p = PostModel.tms.get(postId) ?: error("publication introuvable")
                    val c = PostCommentModel()
                    c.post_ = p
                    c.author_ = u
                    c.text_ = body
                    c.time_ = System.currentTimeMillis()
                    if (parentId != null) {
                        val asked = PostCommentModel.tms.get(parentId) ?: error("commentaire parent introuvable")
                        val root = if (asked.parent.available()) asked.parent_ else asked   // 1 seul niveau
                        check(root.post_._id_ == postId) { "R17 : le parent doit concerner la même publication" }
                        c.parent_ = root
                    }
                    c.save()
                }.onFailure { it.printStackTrace() }
                Unit
            }
            reloadComments(postId)
        }
    }

    override fun editComment(commentId: Long, text: String) {
        val me = meId() ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            val postId = TGate.dataResult(-1L) {
                runCatching {
                    val c = PostCommentModel.tms.get(commentId) ?: error("commentaire introuvable")
                    check(c.author.available() && c.author_._id_ == me.toLong()) { "R18 : seul l'auteur modifie son commentaire" }
                    check(!c.deleted_) { "R19 : un commentaire supprimé ne peut plus être modifié" }
                    c.text_ = body
                    c.editedAt_ = System.currentTimeMillis()          // R20
                    c.update()
                    c.post_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (postId >= 0) reloadComments(postId)
        }
    }

    /** R19 : suppression logique, les réponses restent. */
    override fun removeComment(commentId: Long) {
        val me = meId() ?: return
        scope.launch {
            val postId = TGate.dataResult(-1L) {
                runCatching {
                    val c = PostCommentModel.tms.get(commentId) ?: error("commentaire introuvable")
                    check(c.author.available() && c.author_._id_ == me.toLong()) { "R18 : seul l'auteur supprime son commentaire" }
                    c.deleted_ = true
                    c.text_ = ""
                    c.update()
                    c.post_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (postId >= 0) reloadComments(postId)
        }
    }

    /** R16 : un like par (utilisateur, commentaire), en bascule. */
    override fun toggleCommentLike(commentId: Long) {
        val me = meId() ?: return
        scope.launch {
            val postId = TGate.dataResult(-1L) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val c = PostCommentModel.tms.get(commentId) ?: error("commentaire introuvable")
                    check(!c.deleted_) { "R19 : aucune action sur un commentaire supprimé" }
                    val t = CommentLike.tms.lambda
                    val existing = CommentLike.tms.with(t).lazy().filter((t.comment eq c) and (t.user eq u)).build().firstOrNull()
                    if (existing != null) existing.delete()
                    else {
                        val l = CommentLike()
                        l.comment_ = c
                        l.user_ = u
                        l.time_ = System.currentTimeMillis()
                        l.save()
                    }
                    c.post_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (postId >= 0) reloadComments(postId)
        }
    }
}
