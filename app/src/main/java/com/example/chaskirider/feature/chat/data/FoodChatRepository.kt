package com.example.chaskirider.feature.chat.data

import com.example.chaskirider.feature.chat.domain.*
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

private data class Request(val action: String, val offerId: String, val afterSequence: Long? = null,
    val clientMessageId: String? = null, val text: String? = null)
private data class Message(val messageId: String, val sequence: Long, val senderRole: String,
    val text: String, val createdAt: java.util.Date)
private data class Page(val status: String, val messages: List<Message>, val nextAfterSequence: Long?, val hasMore: Boolean)
private interface Api {
    @POST("riderDispatch") suspend fun read(@Header("Authorization") token: String, @Body request: Request): Page
    @POST("riderDispatch") suspend fun send(@Header("Authorization") token: String, @Body request: Request): retrofit2.Response<Unit>
}

class FoodChatRepository(private val local: OrderChatRepository) : OrderChatRepository {
    private val api = Retrofit.Builder().baseUrl("https://us-central1-chaski-rider.cloudfunctions.net/")
        .addConverterFactory(GsonConverterFactory.create()).build().create(Api::class.java)

    private suspend fun token(uid: String): String {
        val user = requireNotNull(FirebaseAuth.getInstance().currentUser?.takeIf { it.uid == uid })
        return "Bearer " + requireNotNull(user.getIdToken(false).await().token)
    }

    override fun observe(uid: String, orderId: String, channel: ChatChannel) =
        if (channel != ChatChannel.CUSTOMER) local.observe(uid, orderId, channel) else flow {
            var cursor = 0L
            val messages = linkedMapOf<String, ChatMessage>()
            while (true) {
                val page = try { api.read(token(uid), Request("chat_read", orderId, cursor)) }
                catch (e: retrofit2.HttpException) {
                    if (e.code() in listOf(403,404,409)) emit(ChatConversation(emptyList(), notice = "Chat cerrado"))
                    throw e
                }
                if (page.status != "OPEN") {
                    messages.clear()
                    cursor = 0
                    emit(ChatConversation(emptyList(), notice = when (page.status) {
                        "CLOSED" -> "Chat cerrado"
                        "NOT_STARTED" -> "Esperando apertura del chat"
                        else -> "Chat del cliente no disponible"
                    }))
                    if (page.status == "CLOSED") break
                } else {
                    for (m in page.messages) {
                        val rider = m.senderRole == "RIDER"
                        val role = if (rider) ChatSenderRole.RIDER else ChatSenderRole.CUSTOMER
                        val timestamp = m.createdAt.time
                        messages[m.messageId] = ChatMessage(m.messageId, orderId, channel,
                            if (rider) "Tú" else "Cliente", role, m.text, timestamp)
                    }
                    if (page.hasMore) check((page.nextAfterSequence ?: 0) > cursor)
                    cursor = page.nextAfterSequence ?: page.messages.lastOrNull()?.sequence ?: cursor
                    emit(ChatConversation(messages.values.toList()))
                    if (page.hasMore) continue
                }
                delay(4000)
            }
        }

    override suspend fun send(uid: String, orderId: String, channel: ChatChannel, messageId: String, body: String) {
        if (channel != ChatChannel.CUSTOMER) return local.send(uid, orderId, channel, messageId, body)
        require(body.trim().length in 1..500)
        val response = api.send(token(uid), Request("chat_send", orderId, clientMessageId = messageId, text = body.trim()))
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
    }
}
