package app.aristrabalho

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

sealed interface Route {
    data object Home : Route
    data class AgentChat(val id: Long) : Route
    data class GroupChat(val id: Long) : Route
    data class AgentForm(val editId: Long?) : Route
}

@Composable
fun ArisApp(state: ArisState) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF4F46E5),
            secondary = Color(0xFF0F766E),
            tertiary = Color(0xFFB45309)
        ),
        typography = Typography()
    ) {
        var tab by remember { mutableStateOf(0) }
        var route by remember { mutableStateOf<Route>(Route.Home) }
        val snackbar = remember { SnackbarHostState() }
        val notice by state.notice.collectAsState()
        LaunchedEffect(notice) {
            val text = notice
            if (!text.isNullOrBlank()) {
                snackbar.showSnackbar(text)
                state.showNotice(null)
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (route == Route.Home) {
                    NavigationBar {
                        val labels = listOf("Agentes", "Grupos", "Tarefas", "Memórias", "Buscar", "Ajustes")
                        labels.forEachIndexed { index, label ->
                            NavigationBarItem(
                                selected = tab == index,
                                onClick = { tab = index },
                                icon = { Text(label.take(1), fontWeight = FontWeight.Bold) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Surface(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (val current = route) {
                    is Route.Home -> {
                        when (tab) {
                            0 -> AgentsHome(
                                state = state,
                                onOpenChat = { route = Route.AgentChat(it) },
                                onNew = { route = Route.AgentForm(null) },
                                onEdit = { route = Route.AgentForm(it) }
                            )
                            1 -> GroupsHome(
                                state = state,
                                onOpenGroup = { route = Route.GroupChat(it) }
                            )
                            2 -> TasksScreen(state = state)
                            3 -> MemoriesScreen(state = state)
                            4 -> SearchScreen(
                                state = state,
                                onOpenAgent = { route = Route.AgentChat(it) },
                                onOpenGroup = { route = Route.GroupChat(it) },
                                onGoTab = { tab = it }
                            )
                            else -> SettingsScreen(state = state)
                        }
                    }
                    is Route.AgentChat -> AgentChatScreen(
                        state = state,
                        agentId = current.id,
                        onBack = { route = Route.Home },
                        onEdit = { route = Route.AgentForm(current.id) }
                    )
                    is Route.GroupChat -> GroupChatScreen(
                        state = state,
                        groupId = current.id,
                        onBack = { route = Route.Home }
                    )
                    is Route.AgentForm -> AgentFormScreen(
                        state = state,
                        editId = current.editId,
                        onBack = { route = Route.Home }
                    )
                }
            }
        }
    }
}

@Composable
fun AgentsHome(
    state: ArisState,
    onOpenChat: (Long) -> Unit,
    onNew: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val agents by state.agents.collectAsState()
    var query by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<AgentEntity?>(null) }
    val filtered = if (query.isBlank()) agents else agents.filter {
        it.name.contains(query.trim(), ignoreCase = true) ||
            it.specialty.contains(query.trim(), ignoreCase = true) ||
            it.persona.contains(query.trim(), ignoreCase = true)
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Aris Trabalho", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Seus agentes de IA para trabalho. Toque em um agente para abrir a conversa dele.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar agente") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("+ Novo agente") }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Text(
                if (agents.isEmpty()) "Nenhum agente ainda. Toque em Novo agente para criar o primeiro."
                else "Nenhum agente encontrado para essa busca."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { agent ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenChat(agent.id) }) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AgentAvatar(agent)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(agent.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        agent.specialty.ifBlank { "Sem especialidade" },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    val modelText = state.effectiveModel(agent).ifBlank { "modelo não configurado em Ajustes" }
                                    Text("Modelo: $modelText", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row {
                                TextButton(onClick = { onEdit(agent.id) }) { Text("Editar") }
                                TextButton(onClick = { state.duplicateAgent(agent) }) { Text("Duplicar") }
                                TextButton(onClick = { toDelete = agent }) { Text("Apagar") }
                            }
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { agent ->
        ConfirmDialog(
            title = "Apagar agente?",
            text = "Apagar \"${agent.name}\", a conversa dele e as memórias dele deste aparelho?",
            confirmLabel = "Apagar",
            onDismiss = { toDelete = null },
            onConfirm = {
                state.deleteAgent(agent)
                toDelete = null
            }
        )
    }
}

@Composable
fun AgentFormScreen(state: ArisState, editId: Long?, onBack: () -> Unit) {
    val existing = if (editId == null) null else state.agentById(editId)
    if (editId != null && existing == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Text("Agente não encontrado.")
        }
        return
    }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var specialty by remember(existing?.id) { mutableStateOf(existing?.specialty ?: "") }
    var persona by remember(existing?.id) { mutableStateOf(existing?.persona ?: "") }
    var avatarUrl by remember(existing?.id) { mutableStateOf(existing?.avatarUrl ?: "") }
    var baseUrl by remember(existing?.id) { mutableStateOf(existing?.baseUrl ?: "") }
    var model by remember(existing?.id) { mutableStateOf(existing?.model ?: "") }
    var keyInput by remember(existing?.id) { mutableStateOf("") }
    var colorHex by remember(existing?.id) { mutableStateOf(existing?.colorHex ?: AgentColors[0]) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Text(
                if (existing == null) "Novo agente" else "Editar agente",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do agente *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = specialty, onValueChange = { specialty = it }, label = { Text("Especialidade (ex.: redação, código, planilhas)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = persona, onValueChange = { persona = it },
            label = { Text("Instruções / personalidade") },
            modifier = Modifier.fillMaxWidth().height(110.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("Cor do agente", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AgentColors.forEach { c ->
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(Color(c))
                        .then(if (colorHex == c) Modifier.border(3.dp, Color.Black, CircleShape) else Modifier)
                        .clickable { colorHex = c }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = avatarUrl, onValueChange = { avatarUrl = it }, label = { Text("URL da foto do avatar (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Endereço do provedor deste agente (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Modelo deste agente (opcional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = keyInput, onValueChange = { keyInput = it },
            label = { Text(if (existing == null) "Chave de API (opcional, só no aparelho)" else "Nova chave de API (deixe vazio para manter a atual)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Vazio no provedor, no modelo ou na chave = usa o padrão de Ajustes. A chave fica criptografada neste aparelho e nunca vai embutida no app.",
            style = MaterialTheme.typography.bodySmall
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error ?: "", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                if (name.isBlank()) {
                    error = "Dê um nome ao agente."
                } else {
                    state.saveAgent(existing, name, specialty, persona, colorHex, avatarUrl, baseUrl, model, keyInput)
                    onBack()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (existing == null) "Criar agente" else "Salvar agente") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
    }
}

@Composable
fun AgentChatScreen(state: ArisState, agentId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    val agent = state.agentById(agentId)
    val messagesFlow = remember(agentId) { state.db.messageDao().observeAgent(agentId) }
    val messages by messagesFlow.collectAsState(initial = emptyList())
    var input by remember(agentId) { mutableStateOf("") }
    var showDetails by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val busy by state.busy.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    if (agent == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            Text("Agente não encontrado.")
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Voltar") }
            AgentAvatar(agent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(agent.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(agent.specialty.ifBlank { "Agente de IA para trabalho" }, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Modelo: ${state.effectiveModel(agent).ifBlank { "não configurado" }}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Row {
            TextButton(onClick = { showDetails = true }) { Text("Detalhes") }
            TextButton(onClick = onEdit) { Text("Editar agente") }
            TextButton(onClick = { confirmClear = true }) { Text("Apagar conversa") }
        }
        Row {
            TextButton(onClick = {
                val text = state.agentChatText(agent, messages)
                copyToClipboard(context, "Conversa com ${agent.name}", text, state)
            }) { Text("Copiar conversa") }
            TextButton(onClick = {
                val text = state.agentChatText(agent, messages)
                val file = state.exportTextToFile("conversa-${agent.name}.md", text)
                shareExportedFile(context, file, state)
            }) { Text("Exportar conversa") }
        }
        if (busy) {
            Text("Trabalhando... aguarde a resposta real do provedor.", style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(state, message)
                if (message.role == "error" && message.id == messages.lastOrNull()?.id && state.failedAgentPrompts.containsKey(agentId)) {
                    Button(
                        onClick = { state.retryAgentMessage(agentId) },
                        enabled = !busy,
                        modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 6.dp)
                    ) { Text("Tentar de novo") }
                }
            }
        }
        if (messages.isEmpty()) {
            Text("Conversa nova. Escreva uma mensagem para começar. Sem provedor configurado, o app mostra o erro em vez de inventar resposta.")
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Mensagem...") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    state.sendAgentMessage(agentId, input)
                    input = ""
                },
                enabled = !busy && input.isNotBlank()
            ) { Text("Enviar") }
        }
    }

    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(agent.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Especialidade: ${agent.specialty.ifBlank { "-" }}")
                    Spacer(Modifier.height(6.dp))
                    Text("Provedor usado: ${state.effectiveBaseUrl(agent)}")
                    Spacer(Modifier.height(6.dp))
                    Text("Modelo usado: ${state.effectiveModel(agent).ifBlank { "não configurado" }}")
                    Spacer(Modifier.height(6.dp))
                    Text("Chave de API: ${if (state.hasKey(agent)) "configurada neste aparelho (valor nunca mostrado)" else "não configurada"}")
                    Spacer(Modifier.height(6.dp))
                    Text("Instruções: ${agent.persona.ifBlank { "padrão do app" }}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) { Text("Fechar") }
            }
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Apagar conversa?",
            text = "Apaga somente a conversa aberta com ${agent.name} neste aparelho.",
            confirmLabel = "Apagar conversa",
            onDismiss = { confirmClear = false },
            onConfirm = {
                state.clearAgentChat(agentId)
                confirmClear = false
            }
        )
    }
}
