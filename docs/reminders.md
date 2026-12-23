# Avisos

O Jeeves manda até dois avisos por dia, agendados no próprio celular, sem serviço de push.

- **Resumo da manhã** (padrão 07:00): os compromissos do dia e as tarefas que vencem, com as atrasadas primeiro.
- **Check-in da noite** (padrão 21:30): as tarefas em aberto. Só sai se houver alguma.

Os dois dependem do [vínculo com a conta Google](google-account.md). Sem ele, nada é agendado. Os horários, as férias (um período em que nada sai) e o liga/desliga ficam em **Ajustes › Quando ele avisa**.

Cada mudança nessa tela vale na hora; não há botão de salvar.

## Limite importante: a última leitura

O texto usa a última vez que o app leu a agenda e as tarefas: ao abrir, ao voltar para ele e em **Atualizar**. Com o app fechado, ele não lê de novo. Uma tarefa concluída no Google à tarde ainda aparece no check-in da noite se o Jeeves não foi aberto depois.

Quem não abrir o app continua recebendo os avisos por duas semanas depois da última leitura. Passado esse prazo eles param, porque o texto já não valeria.

## Permissão

Os avisos começam desligados. O app pede a permissão de notificação só quando a pessoa toca em **Ligar avisos**. O alarme exato não é pedido: a partir do Android 14 ele vem desligado, e sem ele o Android pode atrasar o aviso. Para ligar: Configurações › Apps › Acesso especial › **Alarmes e lembretes**.

## Outros limites

- **Celular desligado na hora do aviso:** aquele aviso não sai. O próximo é reagendado quando o celular liga e é desbloqueado.
- **Mudança de fuso ou de relógio:** o próximo aviso se ajusta sozinho.
- **Tela de bloqueio:** o que aparece depende da configuração do Android ([segurança](security.md#a-tela-de-bloqueio)).
- **Economia de bateria:** alguns fabricantes seguram os alarmes. Se os avisos não chegarem:
  - **Xiaomi / POCO / Redmi:** Configurações › Apps › Jeeves › Economia de bateria › **Sem restrições**, e ligue o **Início automático**.
  - **Samsung:** Configurações › Bateria › Limites de uso em segundo plano: tire o Jeeves de "apps em suspensão" e "apps em suspensão profunda".
  - **Motorola e outros:** Configurações › Apps › Jeeves › Bateria › **Sem restrições**.

Código: o plano é puro, em `core` (`Reminders.kt`). O alarme e a notificação ficam em `app` (`Reminders.kt`). Só o próximo aviso fica agendado; quando ele sai, o seguinte é marcado.
