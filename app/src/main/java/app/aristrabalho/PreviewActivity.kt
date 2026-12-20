package app.aristrabalho

// ATIVIDADE SÓ DE PREVIEW (existe apenas na cópia de preview, NÃO no app entregue).
// Abre as telas reais do Aris Trabalho com dados de exemplo criados só para a foto:
// extra "screen" = home | form | chat | tasks | group.
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = intent.getStringExtra("screen") ?: "home"
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF4F46E5),
                    secondary = Color(0xFF0F766E),
                    tertiary = Color(0xFFB45309)
                ),
                typography = Typography()
            ) {
                Surface(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    val state = remember { ArisState(applicationContext) }
                    var ready by remember { mutableStateOf(false) }
                    var error by remember { mutableStateOf("") }
                    LaunchedEffect(Unit) {
                        try {
                            seedExamples(state)
                            ready = true
                        } catch (t: Throwable) {
                            error = "Erro no preview: ${t.javaClass.simpleName}: ${t.message}"
                        }
                    }
                    when {
                        error.isNotBlank() -> Text(error)
                        !ready -> Text("Carregando preview...")
                        screen == "form" -> AgentFormScreen(state = state, editId = null, onBack = {})
                        screen == "chat" -> AgentChatScreen(state = state, agentId = 1L, onBack = {}, onEdit = {})
                        screen == "tasks" -> TasksScreen(state = state)
                        screen == "group" -> GroupChatScreen(state = state, groupId = 1L, onBack = {})
                        else -> AgentsHome(state = state, onOpenChat = {}, onNew = {}, onEdit = {})
                    }
                }
            }
        }
    }

    private suspend fun seedExamples(state: ArisState) {
        if (state.db.agentDao().getById(1L) != null) return
        val nina = state.db.agentDao().insert(
            AgentEntity(
                name = "Nina",
                specialty = "Redatora de textos",
                persona = "Você é a Nina, redatora clara e simpática. Escreve títulos, roteiros curtos e textos de humor em português.",
                colorHex = 0xFF4F46E5.toInt()
            )
        )
        val bento = state.db.agentDao().insert(
            AgentEntity(
                name = "Bento",
                specialty = "Programador",
                persona = "Você é o Bento, programador paciente. Explica código passo a passo, sem enrolação.",
                colorHex = 0xFF0F766E.toInt()
            )
        )
        val theo = state.db.agentDao().insert(
            AgentEntity(
                name = "Theo",
                specialty = "Pesquisador",
                persona = "Você é o Theo, pesquisador direto. Resume informações em tópicos curtos e claros.",
                colorHex = 0xFFB45309.toInt()
            )
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = nina, groupId = 0, senderName = "", role = "user", content = "Escreva um título para meu vídeo de humor")
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = nina, groupId = 0, senderName = "Nina", role = "assistant", content = "Claro! Um título que combina: Eu só ia dizer oi... e deu KABOOM! Quer mais três opções?")
        )
        val group = state.db.groupDao().insert(
            GroupEntity(name = "Equipe do vídeo", coordinatorId = nina, memberIdsCsv = "$nina,$bento,$theo")
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = 0, groupId = group, senderName = "Você", role = "user", content = "Montem o roteiro curto do próximo vídeo de humor")
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = nina, groupId = group, senderName = "Nina", role = "assistant", content = "Roteiro pronto: começo com o problema, meio com a confusão e final com a frase de efeito.")
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = bento, groupId = group, senderName = "Bento", role = "assistant", content = "Revisado. As falas ficaram curtas e dá para gravar tudo com o celular.")
        )
        state.db.messageDao().insert(
            MessageEntity(agentId = nina, groupId = group, senderName = "Nina (coordenadora)", role = "assistant", content = "Síntese: roteiro aprovado pela equipe, pronto para gravar.")
        )
        state.db.taskDao().insert(
            TaskEntity(
                title = "Escrever o roteiro curto do vídeo",
                description = "A Nina escreve a primeira versão e o Bento revisa.",
                agentId = nina,
                status = "pendente"
            )
        )
    }
}
