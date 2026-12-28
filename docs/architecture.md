# Arquitetura: um leitor local no Android

O Jeeves é um assistente pessoal. Ele mostra a agenda e as tarefas do Google do dia, avisa de manhã e à noite e guarda o controle financeiro da pessoa. Do Google, só lê.

Ele nasceu em 22 de dezembro de 2026 do código do [My Board](https://github.com/rya112/my-board), um app web dentro do Android, e no dia seguinte foi reescrito em Kotlin nativo.

## Por quê

- **Um lugar só para cada dado.** As tarefas e os compromissos já vivem no Google; uma segunda lista no app só dividia a atenção.
- **Menos a perder.** A agenda e as tarefas são relidas do Google: num celular novo, basta instalar e vincular. A exceção são os [dados de finanças](#dados-próprios).
- **Menos peças.** Sem servidor, não há porta exposta, credencial nem sistema para atualizar. Sem navegador embutido (WebView) nem pacotes npm, há menos código de terceiros para acompanhar.

## Como fica

| Peça | Como |
|---|---|
| App | Kotlin com Jetpack Compose |
| Agenda | Google Calendar API, só leitura ([agenda](calendar.md)) |
| Tarefas | Google Tasks API, só leitura |
| Login | Um vínculo só para as duas, com o login do Android ([conta Google](google-account.md)) |
| Avisos | Um alarme do Android por vez, no próprio celular ([avisos](reminders.md)) |
| Dados | Configuração (com a hora do próximo aviso), última leitura e finanças, em três arquivos na área privada do app |
| Distribuição | APK assinado no GitHub Releases ([versões](release.md)) |

O código se divide em dois módulos:

- `core`: as regras, sem Android e sem acesso à rede. Monta os endereços pedidos ao Google, interpreta as respostas, planeja os avisos, escreve os textos do dia, lê os arquivos do banco e cuida do arquivo de finanças e do backup cifrado. É onde ficam os testes.
- `app`: as telas, o login, a conexão, os arquivos, o bloqueio da aba Finanças e o alarme. Não tem testes de unidade: quem o confere é o teste no emulador, no CI.

## Dados próprios

O controle financeiro guarda [lançamentos, renda, contas fixas e limites](finances.md), e quais movimentos já foram importados ou deixados de fora. Esses dados são da pessoa e não existem em outro lugar. Por isso, o arquivo deles (`finances.json`) segue regras mais rígidas que os outros dois:

- **Ausente, ilegível e de versão mais nova são casos diferentes.** Só o primeiro começa do zero.
- **O que não foi lido por inteiro nunca é sobrescrito**, a não ser que a pessoa restaure um backup ou apague tudo, com confirmação. Um campo desconhecido já basta para o app recusar o arquivo e deixá-lo como está.
- **Só conta como salvo o que foi gravado.** Cada mudança vai para um segundo arquivo, que só substitui o primeiro quando está completo. Se falhar, vale o anterior, e o app diz o motivo.
- **O formato tem versão.** Qualquer mudança nele, mesmo um campo novo, aumenta o número. O app lê todas as versões anteriores e grava na atual; um app mais antigo recusa o arquivo novo, sem mexer nele.
- **Os valores são centavos inteiros**, sem arredondamento.

Desvincular o Google não mexe nesse arquivo. Desinstalar o app o apaga; para isso há o [backup](finances.md#backup), que a pessoa faz quando quer.

## O que sai do aparelho

| Dado | Para onde | Quando |
|---|---|---|
| Nada | — | Até vincular o Google |
| O pedido de leitura da agenda e das tarefas, com o token da conta | Google (`www.googleapis.com` e `tasks.googleapis.com`) | Com o Google vinculado: ao abrir, ao voltar para o app, em **Atualizar** e na hora de cada aviso |
| O token a cancelar | Google (`oauth2.googleapis.com`) | Ao desvincular |
| O backup das finanças, cifrado | O lugar que a pessoa escolher, pelo seletor de arquivos do Android | Só quando ela faz um backup |

Não há servidor do Jeeves, analytics nem telemetria. O login usa a biblioteca oficial do Google (`play-services-auth`), que conversa com o Google Play Services do celular.

Como os dados são protegidos no celular e no caminho está em [segurança](security.md).

## Princípios

1. **Do Google, só leitura.** O app não pede ao Google a permissão de mudar a agenda ou as tarefas, nem ao Android o acesso ao calendário do celular.
2. **Os dados são da pessoa.** Nada de telemetria ou anúncios.
3. **Permissão na hora do uso.** O Google e as notificações começam desligados, e cada pedido vem com o motivo.
4. **Dizer o que não sabe.** Sem conexão, o app mostra a última leitura com a data dela, e não finge que está em dia.

## Limites conhecidos

- Sem conexão na hora do aviso, ele sai com a última leitura e diz de quando ela é ([avisos](reminders.md)).
- Não funciona em celular sem os serviços do Google.
- A agenda mostra só os calendários da conta Google vinculada ([agenda](calendar.md#limites)).
- Só Android. Uma versão para iPhone seria outro app.
