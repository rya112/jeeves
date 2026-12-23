# Arquitetura: um leitor local no Android

O Jeeves é um assistente pessoal. A primeira versão mostra a agenda e as tarefas do Google do dia, avisa de manhã e à noite, e só lê.

Ele nasceu em 22 de dezembro de 2026 do código do [My Board](https://github.com/rya112/my-board), já sem a gamificação e as outras funções que criavam dados. O histórico anterior está naquele repositório.

## Por quê

- **Um lugar só para cada dado.** As tarefas e os compromissos já vivem no Google; uma segunda lista no app só dividia a atenção.
- **Menos a perder.** O app não tem dado próprio: num celular novo, basta instalar e vincular o Google. Por isso não precisa de backup nem de banco de dados.
- **Menos peças.** Sem servidor, não há porta exposta, credencial nem sistema para atualizar.

## Como fica

| Peça | Como |
|---|---|
| App | Preact, empacotado com Capacitor para Android |
| Agenda | Google Calendar API, só leitura ([agenda](calendar.md)) |
| Tarefas | Google Tasks API, só leitura |
| Login | Um vínculo só para as duas, com o login do Android ([conta Google](google-account.md)) |
| Avisos | Notificações agendadas no próprio celular ([avisos](reminders.md)) |
| Dados | Configuração e última leitura da agenda e das tarefas, no armazenamento local do app |
| Distribuição | APK assinado no GitHub Releases ([versões](release.md)) |

O código se divide em `packages/core` (regras puras, sem I/O) e `packages/app` (telas, plugins nativos e avisos).

## O que sai do aparelho

| Dado | Para onde | Quando |
|---|---|---|
| Nada | — | Até vincular o Google |
| O pedido de leitura da agenda e das tarefas, com o token da conta | Google (`www.googleapis.com` e `tasks.googleapis.com`) | Com o Google vinculado: ao abrir, ao voltar para o app e em **Atualizar** |
| O token a cancelar | Google (`oauth2.googleapis.com`) | Ao desvincular |

Não há servidor do Jeeves, analytics nem telemetria. O login usa a biblioteca oficial do Google (`play-services-auth`), que conversa com o Google Play Services do celular.

O WebView, onde roda a interface, não acessa a rede. Só o lado nativo acessa, por HTTPS e em endereços fixos. O backup automático do Android fica desligado para o app.

## Princípios

1. **Só leitura.** O app não pede ao Google a permissão de mudar a agenda ou as tarefas, nem ao Android o acesso ao calendário do celular.
2. **Os dados são da pessoa.** Nada de telemetria ou anúncios.
3. **Permissão na hora do uso.** O Google e as notificações começam desligados, e cada pedido vem com o motivo.
4. **Dizer o que não sabe.** Sem conexão, o app mostra a última leitura com a data dela, e não finge que está em dia.

## Limites conhecidos

- Os avisos usam a última leitura: o que mudar no Google depois só entra quando o app abrir ([avisos](reminders.md)).
- Não funciona em celular sem os serviços do Google.
- A agenda mostra só os calendários da conta Google vinculada ([agenda](calendar.md#limites)).
- iOS fica para depois (a distribuição custa US$ 99/ano).
