package ai.tambo.foundation.ngoma

import ai.tambo.foundation.ngoma.bridge.Passwords
import ai.tambo.foundation.ngoma.models.Conversation
import ai.tambo.foundation.ngoma.models.ConversationMember
import ai.tambo.foundation.ngoma.models.Message
import ai.tambo.foundation.ngoma.models.MediaKind
import ai.tambo.foundation.ngoma.models.MessageReaction
import ai.tambo.foundation.ngoma.models.Post
import ai.tambo.foundation.ngoma.models.PostComment
import ai.tambo.foundation.ngoma.models.PostLike
import ai.tambo.foundation.ngoma.models.User
import ai.tambo.tmodeler.ms.ext.*
import ai.tambo.tmodeler.field.operation.*
import ai.tambo.tmodeler.scheduler.TGate
import ai.tambo.tmodeler.scheduler.TmsScope
import kotlinx.coroutines.runBlocking

/**
 * Données de démonstration (étape 5 du dossier) : 5 utilisateurs, 2 conversations, 5 publications,
 * likes, commentaires et une réponse. Créées UNIQUEMENT si le compte de démonstration awa@ngoma.test n'existe pas encore.
 *
 * Comptes de démonstration (mot de passe : demo123) :
 *   awa@ngoma.test · kofi@ngoma.test · fatou@ngoma.test · moussa@ngoma.test · aicha@ngoma.test
 */
object Seed {
    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L
    private const val MINUTE = 60_000L
    private const val PASSWORD = "demo123"

    fun runIfEmpty() {
        runBlocking {
            TGate.dataResult(Unit) {
                runCatching {
                    val t = User.tms.lambda
                    val demo = User.tms.with(t).lazy().filter(t.identifier eq "awa@ngoma.test").build()
                    println("[Seed] utilisateurs en base : ${User.tms.all().size} ; compte de démonstration présent : ${demo.isNotEmpty()}")
                    if (demo.isEmpty()) {
                        populate()
                        println("[Seed] données de démonstration créées (mot de passe : $PASSWORD)")
                    } else {
                        println("[Seed] rien à faire")
                    }
                }.onFailure {
                    println("[Seed] ERREUR : ${it.message}")
                    it.printStackTrace()
                }
                Unit
            }
        }
    }

    context(TmsScope)
    private fun populate() {
        val now = System.currentTimeMillis()

        fun user(identifier: String, name: String, bio: String, daysAgo: Long): User {
            val salt = Passwords.newSalt()
            val u = User()
            u.identifier_ = identifier
            u.name_ = name
            u.bio_ = bio
            u.salt_ = salt
            u.passwordHash_ = Passwords.hash(PASSWORD, salt)
            u.joinedAt_ = now - daysAgo * DAY
            u.save()
            return u
        }

        fun conversation(title: String, members: List<User>, daysAgo: Long): Conversation {
            val c = Conversation()
            c.title_ = title
            c.createdAt_ = now - daysAgo * DAY
            c.save()
            members.forEach {
                val m = ConversationMember()
                m.conversation_ = c
                m.user_ = it
                m.joinedAt_ = c.createdAt_
                m.save()
            }
            return c
        }

        fun say(c: Conversation, author: User, text: String, ago: Long, replyTo: Message? = null): Message {
            val m = Message()
            m.conversation_ = c
            m.author_ = author
            m.text_ = text
            m.time_ = now - ago
            if (replyTo != null) m.replyTo_ = replyTo
            m.save()
            return m
        }

        fun post(author: User, caption: String, ago: Long): Post {
            val p = Post()
            p.author_ = author
            p.caption_ = caption
            p.mediaPath_ = ""
            p.mediaKind_ = MediaKind.NONE
            p.time_ = now - ago
            p.save()
            return p
        }

        fun like(p: Post, u: User, ago: Long) {
            val l = PostLike()
            l.post_ = p
            l.user_ = u
            l.time_ = now - ago
            l.save()
        }

        fun comment(p: Post, author: User, text: String, ago: Long, parent: PostComment? = null): PostComment {
            val c = PostComment()
            c.post_ = p
            c.author_ = author
            c.text_ = text
            c.time_ = now - ago
            if (parent != null) c.parent_ = parent
            c.save()
            return c
        }

        // ---------- utilisateurs ----------
        val awa = user("awa@ngoma.test", "Awa Traoré", "Développeuse mobile, Bamako.", 30)
        val kofi = user("kofi@ngoma.test", "Kofi Mensah", "Design et vidéo, Accra.", 20)
        val fatou = user("fatou@ngoma.test", "Fatou Diop", "Étudiante en informatique, Dakar.", 12)
        val moussa = user("moussa@ngoma.test", "Moussa Keita", "Cybersécurité.", 5)
        val aicha = user("aicha@ngoma.test", "Aïcha Bello", "Passionnée de musique et de code.", 2)

        // ---------- conversations ----------
        val equipe = conversation("Équipe NGoma", listOf(awa, kofi, fatou, moussa, aicha), 2)
        val bienvenue = say(equipe, kofi, "Bienvenue dans l'équipe NGoma.", 26 * HOUR)
        say(equipe, awa, "Merci, content d'être là !", 25 * HOUR, replyTo = bienvenue)
        say(equipe, fatou, "On teste la messagerie aujourd'hui ?", 3 * HOUR)
        val merci = say(equipe, moussa, "Oui, je prépare les scénarios de test.", 2 * HOUR)
        MessageReaction().also { it.message_ = merci; it.user_ = awa; it.emoji_ = "👍"; it.time_ = now - HOUR; it.save() }
        MessageReaction().also { it.message_ = merci; it.user_ = kofi; it.emoji_ = "👍"; it.time_ = now - 50 * MINUTE; it.save() }

        val direct = conversation("Kofi Mensah", listOf(awa, kofi), 1)
        say(direct, awa, "Salut Kofi ! Tu as vu le nouveau projet ?", 90 * MINUTE)
        say(direct, kofi, "Oui, on commence demain matin.", 80 * MINUTE)
        say(direct, awa, "Parfait, je prépare les maquettes.", 70 * MINUTE)

        // ---------- publications ----------
        val p1 = post(awa, "Ma première application de messagerie, étape par étape ✨", 1 * HOUR)
        val p2 = post(kofi, "Un petit tour dans les coulisses de notre équipe 🎬", 2 * HOUR)
        val p3 = post(fatou, "Astuce du jour : tester chaque écran avant de le montrer.", 6 * HOUR)
        val p4 = post(moussa, "Pourquoi on chiffre les messages ? Explication en 30 secondes.", 25 * HOUR)
        val p5 = post(aicha, "Bienvenue sur NGoma 👋", 50 * HOUR)

        like(p1, kofi, 50 * MINUTE); like(p1, fatou, 40 * MINUTE); like(p1, moussa, 30 * MINUTE)
        like(p2, awa, 100 * MINUTE)
        like(p3, awa, 5 * HOUR); like(p3, kofi, 5 * HOUR); like(p3, moussa, 4 * HOUR); like(p3, aicha, 4 * HOUR)
        like(p5, awa, 40 * HOUR); like(p5, kofi, 40 * HOUR)

        // ---------- commentaires ----------
        val bravo = comment(p1, kofi, "Bravo, très clair !", 50 * MINUTE)
        comment(p1, fatou, "Merci pour le partage 🙏", 47 * MINUTE)
        comment(p1, awa, "Merci Kofi !", 42 * MINUTE, parent = bravo)
    }
}