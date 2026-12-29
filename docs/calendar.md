# Agenda

A tela Dia e o resumo da manhã mostram os compromissos do Google Agenda. O app só lê: não cria, não muda e não apaga eventos, e nem pede ao Google a permissão de escrever.

A agenda vem junto com as tarefas, no mesmo [vínculo com a conta Google](google-account.md).

## O que aparece

- **Tela Dia**: o dia em uma linha, com o mordomo na hora atual. Acima dele, os compromissos que já passaram (a partir de três, recolhidos em "Mais cedo"); abaixo, os que faltam, com destaque para o de agora ou o próximo. Os de dia todo ficam no topo.
- **Resumo da manhã** ([avisos](reminders.md)): uma linha "📅" com os eventos daquele dia.

Ficam de fora os eventos cancelados, os convites que a pessoa recusou e o "local de trabalho". Eventos repetidos vêm já expandidos pelo Google. Os horários seguem o fuso do celular; os de dia todo ficam no dia marcado em qualquer fuso.

## Escolher os calendários

Em **Ajustes › Calendários** aparecem os calendários da conta. No começo, vale o que está marcado no Google Agenda; o que a pessoa marcar ou desmarcar no Jeeves passa a valer só nele. Um calendário novo segue o Google Agenda.

## Limites

- Só os calendários da conta Google vinculada. Os de outras contas (Outlook, por exemplo) e os locais do celular não aparecem.
- Calendários compartilhados só como "livre/ocupado" ficam de fora: não têm eventos para mostrar.
- O app lê 28 dias, contando hoje. Sem internet, mostra a última leitura e diz de quando ela é. Passados esses dias sem uma leitura nova, a agenda some da tela em vez de parecer vazia.

## De onde vem e para onde vai

- Vem da Google Calendar API, direto para o celular. O app pede só o identificador, o título, o horário e a situação de cada evento e a resposta ao convite; descrição, local e links não são pedidos.
- A última leitura fica na área privada do app, e desvincular apaga.
- Quem faz o pedido é o `GoogleClient.kt`; os endereços e a interpretação das respostas são puros, no módulo `core` (`Google.kt` e `Calendar.kt`).
