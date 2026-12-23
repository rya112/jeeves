# Conta Google

Um único vínculo traz a [agenda](calendar.md) e as tarefas abertas do Google para a tela Hoje e para os [avisos](reminders.md). O app só lê: criar, mudar e concluir continuam nos apps do Google.

## O que aparece das tarefas

- Na tela Hoje, as atrasadas e as de hoje. Em **Tarefas**, todas as abertas, de todas as listas, inclusive as próximas e as sem data. As concluídas ficam de fora.
- Só o dia, sem a hora: a API do Google não informa o horário de uma tarefa.

O app lê a agenda e as tarefas ao abrir, ao voltar para ele e no botão **Atualizar**. Sem internet, mostra a última leitura e diz de quando ela é. As duas leituras andam juntas: se uma falha, o app mantém a cópia anterior das duas.

## De onde vem e para onde vai

- **Login:** o do próprio Android (Google Play Services). O app não vê a senha, não tem servidor e não guarda o token; quem guarda e renova é o Android.
- **Permissões:** três, todas só de leitura: `calendar.calendarlist.readonly` (a lista de calendários), `calendar.events.readonly` (os eventos) e `tasks.readonly` (as tarefas). Mesmo com um erro no app, o Google recusa qualquer mudança. O vínculo precisa das três.
- **Conexão:** direto do celular com `www.googleapis.com` (agenda), `tasks.googleapis.com` (tarefas) e, ao desvincular, `oauth2.googleapis.com`. Quem fala com a rede é o `GooglePlugin.java`; o token não chega à parte web do app.
- **No celular:** a última leitura (calendários, eventos e tarefas) fica na área privada do app.
- **Desvincular** apaga essa cópia e tira o acesso do app na conta Google. Se faltar internet nessa hora, retire o acesso em <https://myaccount.google.com/connections>.

## Configurar o Google Cloud (uma vez)

O Google só libera a leitura para apps cadastrados. O cadastro é gratuito, e nenhum segredo entra no código: o Google reconhece o app pelo nome do pacote e pelo certificado de assinatura.

1. Em <https://console.cloud.google.com>, crie um projeto (ou use um que já exista).
2. Em **APIs e serviços › Biblioteca**, ative a **Google Calendar API** e a **Google Tasks API**.
3. Em **Google Auth Platform**, preencha o nome do app e o e-mail de contato.
4. Em **Público-alvo** (*Audience*), escolha quem pode vincular:
   - **Pessoal** (*Personal*), se aparecer: só a sua conta, sem verificação e sem prazo. Não dá para trocar depois.
   - **Externo**: publique o app (**Em produção**). Em **Teste**, o acesso vence a cada 7 dias. Sem a verificação do Google, aparece o aviso "app não verificado" e há um limite de 100 pessoas.
5. Em **Acesso a dados**, adicione os três escopos:
   - `https://www.googleapis.com/auth/calendar.calendarlist.readonly`
   - `https://www.googleapis.com/auth/calendar.events.readonly`
   - `https://www.googleapis.com/auth/tasks.readonly`
6. Em **Clientes**, crie um cliente do tipo **Android**:
   - nome do pacote: `io.github.rya112.jeeves`;
   - impressão digital: o SHA-1 do certificado que assinou o APK (abaixo).

O APK de teste e o publicado têm certificados diferentes. Para usar os dois, crie um cliente Android para cada um, no mesmo projeto.

### Descobrir o SHA-1

- **Pelo CI:** o passo "APK manifest" do job Android (teste) e o "check the APK" do workflow de release imprimem o SHA-1 do certificado.
- **Pelo APK:** `apksigner verify --print-certs jeeves-X.Y.Z.apk`.

## Se não funcionar

O app mostra a mensagem e, abaixo dela, a resposta do Google, com o código do erro. Ela não contém senha nem token; informe-a ao pedir ajuda.

| Mensagem | O que conferir |
|---|---|
| "O vínculo não foi concluído" | A tela do Google foi fechada, ou o cadastro (pacote e SHA-1) não corresponde ao APK instalado. |
| "O Google não reconheceu este app" (`UNREGISTERED_ON_API_CONSOLE`, `10` ou `28444`) | O pacote e o SHA-1 do cliente **Android**: os dois precisam ser iguais aos do APK instalado. Uma mudança pode demorar alguns minutos para valer. |
| "Faltou uma permissão" | Na tela do Google, alguma caixa ficou desmarcada. Vincule de novo e deixe todas marcadas. |
| "Confira se a Google Calendar API e a Google Tasks API estão ativadas" | O passo 2, no mesmo projeto do cliente Android. A resposta do Google diz qual falta. |
| "O Google pediu para vincular a conta de novo" | Toque em **Vincular de novo**. Se repetir toda semana, o projeto está em **Teste** (passo 4). |
