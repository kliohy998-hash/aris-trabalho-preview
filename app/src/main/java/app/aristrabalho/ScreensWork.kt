package app.aristrabalho

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun GroupsHome(state: ArisState, onOpenGroup: (Long) -> Unit) {
    val groups by state.groups.collectAsState()
    val agents by state.agents.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<GroupEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Grupos de trabalho", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Vários agentes respondem em sequência e o coordenador fecha com a síntese. Tudo fica salvo neste aparelho.")
        Spacer(Modifier.height(10.dp))
        Button(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth(), enabled = agents.size >= 2) {
            Text("+ Novo grupo")
        }
        if (agents.size < 2) {
            Spacer(Modifier.height(6.dp))
            Text("Crie pelo menos 2 agentes na aba Agentes para montar um grupo.")
        }
        Spacer(Modifier.height(10.dp))
        if (groups.isEmpty()) {
            Text("Nenhum grupo ainda.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(groups, key = { it.id }) { group ->
                    val members = state.memberIds(group).mapNotNull { state.agentById(it) }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(group.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Participantes: ${members.joinToString(", ") { it.name }.ifBlank { "-" }}")
                            Text("Coordenador: ${state.agentById(group.coordinatorId)?.name ?: "-"}")
                            Row {
                                TextButton(onClick = { onOpenGroup(group.id) }) { Text("Abrir conversa") }
                                TextButton(onClick = { toDelete = group }) { Text("Apagar") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateGroupDialog(
            state = state,
            onDismiss = { showCreate = false },
            onCreated = { showCreate = false }
        )
    }
    toDelete?.let { group ->
        ConfirmDialog(
            title = "Apagar grupo?",
            text = "Apaga o grupo \"${group.name}\" e a conversa dele deste aparelho.",
            confirmLabel = "Apagar",
            onDismiss = { toDelete = null },
            onConfirm = {
                state.deleteGroup(group)
                toDelete = null
            }
        )
    }
}

@Composable
fun CreateGroupDialog(state: ArisState, onDismiss: () -> Unit, onCreated: () -> Unit) {
    val agents by state.agents.collectAsState()
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var coordinatorId by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo grupo de trabalho") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do grupo") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(10.dp))
                Text("Escolha pelo menos 2 agentes:", fontWeight = FontWeight.Bold)
                for (agent in agents) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = selected.contains(agent.id),
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + agent.id else {
                                    if (coordinatorId == agent.id) coordinatorId = null
                                    selected - agent.id
                                }
                            }
                        )
                        Text(agent.name, modifier = Modifier.weight(1f))
                        if (selected.contains(agent.id)) {
                            RadioButton(
                                selected = coordinatorId == agent.id,
                                onClick = { coordinatorId = agent.id }
                            )
                            Text("coordenador")
                        }
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error ?: "", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "Dê um nome ao grupo."
                    selected.size < 2 -> error = "Escolha pelo menos 2 agentes."
                    coordinatorId == null || !selected.contains(coordinatorId) -> error = "Escolha um coordenador entre os participantes marcados."
                    else -> {
                        state.createGroup(name, coordinatorId ?: 0L, selected.toList())
                        onCreated()
                    }
                }
            }) { Text("Criar grupo") }
        }
    )
}

@Composable
fun GroupChatScreen(state: ArisState, groupId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val group = state.groupById(groupId)
    val messagesFlow = remember(groupId) { state.db.messageDao().observeGroup(groupId) }
    val messages by messagesFlow.collectAsState(initial = emptyList())
    var input by remember(groupId) { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val busy by state.busy.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    if (group == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Text("Grupo não encontrado.")
        }
        return
    }
    val members = state.memberIds(group).mapNotNull { state.agentById(it) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Column(Modifier.weight(1f)) {
                Text(group.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Coordenador: ${state.agentById(group.coordinatorId)?.name ?: "-"}", style = MaterialTheme.typography.bodySmall)
                Text("Participantes: ${members.joinToString(", ") { it.name }}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row {
            TextButton(onClick = { confirmClear = true }) { Text("Apagar conversa") }
            TextButton(onClick = {
                copyToClipboard(context, "Grupo ${group.name}", state.groupChatText(group, messages), state)
            }) { Text("Copiar conversa") }
            TextButton(onClick = {
                val file = state.exportTextToFile("grupo-${group.name}.md", state.groupChatText(group, messages))
                shareExportedFile(context, file, state)
            }) { Text("Exportar conversa") }
        }
        if (busy) Text("Grupo trabalhando... cada agente responde em sequência.", style = MaterialTheme.typography.bodySmall)
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages, key = { it.id }) { message -> MessageBubble(state, message) }
        }
        if (messages.isEmpty()) Text("Conversa nova do grupo. Escreva o trabalho e envie.")
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Mensagem para o grupo...") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    state.sendGroupMessage(groupId, input)
                    input = ""
                },
                enabled = !busy && input.isNotBlank()
            ) { Text("Enviar") }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Apagar conversa do grupo?",
            text = "Apaga somente a conversa aberta deste grupo.",
            confirmLabel = "Apagar conversa",
            onDismiss = { confirmClear = false },
            onConfirm = {
                state.clearGroupChat(groupId)
                confirmClear = false
            }
        )
    }
}

@Composable
fun TasksScreen(state: ArisState) {
    val tasks by state.tasks.collectAsState()
    val agents by state.agents.collectAsState()
    val busy by state.busy.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var viewing by remember { mutableStateOf<TaskEntity?>(null) }
    var toDelete by remember { mutableStateOf<TaskEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Tarefas de trabalho", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Crie uma tarefa, escolha o agente responsável e execute. Só marca concluída quando o provedor responde de verdade.")
        Spacer(Modifier.height(10.dp))
        Button(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth(), enabled = agents.isNotEmpty()) {
            Text("+ Nova tarefa")
        }
        if (agents.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Crie um agente primeiro na aba Agentes.")
        }
        Spacer(Modifier.height(10.dp))
        if (tasks.isEmpty()) {
            Text("Nenhuma tarefa ainda.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(tasks, key = { it.id }) { task ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Estado: ${if (task.status == "concluida") "concluída" else "pendente"}")
                            Text("Responsável: ${state.agentById(task.agentId)?.name ?: "sem agente"}")
                            if (task.description.isNotBlank()) Text(task.description.take(160))
                            if (task.result.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Resultado: ${task.result.take(160)}", style = MaterialTheme.typography.bodySmall)
                            }
                            Row {
                                TextButton(onClick = { state.executeTask(task.id) }, enabled = !busy) { Text("Executar com agente") }
                                TextButton(onClick = { viewing = task }) { Text("Ver resultado") }
                            }
                            Row {
                                TextButton(onClick = { editing = task }) { Text("Editar") }
                                TextButton(onClick = {
                                    state.setTaskStatus(task, if (task.status == "concluida") "pendente" else "concluida")
                                }) { Text(if (task.status == "concluida") "Reabrir" else "Concluir") }
                                TextButton(onClick = { toDelete = task }) { Text("Apagar") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        TaskFormDialog(
            state = state, existing = null,
            onDismiss = { showCreate = false },
            onSaved = { showCreate = false }
        )
    }
    editing?.let { task ->
        TaskFormDialog(
            state = state, existing = task,
            onDismiss = { editing = null },
            onSaved = { editing = null }
        )
    }
    viewing?.let { task ->
        val context = LocalContext.current
        val current = state.agentById(task.agentId)
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(task.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Responsável: ${current?.name ?: "sem agente"}")
                    Spacer(Modifier.height(6.dp))
                    Text("Estado: ${if (task.status == "concluida") "concluída" else "pendente"}")
                    Spacer(Modifier.height(8.dp))
                    Text(task.result.ifBlank { "Ainda sem resultado. Execute a tarefa com o agente responsável." })
                }
            },
            dismissButton = { TextButton(onClick = { viewing = null }) { Text("Fechar") } },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        copyToClipboard(context, "Tarefa ${task.title}", state.taskText(task), state)
                    }) { Text("Copiar") }
                    TextButton(onClick = {
                        val file = state.exportTextToFile("tarefa-${task.title}.md", state.taskText(task))
                        shareExportedFile(context, file, state)
                    }) { Text("Exportar") }
                }
            }
        )
    }
    toDelete?.let { task ->
        ConfirmDialog(
            title = "Apagar tarefa?",
            text = "Apaga a tarefa \"${task.title}\" deste aparelho.",
            confirmLabel = "Apagar",
            onDismiss = { toDelete = null },
            onConfirm = {
                state.deleteTask(task)
                toDelete = null
            }
        )
    }
}

@Composable
fun TaskFormDialog(state: ArisState, existing: TaskEntity?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val agents by state.agents.collectAsState()
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var agentId by remember(existing?.id) { mutableStateOf(existing?.agentId ?: agents.firstOrNull()?.id ?: 0L) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova tarefa" else "Editar tarefa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título da tarefa *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descrição do trabalho") }, modifier = Modifier.fillMaxWidth().height(90.dp))
                Spacer(Modifier.height(8.dp))
                Text("Agente responsável:", fontWeight = FontWeight.Bold)
                if (agents.isEmpty()) {
                    Text("Nenhum agente criado ainda.")
                } else {
                    for (agent in agents) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = agentId == agent.id, onClick = { agentId = agent.id })
                            Text(agent.name)
                        }
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error ?: "", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            TextButton(onClick = {
                when {
                    title.isBlank() -> error = "Dê um título à tarefa."
                    agents.isEmpty() || agentId == 0L -> error = "Escolha um agente responsável."
                    else -> {
                        state.saveTask(existing, title, description, agentId)
                        onSaved()
                    }
                }
            }) { Text(if (existing == null) "Criar tarefa" else "Salvar tarefa") }
        }
    )
}

@Composable
fun MemoriesScreen(state: ArisState) {
    val memories by state.memories.collectAsState()
    val agents by state.agents.collectAsState()
    var filterAgentId by remember { mutableStateOf<Long?>(null) }
    var query by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var toDelete by remember { mutableStateOf<MemoryEntity?>(null) }

    val filtered = memories.filter { m ->
        (filterAgentId == null || m.agentId == filterAgentId) &&
            (query.isBlank() || m.title.contains(query.trim(), ignoreCase = true) || m.content.contains(query.trim(), ignoreCase = true))
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Memórias dos agentes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Notas salvas neste aparelho. Se marcar \"usar nas conversas\", a memória entra como contexto no próximo envio ao provedor.")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { filterAgentId = null }) { Text(if (filterAgentId == null) "● Todos" else "Todos") }
            agents.forEach { agent ->
                OutlinedButton(onClick = { filterAgentId = agent.id }) {
                    Text(if (filterAgentId == agent.id) "● ${agent.name}" else agent.name)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Buscar nas memórias") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth(), enabled = agents.isNotEmpty()) {
            Text("+ Nova memória")
        }
        if (agents.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Crie um agente primeiro para guardar memórias dele.")
        }
        Spacer(Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            Text("Nenhuma memória encontrada.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { memory ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(memory.title.ifBlank { "Memória" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Agente: ${state.agentById(memory.agentId)?.name ?: "-"}")
                            Text(memory.content)
                            if (memory.useInPrompt) Text("Usada como contexto nas conversas", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { editing = memory }) { Text("Editar") }
                                TextButton(onClick = { toDelete = memory }) { Text("Apagar") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        MemoryFormDialog(state = state, existing = null, onDismiss = { showCreate = false }, onSaved = { showCreate = false })
    }
    editing?.let { memory ->
        MemoryFormDialog(state = state, existing = memory, onDismiss = { editing = null }, onSaved = { editing = null })
    }
    toDelete?.let { memory ->
        ConfirmDialog(
            title = "Apagar memória?",
            text = "Apaga esta memória deste aparelho.",
            confirmLabel = "Apagar",
            onDismiss = { toDelete = null },
            onConfirm = {
                state.deleteMemory(memory)
                toDelete = null
            }
        )
    }
}

@Composable
fun MemoryFormDialog(state: ArisState, existing: MemoryEntity?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val agents by state.agents.collectAsState()
    var agentId by remember(existing?.id) { mutableStateOf(existing?.agentId ?: agents.firstOrNull()?.id ?: 0L) }
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var content by remember(existing?.id) { mutableStateOf(existing?.content ?: "") }
    var useInPrompt by remember(existing?.id) { mutableStateOf(existing?.useInPrompt ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova memória" else "Editar memória") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Agente desta memória:", fontWeight = FontWeight.Bold)
                for (agent in agents) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = agentId == agent.id, onClick = { agentId = agent.id })
                        Text(agent.name)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Conteúdo da memória *") }, modifier = Modifier.fillMaxWidth().height(100.dp))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = useInPrompt, onCheckedChange = { useInPrompt = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Usar como contexto nas conversas deste agente")
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error ?: "", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            TextButton(onClick = {
                when {
                    agents.isEmpty() || agentId == 0L -> error = "Escolha um agente."
                    content.isBlank() -> error = "Escreva o conteúdo da memória."
                    else -> {
                        state.saveMemory(existing, agentId, title, content, useInPrompt)
                        onSaved()
                    }
                }
            }) { Text(if (existing == null) "Salvar memória" else "Salvar alterações") }
        }
    )
}

@Composable
fun SearchScreen(
    state: ArisState,
    onOpenAgent: (Long) -> Unit,
    onOpenGroup: (Long) -> Unit,
    onGoTab: (Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var foundAgents by remember { mutableStateOf<List<AgentEntity>>(emptyList()) }
    var foundMessages by remember { mutableStateOf<List<MessageEntity>>(emptyList()) }
    var foundTasks by remember { mutableStateOf<List<TaskEntity>>(emptyList()) }
    var foundMemories by remember { mutableStateOf<List<MemoryEntity>>(emptyList()) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isBlank()) {
            foundAgents = emptyList()
            foundMessages = emptyList()
            foundTasks = emptyList()
            foundMemories = emptyList()
        } else {
            foundAgents = state.searchAgents(q)
            foundMessages = state.searchMessages(q)
            foundTasks = state.searchTasks(q)
            foundMemories = state.searchMemories(q)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Buscar em tudo", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Procura de verdade no banco deste aparelho: agentes, conversas, tarefas e memórias.")
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("O que procurar?") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(10.dp))
        if (query.isBlank()) {
            Text("Digite algo para buscar nos agentes, nas conversas salvas, nas tarefas e nas memórias.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (foundAgents.isNotEmpty()) {
                    item { Text("Agentes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(foundAgents, key = { "a${it.id}" }) { agent ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(agent.name, fontWeight = FontWeight.Bold)
                                Text(agent.specialty.ifBlank { "Sem especialidade" })
                                TextButton(onClick = { onOpenAgent(agent.id) }) { Text("Abrir conversa") }
                            }
                        }
                    }
                }
                if (foundMessages.isNotEmpty()) {
                    item { Text("Conversas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(foundMessages, key = { "m${it.id}" }) { message ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                val where = if (message.groupId > 0) "Grupo: ${state.groupById(message.groupId)?.name ?: "-"}" else "Agente: ${state.agentById(message.agentId)?.name ?: "-"}"
                                Text(where, fontWeight = FontWeight.Bold)
                                Text(message.content.take(180))
                                TextButton(onClick = {
                                    if (message.groupId > 0) onOpenGroup(message.groupId) else onOpenAgent(message.agentId)
                                }) { Text("Abrir conversa") }
                            }
                        }
                    }
                }
                if (foundTasks.isNotEmpty()) {
                    item { Text("Tarefas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(foundTasks, key = { "t${it.id}" }) { task ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(task.title, fontWeight = FontWeight.Bold)
                                Text("Responsável: ${state.agentById(task.agentId)?.name ?: "-"}")
                                TextButton(onClick = { onGoTab(2) }) { Text("Ir para Tarefas") }
                            }
                        }
                    }
                }
                if (foundMemories.isNotEmpty()) {
                    item { Text("Memórias", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(foundMemories, key = { "mem${it.id}" }) { memory ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(memory.title.ifBlank { "Memória" }, fontWeight = FontWeight.Bold)
                                Text(memory.content.take(180))
                                TextButton(onClick = { onGoTab(3) }) { Text("Ir para Memórias") }
                            }
                        }
                    }
                }
                item {
                    Text("Fim da busca para \"${query.trim()}\".")
                }
            }
        }
    }
}


@Composable
fun SettingsScreen(state: ArisState) {
    val scope = rememberCoroutineScope()
    val initial = remember { state.settingsStore.load() }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var defaultModel by remember { mutableStateOf(initial.defaultModel) }
    var keyInput by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var hasSavedKey by remember { mutableStateOf(initial.apiKeyCipher.isNotBlank()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Ajustes do provedor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Endereço e modelo padrão usados quando o agente não tem os próprios. A chave é digitada por um adulto dentro do aparelho e fica criptografada no Android Keystore.")
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Endereço base do provedor") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = defaultModel, onValueChange = { defaultModel = it }, label = { Text("Modelo padrão") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = keyInput, onValueChange = { keyInput = it },
            label = { Text("Chave de API (deixe vazio para manter a atual)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (hasSavedKey) "Chave salva neste aparelho em Ajustes (o valor nunca é mostrado)." else "Nenhuma chave salva em Ajustes ainda.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                state.saveSettings(baseUrl, defaultModel, keyInput)
                if (keyInput.isNotBlank()) hasSavedKey = true
                keyInput = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Salvar ajustes") }
        Spacer(Modifier.height(8.dp))
        Row {
            OutlinedButton(
                onClick = {
                    state.clearSavedKey()
                    hasSavedKey = false
                },
                modifier = Modifier.weight(1f)
            ) { Text("Apagar chave salva") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    testing = true
                    scope.launch {
                        testResult = state.testProviderConnection()
                        testing = false
                    }
                },
                enabled = !testing,
                modifier = Modifier.weight(1f)
            ) { Text(if (testing) "Testando..." else "Testar conexão") }
        }
        if (testResult != null) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Resultado do teste", fontWeight = FontWeight.Bold)
                    Text(testResult ?: "")
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Como funciona a resposta de verdade", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Cada agente pode ter o próprio endereço, modelo e chave. Sem provedor, sem modelo ou sem chave, o app mostra um erro em português e guarda a sua pergunta — nunca inventa resposta. O provedor pode cobrar pelo uso da conta do adulto; não há crédito grátis embutido.")
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("O que não tem nesta versão", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Computador virtual E2B/Instabox não foi incluído: ele precisa de conta e chave próprias do provedor, então nenhum botão decorativo foi colocado. Login/conta próprios do Aris Trabalho também não existem — o app é local e não cria conta.")
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Sobre o Aris Trabalho 1.0.0", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Projeto original criado do zero para o Galaxy A32: agentes com conversa própria salva, grupos de trabalho com coordenador, tarefas executadas pelo agente responsável, memórias por agente, busca local e exportação em texto. Tudo salvo neste aparelho.")
            }
        }
    }
}
