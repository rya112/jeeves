# Finanças

> Em construção ([#3](https://github.com/rya112/jeeves/issues/3)): ainda faltam as contas fixas, os limites por categoria e a importação de extrato.

A aba **Finanças** guarda o que a pessoa gasta e recebe. Ela funciona sem o Google vinculado, sem internet e sem configurar nada.

## Lançar

1. Toque em **+ Novo lançamento**.
2. Digite o valor. Ele se preenche a partir dos centavos: 1, 2, 3, 4 vira R$ 12,34.
3. Escolha a categoria e toque em **Salvar**.

A data já vem como hoje, e a descrição é opcional. Para uma receita, troque **Gasto** por **Receita**.

## Ver, mudar e apagar

A aba mostra um mês por vez, com o total de gastos e de receitas; as setas trocam o mês. Toque em um lançamento para mudar ou apagar. Apagar pede confirmação e não tem volta.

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
- Restaurar **substitui** os lançamentos do celular; não junta os dois.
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

Como o arquivo é protegido contra perda está em [arquitetura](architecture.md#dados-próprios). As regras ficam em `core` (`Finance.kt`, `Money.kt` e `Backup.kt`); as telas, em `FinancesScreen.kt`, `EntryScreen.kt`, `BackupScreen.kt` e `LockScreen.kt`. A cifra está em [segurança](security.md#o-backup-das-finanças).
