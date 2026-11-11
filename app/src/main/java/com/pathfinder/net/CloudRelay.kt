package com.pathfinder.net

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Date

enum class CloudStatus(val label: String) {
    OFF("desligada"),
    WAITING("aguardando sinal"),
    ONLINE("conectada"),
}

/**
 * Internet (Firebase/Firestore) como mais um vizinho da malha: o que este aparelho cria ou
 * recebe sobe para o servidor, e o que chega do servidor entra na malha (e segue para os
 * vizinhos sem internet). Assim saem de graça o envio duplo, a ponte (gateway) e o envio do
 * que ficou guardado quando a internet volta. Cópias repetidas a malha já descarta pelo id.
 */
class CloudRelay(private val mesh: MeshCore, private val scope: CoroutineScope) {
    private val _status = MutableStateFlow(CloudStatus.OFF)
    val status: StateFlow<CloudStatus> = _status.asStateFlow()

    private var job: Job? = null
    private var listener: ListenerRegistration? = null
    @Volatile private var event: String? = null

    /** Liga a internet para o evento [eventCode] (normalizado e não vazio). */
    fun start(eventCode: String) {
        if (event == eventCode && job != null) return
        stop()
        event = eventCode
        _status.value = CloudStatus.WAITING
        job = scope.launch {
            // Sem internet no primeiro uso, o login anônimo falha: tenta de novo.
            while (FirebaseAuth.getInstance().currentUser == null) {
                runCatching { FirebaseAuth.getInstance().signInAnonymously().await() }
                    .onFailure { Log.w(TAG, "Login anônimo falhou", it); delay(RETRY_MS) }
            }
            listen(eventCode)
            mesh.onPeerConnected(ENDPOINT, ENDPOINT)
            // shortcut: sem o TTL do Firestore (exige o plano Blaze), quem limpa é o app; o que
            // venceu num evento que ninguém mais abre fica no servidor. Com Blaze: política TTL.
            while (true) {
                runCatching { deleteExpired(eventCode) }.onFailure { Log.w(TAG, "Falha ao apagar vencidas", it) }
                delay(CLEANUP_MS)
            }
        }
    }

    private suspend fun deleteExpired(code: String) {
        val expired = messages(code).whereLessThan("expiresAt", Timestamp.now()).limit(CLEANUP_BATCH).get().await()
        if (expired.isEmpty) return
        val batch = FirebaseFirestore.getInstance().batch()
        expired.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
    }

    fun stop() {
        job?.cancel()
        job = null
        listener?.remove()
        listener = null
        event = null
        mesh.onPeerDisconnected(ENDPOINT)
        _status.value = CloudStatus.OFF
    }

    /**
     * Envia uma mensagem da malha. O Firestore guarda no celular e manda quando houver sinal,
     * então a entrega conta como feita.
     */
    fun upload(bytes: ByteArray): Boolean {
        val code = event ?: return false
        val envelope = runCatching { Wire.decode(bytes) }.getOrElse { return true }
        val doc = mapOf(
            "b" to Blob.fromBytes(bytes),
            "createdAt" to envelope.createdAt,
            "expiresAt" to Timestamp(Date(MeshPolicy.expiresAt(envelope, System.currentTimeMillis()))),
        )
        messages(code).document(docId(envelope)).set(doc, SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Falha ao enviar pela internet", it) }
        return true
    }

    private fun listen(code: String) {
        listener = messages(code)
            .whereGreaterThan("expiresAt", Timestamp.now())
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Falha ao receber pela internet", error)
                    _status.value = CloudStatus.WAITING
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                _status.value = if (snap.metadata.isFromCache) CloudStatus.WAITING else CloudStatus.ONLINE
                val incoming = snap.documentChanges
                    .filter { it.type != DocumentChange.Type.REMOVED && !it.document.metadata.hasPendingWrites() }
                    .mapNotNull { it.document.getBlob("b")?.toBytes() }
                if (incoming.isNotEmpty()) scope.launch { incoming.forEach { mesh.onReceived(ENDPOINT, ENDPOINT, it) } }
            }
    }

    private fun messages(code: String) =
        FirebaseFirestore.getInstance().collection("events").document(eventKey(code)).collection("messages")

    companion object {
        private const val TAG = "CloudRelay"
        private const val RETRY_MS = 30_000L
        private const val CLEANUP_MS = 30 * 60_000L
        private const val CLEANUP_BATCH = 400L

        /** A internet é tratada como uma conexão da malha com este id. */
        const val ENDPOINT = "cloud"

        /** Caminho do evento no servidor: hash do código (o código não fica visível lá). */
        fun eventKey(code: String): String =
            MessageDigest.getInstance("SHA-256").digest("pathfinder:$code".toByteArray())
                .joinToString("") { "%02x".format(it) }.take(32)

        /** Mensagens que se substituem (ex.: posição de cada aparelho) ocupam um documento só. */
        fun docId(envelope: Envelope): String =
            (MeshPolicy.supersedeKey(envelope) ?: envelope.id).replace('/', '_')
    }
}
