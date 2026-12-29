# Finanças

A aba **Finanças** guarda o que a pessoa gasta e recebe. Ela funciona sem o Google vinculado, sem internet e sem configurar nada.

## Lançar

1. Toque no **+**, na barra de baixo. Ele aparece em todas as telas.
2. Digite o valor no teclado da tela. Ele se preenche a partir dos centavos: 1, 2, 3, 4 vira R$ 12,34.
3. Escolha a categoria. A frase no topo mostra o que será guardado: "Gastei R$ 12,34 em Mercado, hoje."
4. Toque em **Salvar**.

A data já vem como hoje; troque em **Mudar a data**. A descrição é opcional. Para uma receita, troque **Gasto** por **Receita**.

**Estorno** é o dinheiro que voltou de um gasto. Escolha a categoria da compra: ele diminui o gasto dela e o do mês, também no limite, e não conta como receita. Vale no mês em que o dinheiro voltou; se a compra foi em outro mês, o gasto pode ficar abaixo de zero.

## Ver, mudar e apagar

A aba mostra um mês por vez, em uma linha do tempo: o último dia fica em cima, e o mordomo marca hoje. As setas trocam o mês. Toque em um lançamento para mudar ou apagar. Apagar pede confirmação e não tem volta.

Num mês com muitos lançamentos, os mais antigos abrem em **Ver o mês inteiro**.

## Quanto resta no mês

É opcional, e dá para completar depois. Toque em **Renda, contas fixas e limites**, escolha a aba **Renda** ou **Contas** e cadastre:

- a **renda**, com o valor e o dia em que ela entra;
- as **contas fixas**, com nome, valor e dia do vencimento. Dia 31 vale o último dia nos meses mais curtos.

Toque em cada campo para preencher; o botão diz o que falta. Cada aba mostra a soma do mês.

No topo da aba aparece **Resta**: o que entra no mês (recebido e a receber), menos os gastos e as contas ainda não pagas. Sem renda nem receita, o app mostra só o que foi gasto, sem inventar um saldo. **Totais, categorias e limites** abre as somas do mês e de cada categoria.

**Pagar uma conta:** toque nela na linha do mês. Em aberto, ela fica no dia do vencimento ou, se já venceu, junto de hoje. O app cria o gasto uma única vez, com a data de hoje. Para desfazer, desmarque a caixa: o gasto é apagado. Se o valor veio diferente, toque no nome e corrija. Com a renda é igual, ao receber.

- As contas que vencem no dia ou estão atrasadas aparecem na tela Dia e nos [avisos](reminders.md#contas-fixas), só em número.
- Se você já lançou a conta deste mês à mão, escolha começar no próximo, para não contar duas vezes.
- Mudar ou apagar uma conta fixa não altera os meses já pagos. Nos meses não pagos, inclusive passados, vale o valor novo.

## Limites por categoria

Também opcionais. Em **Renda, contas fixas e limites**, na aba **Limites**, toque em **+ Novo limite**, escolha a categoria e digite o máximo para gastar nela por mês. Para mudar ou tirar, toque no limite. **Totais, categorias e limites** mostra quanto foi usado e quanto resta, e o topo da aba avisa com texto:

- a partir de 80%, "Perto do limite";
- com o valor exato, "Chegou ao limite";
- acima dele, "Passou R$ 50,00 do limite".

O limite vale do mês em que foi definido em diante, até ser mudado ou tirado; os meses anteriores ficam como estavam. Contas fixas só contam no limite da categoria depois de pagas. O app não impede nenhum lançamento.

## Importar o extrato ou a fatura

Em vez de lançar tudo à mão, dá para trazer o extrato da conta em **OFX**, um formato comum a vários bancos, e a fatura do **cartão C6 em CSV**. O app reconhece o formato sozinho.

1. No banco, exporte o arquivo e deixe-o onde o celular alcance, no Google Drive por exemplo.
2. Em Finanças, toque em **Importar extrato ou fatura** e escolha o arquivo.
3. Confira a lista, desmarque o que não é gasto nem receita e toque em **Importar**.

- **Nada é gravado antes de confirmar**, e o app não pede a senha do banco nem envia o arquivo.
- **Importar de novo não duplica.** O app reconhece o que já entrou pela conta, data, valor e descrição, e lembra o que você deixou de fora. Os períodos podem se sobrepor.
- **Possíveis repetidos vêm desmarcados:** um lançamento de mesmo valor até 3 dias antes ou depois, um movimento já importado com a mesma data e o mesmo valor, mas outro texto, ou uma conta fixa de mesmo valor até 5 dias do vencimento. Se for uma conta fixa em aberto, marque-a como paga em vez de importar.
- **Investimentos e resgates** (CDB, aplicação) também vêm desmarcados: o dinheiro só mudou de lugar.
- **Pagamento de fatura** vem marcado, com um aviso. Se você lança as compras do cartão uma a uma, desmarque-o. Se elas vieram da fatura do C6, ele já vem desmarcado.
- **Categoria:** repete a última usada para a mesma descrição. Sem uma anterior, usa a do C6, quando a correspondência é segura, ou entra em "Outros gastos" ou "Outras receitas", e dá para mudar em cada lançamento.
- **Desfazer:** na mesma tela, apaga o que a última importação trouxe, também o que foi mudado depois.
- **Tamanho:** até 5 MB e 5.000 movimentos, só em reais.

**C6 Bank:** o extrato da conta sai em OFX, pelo Web Banking. O banco muda o identificador de cada movimento (FITID) a cada exportação e, às vezes, também o texto; por isso o app não usa o FITID.

### Fatura do cartão C6

A fatura sai em PDF, XLS ou CSV; o app lê o **CSV**. Prefira a fatura já fechada.

- **Compras no lugar do pagamento.** Cada compra vira um gasto. O pagamento recebido vem desmarcado, porque senão o mesmo dinheiro contaria duas vezes. Se o pagamento da fatura já estiver no app, a tela aponta qual é, para você apagar.
- **Mês:** cada compra conta no dia em que foi feita, e não no vencimento.
- **Parcelas:** o C6 às vezes repete a data da compra original. Nesse caso, a parcela conta no mesmo dia do mês, dentro do período da fatura, que o app deduz pela última compra.
- **Estornos** e outros créditos no cartão diminuem o gasto da categoria: a da compra, se o app a reconhece pelo nome, a do C6 ou "Outros gastos". No extrato da conta, só o que o banco chama de estorno. Os importados por uma versão anterior continuam como "Outras receitas"; troque-os para **Estorno** no lançamento.
- **Compras em dólar** entram pelo valor em reais da fatura.

## Proteção

A aba pede a biometria ou a senha do celular para abrir, e de novo depois de sair do app. O que estava sendo digitado em um lançamento continua lá. Fazer um backup também pede a confirmação.

Enquanto a aba está na tela, o Android não deixa capturar a imagem nem mostra o conteúdo na lista de apps recentes.

- **Esconder os valores:** toque no olho ao lado do título. A escolha fica guardada.
- **Desligar a proteção:** em **Ajustes › Proteger Finanças**, com a mesma confirmação.
- **Celular sem bloqueio de tela:** não há o que pedir, e a aba avisa que está aberta. Crie uma senha nas configurações do Android.

## Backup

O backup é um arquivo cifrado com uma senha que só a pessoa sabe. Ele fica onde ela escolher: no próprio celular, no Google Drive ou em outro app de arquivos. O Jeeves não o envia sozinho.

**Fazer:** em Finanças, toque em **Fazer ou restaurar backup**, crie uma senha de pelo menos 10 caracteres e escolha onde salvar. Um arquivo só no próprio celular se perde junto com ele.

**Restaurar:** no mesmo lugar, toque em **Escolher arquivo** e digite a senha. O app mostra a data e quantos lançamentos há no backup, e só troca os dados do celular depois da confirmação.

- **Sem a senha, não há como recuperar o backup.** O app não a guarda.
- Restaurar **substitui** os lançamentos, a renda, as contas fixas, os limites e o registro das importações do celular; não junta os dois.
- O app diz quando foi o último backup e lembra de fazer outro depois de uma semana com mudanças. Ele não sabe se o arquivo ainda existe.

**Apagar dados de finanças**, na mesma tela, apaga tudo do celular. Os arquivos de backup continuam onde estão.

## Se algo der errado

| Mensagem | O que quer dizer |
|---|---|
| "Não foi possível salvar" | O lançamento não foi guardado. Libere espaço no celular e tente de novo. |
| "Não foi possível ler os seus dados de finanças" | O arquivo está danificado ou não pôde ser aberto. O app não mexe nele nem aceita lançamentos novos. Restaure um backup ou, sem ele, apague os dados para recomeçar. |
| "São de uma versão mais nova do Jeeves" | O app foi trocado por uma versão mais antiga. Instale a mais nova. |
| "A senha não confere, ou o arquivo foi alterado" | O app não tem como saber qual dos dois. Confira maiúsculas e espaços e tente de novo. |
| "Este arquivo não é um backup do Jeeves" | Escolha o arquivo que termina em `.backup`. |

## Limites

- **O backup é manual:** o que foi lançado depois do último se perde com o celular ou ao desinstalar o app.
- As categorias são fixas, e só há reais.

Como o arquivo é protegido contra perda está em [arquitetura](architecture.md#dados-próprios). As regras ficam em `core` (`Finance.kt`, `Money.kt`, `Recurring.kt`, `Limits.kt`, `Statement.kt`, `Ofx.kt`, `CardBill.kt`, `Import.kt` e `Backup.kt`); as telas, em `FinancesScreen.kt`, `EntryScreen.kt`, `RecurringScreens.kt`, `Form.kt`, `ImportScreen.kt`, `BackupScreen.kt` e `LockScreen.kt`. A cifra está em [segurança](security.md#o-backup-das-finanças).
