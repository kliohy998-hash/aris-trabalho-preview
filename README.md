# Aris Trabalho

App Android original de agentes de IA para trabalho, em português, para
Galaxy A32 (arm64-v8a, Android 8.0+).

- Crie agentes com nome, cor/avatar, especialidade e instruções próprias.
- Cada agente tem provedor, modelo e chave próprios opcionais; o que ficar
  vazio usa o padrão de Ajustes.
- Conversa salva por agente, grupo de trabalho com coordenador e síntese,
  tarefas executadas pelo agente responsável, memórias por agente e busca
  local em tudo.
- Exporta conversas e resultados de tarefas como texto/Markdown, com
  compartilhar e copiar.
- Sem chave configurada por um adulto no aparelho, o app mostra o erro real
  do provedor — não inventa resposta.

Build: `classes` via GitHub Actions (`.github/workflows/build.yml`),
`./gradlew assembleDebug`. Sem computador virtual E2B/Instabox nesta versão.
