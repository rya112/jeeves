# Avisos

O Jeeves manda até dois avisos por dia, agendados no próprio celular, sem serviço de push.

- **Resumo da manhã** (padrão 07:00): os compromissos do dia, as tarefas que vencem, com as atrasadas primeiro, e quantas contas fixas vencem ou estão atrasadas.
- **Check-in da noite** (padrão 21:30): as tarefas e as contas em aberto. Só sai se houver alguma.

A agenda e as tarefas dependem do [vínculo com a conta Google](google-account.md); as [contas fixas](finances.md#quanto-resta-no-mês), não. Sem o Google, os avisos saem só nos dias com conta em aberto. Os horários, as férias (um período em que nada sai) e o liga/desliga ficam em **Ajustes › Quando ele avisa**.

Cada mudança nessa tela vale na hora; não há botão de salvar.

## Contas fixas

O aviso diz só quantas são ("2 contas vencem hoje, 1 atrasada"), sem nomes nem valores, porque ele aparece fora do bloqueio da aba Finanças. A tela Hoje mostra o mesmo texto.

Uma conta em aberto entra nos avisos todos os dias, a partir do vencimento, até ser marcada como paga em Finanças. Contas atrasadas de meses anteriores também contam.

## De onde vem o texto

Na hora do aviso, mesmo com o app fechado, o Jeeves lê o Google de novo e só então monta o texto. Uma tarefa concluída à tarde não aparece mais no check-in da noite. O aviso pode sair alguns segundos depois do horário por causa dessa leitura.

Se ela não terminar em 15 segundos (sem conexão, por exemplo), o aviso sai com a última leitura e diz de quando ela é: "Sem leitura nova: dados de 23/12 às 14:58."

Sem nenhuma leitura por duas semanas, a agenda e as tarefas saem dos avisos, porque o texto já não valeria. Abrir o app com conexão as traz de volta. As contas fixas ficam no celular e continuam nos avisos.

## Permissão

Os avisos começam desligados. O app pede a permissão de notificação só quando a pessoa toca em **Ligar avisos**. O alarme exato não é pedido: a partir do Android 14 ele vem desligado, e sem ele o Android pode atrasar o aviso. Para ligar: Configurações › Apps › Acesso especial › **Alarmes e lembretes**.

## Outros limites

- **Celular desligado na hora do aviso:** aquele aviso não sai. O próximo é reagendado quando o celular liga e é desbloqueado.
- **Aviso atrasado:** se o Android atrasar um aviso, ele ainda sai no mesmo dia, também se você abrir o app antes. Se a hora do aviso seguinte já tiver chegado, sai só o seguinte.
- **Mudança de fuso ou de relógio:** o próximo aviso se ajusta sozinho.
- **Tela de bloqueio:** o que aparece depende da configuração do Android ([segurança](security.md#a-tela-de-bloqueio)).
- **Economia de bateria:** alguns fabricantes seguram os alarmes. Se os avisos não chegarem:
  - **Xiaomi / POCO / Redmi:** Configurações › Apps › Jeeves › Economia de bateria › **Sem restrições**, e ligue o **Início automático**.
  - **Samsung:** Configurações › Bateria › Limites de uso em segundo plano: tire o Jeeves de "apps em suspensão" e "apps em suspensão profunda".
  - **Motorola e outros:** Configurações › Apps › Jeeves › Bateria › **Sem restrições**.

Código: o plano é puro, em `core` (`Reminders.kt`). O alarme e a notificação ficam em `app` (`Reminders.kt`). Só o próximo aviso fica agendado; quando ele dispara, o seguinte é marcado antes da leitura.
