package app.aristrabalho

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ArisState(context: Context) {
    val appContext: Context = context.applicationContext
    val db: AppDatabase = Room.databaseBuilder(appContext, AppDatabase::class.java, "aris_trabalho.db")
        .fallbackToDestructiveMigration()
        .build()
    val settingsStore = SettingsStore(appContext)
    val provider = ProviderClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _agents = MutableStateFlow<List<AgentEntity>>(emptyList())
    val agents: StateFlow<List<AgentEntity>> = _agents.asStateFlow()
    private val _groups = MutableStateFlow<List<GroupEntity>>(emptyList())
    val groups: StateFlow<List<GroupEntity>> = _groups.asStateFlow()
    private val _tasks = MutableStateFlow<List<TaskEntity>>(emptyList())
    val tasks: StateFlow<List<TaskEntity>> = _tasks.asStateFlow()
    private val _memories = MutableStateFlow<List<MemoryEntity>>(emptyList())
    val memories: StateFlow<List<MemoryEntity>> = _memories.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    val failedAgentPrompts = mutableMapOf<Long, String>()
    val failedGroupPrompts = mutableMapOf<Long, String>()

    init {
        scope.launch { db.agentDao().observeAll().collect { _agents.value = it } }
        scope.launch { db.groupDao().observeAll().collect { _groups.value = it } }
        scope.launch { db.taskDao().observeAll().collect { _tasks.value = it } }
        scope.launch { db.memoryDao().observeAll().collect { _memories.value = it } }
    }

    fun showNotice(text: String?) { _notice.value = text }

    fun agentById(id: Long): AgentEntity? = _agents.value.firstOrNull { it.id == id }
    fun groupById(id: Long): GroupEntity? = _groups.value.firstOrNull { it.id == id }
    fun memberIds(group: GroupEntity): List<Long> =
        group.memberIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.filter { it > 0 }

    fun effectiveBaseUrl(agent: AgentEntity): String {
        val own = agent.baseUrl.trim()
        return own.ifBlank { settingsStore.load().baseUrl }
    }

    fun effectiveModel(agent: AgentEntity): String {
        val own = agent.model.trim()
        return own.ifBlank { settingsStore.load().defaultModel }
    }

    fun decryptedKey(agent: AgentEntity?): String {
        if (agent != null && agent.apiKeyCipher.isNotBlank()) {
            KeystoreCrypto.decrypt(agent.apiKeyCipher)?.let { return it }
        }
        val settings = settingsStore.load()
        return KeystoreCrypto.decrypt(settings.apiKeyCipher) ?: ""
    }

    fun hasKey(agent: AgentEntity?): Boolean = decryptedKey(agent).isNotBlank()

    fun saveAgent(
        existing: AgentEntity?,
        name: String,
        specialty: String,
        persona: String,
        colorHex: Int,
        avatarUrl: String,
        baseUrl: String,
        model: String,
        newKeyPlain: String
    ) {
        scope.launch {
            val cipher = when {
                newKeyPlain.isNotBlank() -> KeystoreCrypto.encrypt(newKeyPlain.trim())
                existing != null -> existing.apiKeyCipher
                else -> ""
            }
            if (existing == null) {
                db.agentDao().insert(
                    AgentEntity(
                        name = name.trim(), specialty = specialty.trim(), persona = persona.trim(),
                        colorHex = colorHex, avatarUrl = avatarUrl.trim(), baseUrl = baseUrl.trim(),
                        model = model.trim(), apiKeyCipher = cipher
                    )
                )
                showNotice("Agente criado.")
            } else {
                db.agentDao().update(
                    existing.copy(
                        name = name.trim(), specialty = specialty.trim(), persona = persona.trim(),
                        colorHex = colorHex, avatarUrl = avatarUrl.trim(), baseUrl = baseUrl.trim(),
                        model = model.trim(), apiKeyCipher = cipher
                    )
                )
                showNotice("Agente atualizado.")
            }
        }
    }

    fun duplicateAgent(agent: AgentEntity) {
        scope.launch {
            db.agentDao().insert(agent.copy(id = 0, name = agent.name + " (cópia)", createdAt = System.currentTimeMillis()))
            showNotice("Agente duplicado.")
        }
    }

    fun deleteAgent(agent: AgentEntity) {
        scope.launch {
            db.messageDao().deleteByAgent(agent.id)
            db.memoryDao().deleteByAgent(agent.id)
            for (group in db.groupDao().let { _groups.value }) {
                val members = memberIds(group).filter { it != agent.id }
                if (members.size != memberIds(group).size) {
                    val coord = if (group.coordinatorId == agent.id) (members.firstOrNull() ?: 0L) else group.coordinatorId
                    db.groupDao().update(group.copy(memberIdsCsv = members.joinToString(","), coordinatorId = coord))
                }
            }
            db.agentDao().deleteById(agent.id)
            failedAgentPrompts.remove(agent.id)
            showNotice("Agente apagado.")
        }
    }

    fun saveSettings(baseUrl: String, defaultModel: String, newKeyPlain: String) {
        val current = settingsStore.load()
        val cipher = if (newKeyPlain.isNotBlank()) KeystoreCrypto.encrypt(newKeyPlain.trim()) else current.apiKeyCipher
        settingsStore.save(baseUrl, defaultModel, cipher)
        showNotice("Ajustes salvos neste aparelho.")
    }

    fun clearSavedKey() {
        settingsStore.clearKey()
        showNotice("Chave salva em Ajustes apagada deste aparelho.")
    }

    private suspend fun memoriesContext(agentId: Long): String {
        val marked = db.memoryDao().listByAgent(agentId).filter { it.useInPrompt }
        if (marked.isEmpty()) return ""
        return marked.joinToString("\n") { m ->
            val t = m.title.ifBlank { "Memória" }
            "- $t: ${m.content}"
        }
    }

    private suspend fun agentSystemMessages(agent: AgentEntity): List<Pair<String, String>> {
        val persona = agent.persona.ifBlank {
            "Você é ${agent.name}, um agente de IA para trabalho. Responda em português, de forma clara e útil."
        }
        val out = mutableListOf<Pair<String, String>>()
        out.add("system" to persona)
        val mem = memoriesContext(agent.id)
        if (mem.isNotBlank()) {
            out.add("system" to "Memórias salvas pelo usuário para este agente:\n$mem")
        }
        return out
    }

    private suspend fun askAgent(agent: AgentEntity, messages: List<Pair<String, String>>): String {
        return provider.chat(effectiveBaseUrl(agent), decryptedKey(agent), effectiveModel(agent), messages)
    }

    fun sendAgentMessage(agentId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _busy.value) return
        scope.launch {
            val agent = db.agentDao().getById(agentId) ?: run { showNotice("Agente não encontrado."); return@launch }
            _busy.value = true
            db.messageDao().insert(MessageEntity(agentId = agentId, groupId = 0, senderName = "Você", role = "user", content = trimmed))
            try {
                val history = db.messageDao().historyAgent(agentId).filter { it.role != "error" }
                val messages = mutableListOf<Pair<String, String>>()
                messages.addAll(agentSystemMessages(agent))
                for (m in history.takeLast(30)) {
                    messages.add(m.role to m.content)
                }
                val answer = askAgent(agent, messages)
                db.messageDao().insert(MessageEntity(agentId = agentId, groupId = 0, senderName = agent.name, role = "assistant", content = answer))
                failedAgentPrompts.remove(agentId)
            } catch (e: ProviderException) {
                failedAgentPrompts[agentId] = trimmed
                db.messageDao().insert(MessageEntity(agentId = agentId, groupId = 0, senderName = agent.name, role = "error", content = e.message ?: "Erro ao falar com o provedor."))
            } finally {
                _busy.value = false
            }
        }
    }

    fun retryAgentMessage(agentId: Long) {
        val trimmed = failedAgentPrompts[agentId] ?: return
        if (trimmed.isBlank() || _busy.value) return
        scope.launch {
            val agent = db.agentDao().getById(agentId) ?: return@launch
            _busy.value = true
            try {
                val history = db.messageDao().historyAgent(agentId).filter { it.role != "error" }
                val messages = mutableListOf<Pair<String, String>>()
                messages.addAll(agentSystemMessages(agent))
                for (m in history.takeLast(30)) messages.add(m.role to m.content)
                val answer = askAgent(agent, messages)
                db.messageDao().insert(MessageEntity(agentId = agentId, groupId = 0, senderName = agent.name, role = "assistant", content = answer))
                failedAgentPrompts.remove(agentId)
            } catch (e: ProviderException) {
                db.messageDao().insert(MessageEntity(agentId = agentId, groupId = 0, senderName = agent.name, role = "error", content = e.message ?: "Erro ao falar com o provedor."))
            } finally {
                _busy.value = false
            }
        }
    }

    fun clearAgentChat(agentId: Long) {
        scope.launch {
            db.messageDao().deleteAgentChat(agentId)
            failedAgentPrompts.remove(agentId)
            showNotice("Conversa apagada.")
        }
    }

    fun createGroup(name: String, coordinatorId: Long, members: List<Long>) {
        scope.launch {
            db.groupDao().insert(GroupEntity(name = name.trim(), coordinatorId = coordinatorId, memberIdsCsv = members.joinToString(",")))
            showNotice("Grupo de trabalho criado.")
        }
    }

    fun deleteGroup(group: GroupEntity) {
        scope.launch {
            db.messageDao().deleteGroupChat(group.id)
            db.groupDao().deleteById(group.id)
            failedGroupPrompts.remove(group.id)
            showNotice("Grupo apagado.")
        }
    }

    fun clearGroupChat(groupId: Long) {
        scope.launch {
            db.messageDao().deleteGroupChat(groupId)
            failedGroupPrompts.remove(groupId)
            showNotice("Conversa do grupo apagada.")
        }
    }

    private fun transcript(messages: List<MessageEntity>): String =
        messages.filter { it.role != "error" }.joinToString("\n\n") { m ->
            val who = if (m.role == "user") "Você" else m.senderName.ifBlank { "Agente" }
            "$who: ${m.content}"
        }

    fun sendGroupMessage(groupId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _busy.value) return
        scope.launch {
            val group = db.groupDao().getById(groupId) ?: run { showNotice("Grupo não encontrado."); return@launch }
            _busy.value = true
            db.messageDao().insert(MessageEntity(agentId = 0, groupId = groupId, senderName = "Você", role = "user", content = trimmed))
            try {
                val members = memberIds(group)
                val memberNames = members.mapNotNull { db.agentDao().getById(it) }
                for (agent in memberNames) {
                    val history = db.messageDao().historyGroup(groupId)
                    val messages = mutableListOf<Pair<String, String>>()
                    messages.addAll(agentSystemMessages(agent))
                    messages.add(
                        "system" to "Este é um chat em grupo de trabalho chamado \"${group.name}\". Participantes: ${memberNames.joinToString(", ") { it.name }}. Coordenador: ${agentById(group.coordinatorId)?.name ?: "coordenador"}. Abaixo está a conversa até agora:\n\n${transcript(history)}\n\nResponda como ${agent.name}, contribuindo com a sua parte. Não repita o que os outros já disseram."
                    )
                    messages.add("user" to trimmed)
                    try {
                        val answer = askAgent(agent, messages)
                        db.messageDao().insert(MessageEntity(agentId = agent.id, groupId = groupId, senderName = agent.name, role = "assistant", content = answer))
                    } catch (e: ProviderException) {
                        db.messageDao().insert(MessageEntity(agentId = agent.id, groupId = groupId, senderName = agent.name, role = "error", content = e.message ?: "Erro ao falar com o provedor."))
                    }
                }
                val coordinator = db.agentDao().getById(group.coordinatorId)
                if (coordinator != null) {
                    val history = db.messageDao().historyGroup(groupId)
                    val messages = mutableListOf<Pair<String, String>>()
                    messages.addAll(agentSystemMessages(coordinator))
                    messages.add(
                        "system" to "Você é o coordenador do grupo de trabalho \"${group.name}\". Abaixo está a conversa completa até agora:\n\n${transcript(history)}\n\nFaça uma síntese final curta do que foi decidido e dos próximos passos."
                    )
                    messages.add("user" to "Faça a síntese final do grupo sobre: $trimmed")
                    try {
                        val synthesis = askAgent(coordinator, messages)
                        db.messageDao().insert(MessageEntity(agentId = coordinator.id, groupId = groupId, senderName = "Síntese de ${coordinator.name}", role = "assistant", content = synthesis))
                        failedGroupPrompts.remove(groupId)
                    } catch (e: ProviderException) {
                        failedGroupPrompts[groupId] = trimmed
                        db.messageDao().insert(MessageEntity(agentId = coordinator.id, groupId = groupId, senderName = "Síntese de ${coordinator.name}", role = "error", content = e.message ?: "Erro ao falar com o provedor."))
                    }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveTask(existing: TaskEntity?, title: String, description: String, agentId: Long) {
        scope.launch {
            if (existing == null) {
                db.taskDao().insert(TaskEntity(title = title.trim(), description = description.trim(), agentId = agentId, status = "pendente", result = ""))
                showNotice("Tarefa criada.")
            } else {
                db.taskDao().update(existing.copy(title = title.trim(), description = description.trim(), agentId = agentId, updatedAt = System.currentTimeMillis()))
                showNotice("Tarefa atualizada.")
            }
        }
    }

    fun setTaskStatus(task: TaskEntity, status: String) {
        scope.launch {
            db.taskDao().update(task.copy(status = status, updatedAt = System.currentTimeMillis()))
            showNotice(if (status == "concluida") "Tarefa marcada como concluída." else "Tarefa reaberta.")
        }
    }

    fun deleteTask(task: TaskEntity) {
        scope.launch {
            db.taskDao().deleteById(task.id)
            showNotice("Tarefa apagada.")
        }
    }

    fun executeTask(taskId: Long) {
        if (_busy.value) return
        scope.launch {
            val task = db.taskDao().getById(taskId) ?: return@launch
            val agent = db.agentDao().getById(task.agentId) ?: run { showNotice("Escolha um agente responsável para executar a tarefa."); return@launch }
            _busy.value = true
            try {
                val briefing = "Tarefa de trabalho: ${task.title}\n\nDescrição:\n${task.description.ifBlank { "(sem descrição)" }}\n\nExecute esta tarefa e responda com o resultado do trabalho."
                val messages = mutableListOf<Pair<String, String>>()
                messages.addAll(agentSystemMessages(agent))
                messages.add("user" to briefing)
                val answer = askAgent(agent, messages)
                db.taskDao().update(task.copy(status = "concluida", result = answer, updatedAt = System.currentTimeMillis()))
                db.messageDao().insert(
                    MessageEntity(
                        agentId = agent.id, groupId = 0, senderName = agent.name, role = "assistant",
                        content = "Resultado da tarefa \"${task.title}\":\n\n$answer"
                    )
                )
                showNotice("Tarefa executada e concluída.")
            } catch (e: ProviderException) {
                val err = e.message ?: "Erro ao falar com o provedor."
                db.taskDao().update(task.copy(result = err, updatedAt = System.currentTimeMillis()))
                db.messageDao().insert(
                    MessageEntity(
                        agentId = agent.id, groupId = 0, senderName = agent.name, role = "error",
                        content = "A tarefa \"${task.title}\" não foi executada: $err"
                    )
                )
                showNotice("A tarefa não foi executada. Veja o erro na tarefa.")
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveMemory(existing: MemoryEntity?, agentId: Long, title: String, content: String, useInPrompt: Boolean) {
        scope.launch {
            if (existing == null) {
                db.memoryDao().insert(MemoryEntity(agentId = agentId, title = title.trim(), content = content.trim(), useInPrompt = useInPrompt))
                showNotice("Memória salva.")
            } else {
                db.memoryDao().update(existing.copy(agentId = agentId, title = title.trim(), content = content.trim(), useInPrompt = useInPrompt))
                showNotice("Memória atualizada.")
            }
        }
    }

    fun deleteMemory(memory: MemoryEntity) {
        scope.launch {
            db.memoryDao().deleteById(memory.id)
            showNotice("Memória apagada.")
        }
    }

    suspend fun searchAgents(q: String): List<AgentEntity> = withContext(Dispatchers.IO) { db.agentDao().search(q.trim()) }
    suspend fun searchMessages(q: String): List<MessageEntity> = withContext(Dispatchers.IO) { db.messageDao().search(q.trim()) }
    suspend fun searchTasks(q: String): List<TaskEntity> = withContext(Dispatchers.IO) { db.taskDao().search(q.trim()) }
    suspend fun searchMemories(q: String): List<MemoryEntity> = withContext(Dispatchers.IO) { db.memoryDao().search(q.trim()) }

    suspend fun testProviderConnection(): String {
        val settings = settingsStore.load()
        val key = KeystoreCrypto.decrypt(settings.apiKeyCipher) ?: ""
        return provider.testConnection(settings.baseUrl, key)
    }

    fun formatTime(ms: Long): String {
        return try {
            SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(ms))
        } catch (e: Exception) {
            ""
        }
    }

    fun agentChatText(agent: AgentEntity, messages: List<MessageEntity>): String {
        val sb = StringBuilder()
        sb.append("# Conversa com ").append(agent.name).append("\n\n")
        if (agent.specialty.isNotBlank()) sb.append("Especialidade: ").append(agent.specialty).append("\n\n")
        for (m in messages) {
            val who = when (m.role) {
                "user" -> "Você"
                "error" -> (m.senderName.ifBlank { "Agente" }) + " (erro)"
                else -> m.senderName.ifBlank { agent.name }
            }
            sb.append("## ").append(who).append(" · ").append(formatTime(m.createdAt)).append("\n\n")
            sb.append(m.content).append("\n\n")
        }
        return sb.toString()
    }

    fun groupChatText(group: GroupEntity, messages: List<MessageEntity>): String {
        val sb = StringBuilder()
        sb.append("# Grupo de trabalho: ").append(group.name).append("\n\n")
        for (m in messages) {
            val who = when (m.role) {
                "user" -> "Você"
                "error" -> (m.senderName.ifBlank { "Agente" }) + " (erro)"
                else -> m.senderName.ifBlank { "Agente" }
            }
            sb.append("## ").append(who).append(" · ").append(formatTime(m.createdAt)).append("\n\n")
            sb.append(m.content).append("\n\n")
        }
        return sb.toString()
    }

    fun taskText(task: TaskEntity): String {
        val agentName = agentById(task.agentId)?.name ?: "Sem agente responsável"
        val sb = StringBuilder()
        sb.append("# Tarefa: ").append(task.title).append("\n\n")
        sb.append("- Responsável: ").append(agentName).append("\n")
        sb.append("- Estado: ").append(if (task.status == "concluida") "concluída" else "pendente").append("\n\n")
        if (task.description.isNotBlank()) sb.append("## Descrição\n\n").append(task.description).append("\n\n")
        sb.append("## Resultado\n\n")
        sb.append(task.result.ifBlank { "(ainda sem resultado)" }).append("\n")
        return sb.toString()
    }

    fun exportTextToFile(fileName: String, content: String): File {
        val dir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]+"), "_").ifBlank { "aris-trabalho-export.txt" }
        val file = File(dir, safeName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }
}
