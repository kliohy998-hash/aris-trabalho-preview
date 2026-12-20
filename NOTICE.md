# Aris Trabalho — projeto original

O código deste aplicativo (arquivos em `app/src/main/java/app/aristrabalho/`,
recursos em `app/src/main/res/` e configurações de build) foi escrito do zero
neste repositório. Nenhum arquivo, classe ou recurso veio de outro app de
agentes (MD3-Agent, Codync, RikkaHub, Kryzz AI, AnythingLLM ou qualquer outro).
Ideias de experiência (agentes, conversa por agente, grupo com coordenador)
foram usadas apenas como conceito de produto, sem cópia de código.

## Bibliotecas de terceiros usadas de verdade

Somente bibliotecas públicas incluídas pelo Gradle e realmente chamadas pelo
código entram no APK:

- AndroidX Core (`androidx.core:core-ktx:1.13.1`) — utilitários Android e
  FileProvider para compartilhar exportações.
- AndroidX Activity Compose (`androidx.activity:activity-compose:1.9.3`) —
  atividade Compose.
- Jetpack Compose BOM `2024.10.01` (`androidx.compose.ui:ui`,
  `ui-graphics`, `ui-tooling-preview` em debug e
  `androidx.compose.material3:material3`) — toda a interface.
- AndroidX Lifecycle Runtime KTX (`androidx.lifecycle:lifecycle-runtime-ktx:2.8.6`)
  — base de ciclo de vida usada pelas dependências de tela.
- Kotlinx Coroutines Android (`org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0`)
  — chamadas de rede fora da tela e fluxos do banco.
- AndroidX Room (`room-runtime`/`room-ktx`/`room-compiler` 2.6.1) — banco local
  de agentes, conversas, grupos, tarefas e memórias.
- OkHttp (`com.squareup.okhttp3:okhttp:4.12.0`) — HTTP real para o provedor
  compatível com OpenAI (`/chat/completions` e `GET /models` no teste).
- Coil Compose (`io.coil-kt:coil-compose:2.7.0`) — carrega a foto do avatar
  pela URL digitada no cadastro do agente; sem URL, mostra letra colorida.

O JSON do provedor usa `org.json`, que já vem no Android. Nenhuma outra
dependência de terceiros é declarada.

## Segredos

Nenhuma chave, senha, conta ou crédito está embutido no código ou no APK.
Chaves digitadas por um adulto no aparelho são criptografadas com código
próprio sobre o Android Keystore (AES/GCM) e guardadas só no aparelho.
