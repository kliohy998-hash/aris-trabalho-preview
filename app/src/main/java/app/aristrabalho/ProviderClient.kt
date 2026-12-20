package app.aristrabalho

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ProviderException(message: String, val retryable: Boolean = false) : Exception(message)

class ProviderClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun normalizeBase(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    private fun httpError(code: Int, body: String): ProviderException {
        val detail = body.replace(Regex("\\s+"), " ").take(220)
        val retry = code >= 500
        val msg = when (code) {
            400 -> "O provedor recusou o pedido (HTTP 400). Confira o modelo e o formato do endereço. Detalhe: $detail"
            401, 403 -> "Chave inválida ou sem permissão (HTTP $code). Um adulto precisa digitar a chave correta em Ajustes ou no agente, dentro do aparelho. Detalhe: $detail"
            404 -> "Modelo ou endereço não encontrado no provedor (HTTP 404). Confira o modelo e o endereço base. Detalhe: $detail"
            429 -> "O provedor pediu para esperar ou atingiu o limite da conta (HTTP 429). Detalhe: $detail"
            else -> if (code >= 500) "O servidor do provedor falhou (HTTP $code). Tente de novo. Detalhe: $detail"
            else "O provedor respondeu HTTP $code. Detalhe: $detail"
        }
        return ProviderException(msg, retryable = retry)
    }

    suspend fun chat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>
    ): String = withContext(Dispatchers.IO) {
        val base = normalizeBase(baseUrl)
        if (base.isBlank()) throw ProviderException("Endereço do provedor vazio. Preencha em Ajustes ou no agente.")
        if (model.isBlank()) throw ProviderException("Modelo não configurado. Escolha o modelo em Ajustes ou no agente.")
        if (apiKey.isBlank()) throw ProviderException("Chave de API não configurada. Um adulto precisa digitar a chave em Ajustes (ou no agente) dentro do aparelho.")
        if (messages.isEmpty()) throw ProviderException("Nenhuma mensagem para enviar.")

        val payload = JSONObject()
        payload.put("model", model)
        val arr = JSONArray()
        for ((role, content) in messages) {
            val item = JSONObject()
            item.put("role", role)
            item.put("content", content)
            arr.put(item)
        }
        payload.put("messages", arr)
        val body = payload.toString()
        var lastError: Exception? = null
        for (attempt in 1..2) {
            try {
                val request = Request.Builder()
                    .url("$base/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .header("Content-Type", "application/json")
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string() ?: ""
                    if (!response.isSuccessful) throw httpError(response.code, text)
                    return@withContext parseContent(text)
                }
            } catch (e: ProviderException) {
                lastError = e
                if (!e.retryable || attempt == 2) throw e
                Thread.sleep(800)
            } catch (e: IOException) {
                lastError = e
                if (attempt == 2) throw ProviderException("Sem conexão com o provedor. Confira a internet e o endereço. Detalhe: ${e.message ?: "erro de rede"}")
                Thread.sleep(800)
            }
        }
        throw ProviderException("Não foi possível falar com o provedor. Detalhe: ${lastError?.message ?: "erro desconhecido"}")
    }

    private fun parseContent(text: String): String {
        return try {
            val root = JSONObject(text)
            val choices = root.getJSONArray("choices")
            if (choices.length() == 0) throw ProviderException("O provedor respondeu sem nenhuma resposta. Tente de novo.")
            val message = choices.getJSONObject(0).getJSONObject("message")
            val content = message.optString("content", "").trim()
            if (content.isBlank()) throw ProviderException("O provedor respondeu com texto vazio. Tente de novo.")
            content
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            throw ProviderException("A resposta do provedor veio em formato inesperado e não pôde ser lida. Detalhe: ${e.message ?: "erro"}")
        }
    }

    suspend fun testConnection(baseUrl: String, apiKey: String): String = withContext(Dispatchers.IO) {
        val base = normalizeBase(baseUrl)
        if (base.isBlank()) return@withContext "Endereço do provedor vazio. Preencha em Ajustes."
        try {
            val builder = Request.Builder()
                .url("$base/models")
                .header("Accept", "application/json")
            if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
            client.newCall(builder.build()).execute().use { response ->
                val detail = (response.body?.string() ?: "").replace(Regex("\\s+"), " ").take(220)
                when {
                    response.isSuccessful -> "Conexão respondida com HTTP ${response.code} em /models. O provedor aceitou o endereço${respDetail(detail)}."
                    response.code == 401 || response.code == 403 -> "O provedor respondeu HTTP ${response.code} em /models: chave inválida ou sem permissão.${respDetail(detail)}"
                    response.code == 404 -> "O provedor respondeu HTTP 404 em /models: o endereço base pode estar errado (precisa terminar no caminho da API, por exemplo /v1).${respDetail(detail)}"
                    else -> "O provedor respondeu HTTP ${response.code} em /models.${respDetail(detail)}"
                }
            }
        } catch (e: IOException) {
            "Sem conexão com o provedor em /models. Confira a internet e o endereço. Detalhe: ${e.message ?: "erro de rede"}"
        } catch (e: Exception) {
            "Não foi possível testar a conexão. Detalhe: ${e.message ?: "erro desconhecido"}"
        }
    }

    private fun respDetail(detail: String): String = if (detail.isBlank()) "" else " Detalhe: $detail"
}
