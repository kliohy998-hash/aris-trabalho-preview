package app.aristrabalho

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import java.io.File

val AgentColors: List<Int> = listOf(
    0xFF5B6ABF.toInt(), 0xFF0F766E.toInt(), 0xFFB45309.toInt(), 0xFFBE185D.toInt(),
    0xFF0369A1.toInt(), 0xFF65A30D.toInt(), 0xFF7C3AED.toInt(), 0xFF475569.toInt()
)

@Composable
fun AgentAvatar(agent: AgentEntity, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color(agent.colorHex)),
        contentAlignment = Alignment.Center
    ) {
        if (agent.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = agent.avatarUrl,
                contentDescription = "Foto de ${agent.name}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = agent.name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        }
    )
}

@Composable
fun MessageBubble(state: ArisState, message: MessageEntity) {
    val isUser = message.role == "user"
    val isError = message.role == "error"
    val container = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (isUser) {
            Box(Modifier.weight(1f))
        }
        Card(
            modifier = Modifier.fillMaxWidth(fraction = if (isUser) 0.85f else 0.95f),
            colors = CardDefaults.cardColors(containerColor = container)
        ) {
            Column(Modifier.padding(12.dp)) {
                val label = when {
                    isUser -> "Você"
                    isError -> (message.senderName.ifBlank { "Agente" }) + " · erro"
                    else -> message.senderName.ifBlank { "Agente" }
                }
                Text(
                    text = "$label · ${state.formatTime(message.createdAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(text = message.content, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (!isUser) {
            Box(Modifier.weight(1f))
        }
    }
}

fun copyToClipboard(context: Context, label: String, text: String, state: ArisState) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    state.showNotice("Texto copiado.")
}

fun shareExportedFile(context: Context, file: File, state: ArisState) {
    try {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar arquivo"))
    } catch (e: Exception) {
        state.showNotice("Não foi possível abrir o compartilhamento: ${e.message ?: "erro"}")
    }
}
