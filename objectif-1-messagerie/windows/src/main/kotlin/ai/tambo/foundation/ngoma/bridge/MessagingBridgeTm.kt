package ai.tambo.foundation.ngoma.bridge

import ai.tambo.foundation.ngoma.models.ConversationMember
import ai.tambo.foundation.ngoma.models.MessageReaction
import ai.tambo.foundation.ngoma.models.Conversation as ConversationModel
import ai.tambo.foundation.ngoma.models.Message as MessageModel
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
// Fonctions de lecture/projection (toutes dans le contexte de données TmsScope)
// ------------------------------------------------------------------

/** Ligne de participation de `u` dans `c` (null = pas membre). Filtre fait par la requête. */
context(TmsScope)
private fun memberOf(c: ConversationModel, u: UserModel): ConversationMember? {
    val t = ConversationMember.tms.lambda
    return ConversationMember.tms.with(t).lazy()
        .filter((t.conversation eq c) and (t.user eq u))
        .build().firstOrNull()
}

/** Modèle -> DTO (réactions groupées par emoji ; texte vide si supprimé ; relations lues avec available()). */
context(TmsScope)
private fun MessageModel.toDto(): Message {
    val rt = MessageReaction.tms.lambda
    val counts = MessageReaction.tms.with(rt).lazy().filter(rt.message eq this).build()
        .groupingBy { it.emoji_ }.eachCount()
    return Message(
        id = _id_,
        conversationId = conversation_._id_,
        authorId = if (author.available()) author_._id_.toInt() else 0,   // auteur supprimé : l'UI affiche « Utilisateur »
        text = if (deleted_) "" else text_,
        time = time_,
        replyToId = if (replyTo.available()) replyTo_._id_ else null,
        edited = (editedAt.exists() && editedAt_ > 0L),
        deleted = deleted_,
        reactions = counts,
    )
}

/** Conversations de l'utilisateur + dernier message de chacune. unread = règle R11. */
context(TmsScope)
private fun buildConversations(u: UserModel, me: Int): Pair<List<Conversation>, Map<Long, Message>> {
    val t = ConversationMember.tms.lambda
    val rows = ConversationMember.tms.with(t).lazy().filter(t.user eq u).build()
    val list = ArrayList<Conversation>()
    val lastMsg = HashMap<Long, Message>()
    for (m in rows) {
        if (!m.conversation.available()) continue
        val c = m.conversation_
        val mt = MessageModel.tms.lambda
        val live = MessageModel.tms.with(mt).lazy().filter(mt.conversation eq c).build().filter { !it.deleted_ }
        val unread = live.count {
            it.time_ > m.lastReadAt_ && it.author.available() && it.author_._id_.toInt() != me
        }
        live.maxByOrNull { it.time_ }?.let { lastMsg[c._id_] = it.toDto() }
        list += Conversation(c._id_, c.title_, unread, m.pinned_, m.muted_, m.archived_)
    }
    return list.sortedBy { it.id } to lastMsg
}

/** Conversation directe déjà existante (même titre) parmi celles de `u`. */
context(TmsScope)
private fun existingDirect(u: UserModel, title: String): Long? {
    val t = ConversationMember.tms.lambda
    return ConversationMember.tms.with(t).lazy().filter(t.user eq u).build()
        .firstOrNull { it.conversation.available() && it.conversation_.title_.equals(title, ignoreCase = true) }
        ?.conversation_?._id_
}

/**
 * Implémentation TModeler de la messagerie (module 2). Règles R5 à R12 :
 * R5 membres seulement · R6 création directe/groupe · R7 replyTo même conversation ·
 * R8 auteur seul · R9 soft delete · R10 une réaction par personne · R11 non-lus · R12 réglages par utilisateur.
 *
 * Réactivité : cache de StateFlow + re-requête et ré-émission après chaque modification.
 * Les erreurs de règle sont journalisées (printStackTrace) et l'écriture est annulée.
 */
class MessagingBridgeTm(private val account: AccountBridge) : MessagingBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val convs = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = convs

    private val flows = ConcurrentHashMap<Long, MutableStateFlow<List<Message>>>()
    private val loaded = ConcurrentHashMap.newKeySet<Long>()
    private val lastByConv = ConcurrentHashMap<Long, Message>()

    private fun meId(): Int? = account.user.value?.id

    init {
        // À chaque changement d'utilisateur (connexion, déconnexion) : tout recharger.
        scope.launch {
            account.user.collect {
                loaded.clear()
                refreshConversations()
                flows.keys.forEach { reload(it) }
            }
        }
    }

    // ---------- rechargements ----------
    private suspend fun refreshConversations() {
        val me = meId()
        if (me == null) { convs.value = emptyList(); lastByConv.clear(); return }
        val data: Pair<List<Conversation>, Map<Long, Message>> =
            TGate.dataResult(Pair(emptyList(), emptyMap())) {
                val u = UserModel.tms.get(me.toLong())
                if (u == null) Pair(emptyList(), emptyMap()) else buildConversations(u, me)
            }
        convs.value = data.first
        lastByConv.clear()
        lastByConv.putAll(data.second)
    }

    private suspend fun reload(conversationId: Long) {
        val me = meId()
        val list: List<Message> = TGate.dataResult(emptyList()) {
            val c = ConversationModel.tms.get(conversationId)
            val u = me?.let { UserModel.tms.get(it.toLong()) }
            if (c == null || u == null || memberOf(c, u) == null) emptyList()   // R5
            else {
                val t = MessageModel.tms.lambda
                MessageModel.tms.with(t).lazy().filter(t.conversation eq c).order(+t._id).build().map { it.toDto() }
            }
        }
        flows.getOrPut(conversationId) { MutableStateFlow(emptyList()) }.value = list
    }

    private suspend fun afterChange(conversationId: Long) {
        reload(conversationId)
        refreshConversations()
    }

    // ---------- lecture ----------
    override fun messages(conversationId: Long): StateFlow<List<Message>> {
        val f = flows.getOrPut(conversationId) { MutableStateFlow(emptyList()) }
        if (loaded.add(conversationId)) scope.launch { reload(conversationId) }
        return f
    }

    override fun lastMessage(conversationId: Long): Message? = lastByConv[conversationId]

    // ---------- messages ----------
    override fun send(conversationId: Long, text: String, replyToId: Long?) {
        val me = meId() ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val c = ConversationModel.tms.get(conversationId) ?: error("conversation introuvable")
                    check(memberOf(c, u) != null) { "R5 : vous n'êtes pas membre de cette conversation" }
                    val m = MessageModel()
                    m.conversation_ = c
                    m.author_ = u
                    m.text_ = body
                    m.time_ = System.currentTimeMillis()
                    if (replyToId != null) {
                        val r = MessageModel.tms.get(replyToId) ?: error("message cité introuvable")
                        check(r.conversation_._id_ == conversationId) { "R7 : la réponse doit rester dans la même conversation" }
                        m.replyTo_ = r
                    }
                    m.save()
                }.onFailure { it.printStackTrace() }
                Unit
            }
            afterChange(conversationId)
        }
    }

    override fun edit(messageId: Long, text: String) {
        val me = meId() ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            val convId = TGate.dataResult(-1L) {
                runCatching {
                    val m = MessageModel.tms.get(messageId) ?: error("message introuvable")
                    check(m.author.available() && m.author_._id_ == me.toLong()) { "R8 : seul l'auteur modifie son message" }
                    check(!m.deleted_) { "R9 : un message supprimé ne peut plus être modifié" }
                    m.text_ = body
                    m.editedAt_ = System.currentTimeMillis()   // R20
                    m.update()
                    m.conversation_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (convId >= 0) afterChange(convId)
        }
    }

    override fun delete(messageId: Long) {
        val me = meId() ?: return
        scope.launch {
            val convId = TGate.dataResult(-1L) {
                runCatching {
                    val m = MessageModel.tms.get(messageId) ?: error("message introuvable")
                    check(m.author.available() && m.author_._id_ == me.toLong()) { "R8 : seul l'auteur supprime son message" }
                    m.deleted_ = true          // R9 : suppression logique
                    m.text_ = ""
                    m.update()
                    m.conversation_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (convId >= 0) afterChange(convId)
        }
    }

    /** R10 : même emoji = retrait, autre emoji = remplacement, sinon ajout. */
    override fun react(messageId: Long, emoji: String) {
        val me = meId() ?: return
        if (emoji.isBlank()) return
        scope.launch {
            val convId = TGate.dataResult(-1L) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val m = MessageModel.tms.get(messageId) ?: error("message introuvable")
                    check(!m.deleted_) { "R9 : aucune action sur un message supprimé" }
                    check(memberOf(m.conversation_, u) != null) { "R5 : vous n'êtes pas membre de cette conversation" }
                    val rt = MessageReaction.tms.lambda
                    val existing = MessageReaction.tms.with(rt).lazy()
                        .filter((rt.message eq m) and (rt.user eq u)).build().firstOrNull()
                    when {
                        existing == null -> {
                            val r = MessageReaction()
                            r.message_ = m
                            r.user_ = u
                            r.emoji_ = emoji
                            r.time_ = System.currentTimeMillis()
                            r.save()
                        }
                        existing.emoji_ == emoji -> existing.delete()
                        else -> { existing.emoji_ = emoji; existing.time_ = System.currentTimeMillis(); existing.update() }
                    }
                    m.conversation_._id_
                }.onFailure { it.printStackTrace() }.getOrDefault(-1L)
            }
            if (convId >= 0) afterChange(convId)
        }
    }

    // ---------- réglages personnels (R11, R12) : sur la ligne ConversationMember de l'utilisateur ----------
    private fun setMine(conversationId: Long, change: (ConversationMember) -> Unit) {
        val me = meId() ?: return
        scope.launch {
            TGate.dataResult(Unit) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val c = ConversationModel.tms.get(conversationId) ?: error("conversation introuvable")
                    val row = memberOf(c, u) ?: error("R5 : vous n'êtes pas membre de cette conversation")
                    change(row)
                    row.update()
                }.onFailure { it.printStackTrace() }
                Unit
            }
            refreshConversations()
        }
    }

    override fun markRead(conversationId: Long) = setMine(conversationId) { it.lastReadAt_ = System.currentTimeMillis() }
    override fun setPinned(conversationId: Long, value: Boolean) = setMine(conversationId) { it.pinned_ = value }
    override fun setMuted(conversationId: Long, value: Boolean) = setMine(conversationId) { it.muted_ = value }
    override fun setArchived(conversationId: Long, value: Boolean) = setMine(conversationId) { it.archived_ = value }

    // ---------- création (R6) ----------
    /**
     * Titre = nom d'un utilisateur existant → conversation directe {moi, lui} (réutilisée si elle existe) ;
     * sinon groupe {moi}. Synchrone : l'interface a besoin de l'identifiant tout de suite.
     */
    override fun createConversation(title: String): Long {
        val me = meId() ?: throw IllegalStateException("Aucun utilisateur connecté.")
        val name = title.trim()
        require(name.isNotEmpty()) { "Le titre est obligatoire." }
        return runBlocking {
            val r: Result<Long> = TGate.dataResult(Result.failure(IllegalStateException("Base de données indisponible."))) {
                runCatching {
                    val u = UserModel.tms.get(me.toLong()) ?: error("utilisateur introuvable")
                    val ut = UserModel.tms.lambda
                    val other = UserModel.tms.with(ut).lazy().filter(ut.name eq name).build()
                        .firstOrNull { it._id_ != u._id_ }
                    if (other != null) existingDirect(u, name)?.let { return@runCatching it }

                    val c = ConversationModel()
                    c.title_ = name
                    c.createdAt_ = System.currentTimeMillis()
                    c.save()
                    (listOfNotNull(u, other)).forEach { member ->
                        val row = ConversationMember()
                        row.conversation_ = c
                        row.user_ = member
                        row.joinedAt_ = System.currentTimeMillis()
                        row.save()
                    }
                    c._id_
                }
            }
            val id = r.getOrThrow()
            refreshConversations()
            id
        }
    }
}