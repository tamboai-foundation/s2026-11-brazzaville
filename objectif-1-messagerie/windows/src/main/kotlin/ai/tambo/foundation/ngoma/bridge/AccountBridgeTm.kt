package ai.tambo.foundation.ngoma.bridge

import ai.tambo.foundation.ngoma.models.Session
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

/**
 * Implémentation TModeler du compte (module 1) : inscription, connexion, session persistée,
 * profil, suppression de compte. Règles R1, R2, R3, R20, R21.
 *
 * `onMeChanged` est appelé avec l'id de l'utilisateur connecté (0 = personne) :
 * c'est lui qui alimente `ME` côté UI.
 *
 * Note : TGate.dataResult(valeurParDéfaut) avale les exceptions. On encapsule donc chaque
 * traitement dans runCatching et on renvoie un Result, pour pouvoir remonter les erreurs
 * à l'UI (AuthException).
 */
class AccountBridgeTm(private val onMeChanged: (Int) -> Unit = {}) : AccountBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val state = MutableStateFlow<User?>(null)
    override val user: StateFlow<User?> = state

    private val everyone = MutableStateFlow<List<User>>(emptyList())
    override val users: StateFlow<List<User>> = everyone

    // ---------- projections modèle -> DTO (jamais de hash ni de sel) ----------
    private fun UserModel.toDto() = User(_id_.toInt(), name_, bio_, joinedAt_)

    // ---------- session ----------
    context(TmsScope)
    private fun openSession(u: UserModel) {
        Session.tms.all().forEach { it.delete() }          // une seule ligne
        val s = Session()
        s.user_ = u
        s.loggedInAt_ = System.currentTimeMillis()
        s.save()
    }

    private suspend fun publish(dto: User?) {
        state.value = dto
        onMeChanged(dto?.id ?: 0)
        refreshUsers()
    }

    private suspend fun refreshUsers() {
        val me = state.value?.id
        everyone.value = TGate.dataResult(emptyList<User>()) {
            UserModel.tms.all().map { it.toDto() }.sortedByDescending { it.id == me }   // moi d'abord
        }
    }

    // ---------- contrat AccountBridge ----------
    override suspend fun restoreSession(): User? {
        val dto: User? = TGate.dataResult(null) {
            val s = Session.tms.all().firstOrNull()
            when {
                s == null -> null
                s.user.available() -> s.user_.toDto()
                else -> { s.delete(); null }               // session orpheline : on la vide
            }
        }
        publish(dto)
        return dto
    }

    override suspend fun login(identifier: String, password: String): User {
        val id = normalizeIdentifier(identifier)
        val r: Result<User> = TGate.dataResult(Result.failure(AuthException("Base de données indisponible."))) {
            runCatching {
                val t = UserModel.tms.lambda
                val u = UserModel.tms.with(t).lazy().filter(t.identifier eq id).build().firstOrNull()
                // Même message si l'identifiant est inconnu ou le mot de passe faux (on ne révèle rien).
                if (u == null || !Passwords.verify(password, u.salt_, u.passwordHash_))
                    throw AuthException("Identifiant ou mot de passe incorrect.")
                openSession(u)
                u.toDto()
            }
        }
        val dto = r.getOrThrow()
        publish(dto)
        return dto
    }

    override suspend fun register(name: String, identifier: String, password: String): User {
        val n = name.trim()
        val id = normalizeIdentifier(identifier)
        if (n.isEmpty()) throw AuthException("Le nom est obligatoire.")
        if (id.isEmpty()) throw AuthException("Le téléphone ou l'e-mail est obligatoire.")
        if (password.length < 6) throw AuthException("Le mot de passe doit contenir au moins 6 caractères.")

        val r: Result<User> = TGate.dataResult(Result.failure(AuthException("Base de données indisponible."))) {
            runCatching {
                val t = UserModel.tms.lambda
                // R1 : identifiant unique (vérifié avant écriture, cf. R22)
                if (UserModel.tms.with(t).lazy().filter(t.identifier eq id).build().isNotEmpty())
                    throw AuthException("Ce téléphone ou cet e-mail est déjà utilisé.")
                val salt = Passwords.newSalt()
                val u = UserModel()
                u.identifier_ = id
                u.name_ = n
                u.bio_ = ""
                u.salt_ = salt
                u.passwordHash_ = Passwords.hash(password, salt)   // R2
                u.joinedAt_ = System.currentTimeMillis()           // R20
                u.save()
                openSession(u)
                u.toDto()
            }
        }
        val dto = r.getOrThrow()
        publish(dto)
        return dto
    }

    override suspend fun logout() {
        TGate.dataResult(Unit) { Session.tms.all().forEach { it.delete() } }
        publish(null)
    }

    /** R3 : on ne modifie que l'utilisateur de la session (aucun id n'est accepté en paramètre). */
    override fun updateProfile(name: String, bio: String) {
        val me = state.value ?: return
        scope.launch {
            val dto: User? = TGate.dataResult(null) {
                UserModel.tms.get(me.id.toLong())?.let { u ->
                    name.trim().takeIf { it.isNotEmpty() }?.let { u.name_ = it }
                    u.bio_ = bio.trim()
                    u.update()
                    u.toDto()
                }
            }
            if (dto != null) publish(dto)
        }
    }

    /** Politique §7 : voir deleteUserData(). Déconnecte ensuite l'utilisateur. */
    override suspend fun deleteAccount() {
        val me = state.value ?: return
        val r: Result<Unit> = TGate.dataResult(Result.failure(AuthException("Base de données indisponible."))) {
            runCatching { deleteUserData(me.id.toLong()) }
        }
        r.getOrThrow()
        publish(null)
    }
}