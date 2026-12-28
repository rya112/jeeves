# Finanças

> Em construção ([#3](https://github.com/rya112/jeeves/issues/3)). A aba só entra em uma versão publicada junto com o bloqueio ([#7](https://github.com/rya112/jeeves/issues/7)) e o backup ([#8](https://github.com/rya112/jeeves/issues/8)). Até lá, ela aparece só no APK de teste.

A aba **Finanças** guarda o que a pessoa gasta e recebe. Ela funciona sem o Google vinculado, sem internet e sem configurar nada.

## Lançar

1. Toque em **+ Novo lançamento**.
2. Digite o valor. Ele se preenche a partir dos centavos: 1, 2, 3, 4 vira R$ 12,34.
3. Escolha a categoria e toque em **Salvar**.

A data já vem como hoje, e a descrição é opcional. Para uma receita, troque **Gasto** por **Receita**.

## Ver, mudar e apagar

A aba mostra um mês por vez, com o total de gastos e de receitas; as setas trocam o mês. Toque em um lançamento para mudar ou apagar. Apagar pede confirmação e não tem volta.

## Se algo der errado

| Mensagem | O que quer dizer |
|---|---|
| "Não foi possível salvar" | O lançamento não foi guardado. Libere espaço no celular e tente de novo. |
| "Não foi possível ler os seus dados de finanças" | O arquivo está danificado ou não pôde ser aberto. O app não mexe nele nem aceita lançamentos novos. |
| "São de uma versão mais nova do Jeeves" | O app foi trocado por uma versão mais antiga. Instale a mais nova. |

## Limites

- **Ainda não há backup:** desinstalar o app ou perder o celular apaga os lançamentos.
- As categorias são fixas, e só há reais.

Como o arquivo é protegido contra perda está em [arquitetura](architecture.md#dados-próprios). As regras ficam em `core` (`Finance.kt` e `Money.kt`); as telas, em `FinancesScreen.kt` e `EntryScreen.kt`.
