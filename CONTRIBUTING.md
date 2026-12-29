# Como contribuir

Obrigado pelo interesse. O Jeeves é um projeto independente feito no Brasil, com um rumo bem definido. Por isso, **comece por uma issue**: conte o que quer mudar antes de escrever o código, para não gastar seu tempo num PR que não vai entrar.

- **Erro:** abra uma [issue](https://github.com/rya112/jeeves/issues) com os passos, a versão do app (no fim de Ajustes) e o modelo do celular. Não anexe dados reais.
- **Ideia:** abra uma issue explicando o problema que ela resolve.
- **Falha de segurança:** não abra issue. Siga o [SECURITY.md](SECURITY.md).

Ao participar, você concorda com o [código de conduta](CODE_OF_CONDUCT.md).

## O que não entra

Estes limites fazem parte do projeto e não estão em discussão:

- **Nada de rastreamento:** analytics, telemetria, anúncios, cookies.
- **Nada de escrever na agenda ou nas tarefas.** O app só lê.
- **Nada de servidor nem conta do Jeeves** (veja [docs/architecture.md](docs/architecture.md)).
- **Nenhuma conexão nova sem a pessoa ligar.** Hoje a única é a leitura da agenda e das tarefas do Google, opcional. Uma conexão nova precisa de uma issue própria e de entrar na tabela "O que sai do aparelho".

## Preparar o ambiente

Requer o JDK 21 e o Android SDK; o Android Studio traz os dois. Para mexer só nas regras (`core`), basta o JDK.

## Antes de abrir o PR

```bash
./gradlew ktlintCheck :core:test :app:lintRelease
```

`./gradlew ktlintFormat` corrige a formatação. O CI roda tudo isso, gera o APK de teste e faz um teste de fumaça no emulador Android. O PR só entra com o CI verde.

## Atualizar uma biblioteca

O build recusa uma biblioteca cujo SHA-256 não esteja em `gradle/verification-metadata.xml`. Por isso, um PR que muda uma versão, inclusive do Dependabot, falha no CI até a lista ser atualizada:

1. Espere o workflow **checksums** do PR terminar e baixe a lista nova na branch do PR:

   ```bash
   rm gradle/verification-metadata.xml
   gh run download <número da execução> -n verification-metadata -D gradle
   ```

2. Compare com `git diff`. Só devem mudar a biblioteca atualizada e as que ela traz junto. **Se mudar o checksum de uma versão que já estava na lista, não aceite:** o arquivo foi trocado no repositório de origem.
3. Faça commit da lista no mesmo PR.

Com o Android SDK instalado, `scripts/update-checksums.sh` gera a mesma lista no computador.

## Como o código é organizado

- `core`: regras puras (agenda, tarefas, avisos, finanças, backup, respostas do Google e arquivos do banco), sem Android e sem rede. Regras novas entram aqui, com teste.
- `app`: telas em Compose (`ui/`), login e conexão (`GoogleClient.kt`), arquivos (`Store.kt`), alarme e notificação (`Reminders.kt`), bloqueio, backup e importação das finanças (`FinanceLock.kt`, `BackupModel.kt` e `ImportModel.kt`). O `AppModel.kt` liga tudo às telas.
- Permissão ou componente exposto novo precisa entrar na lista de `scripts/check-apk.sh` e em [docs/security.md](docs/security.md).

## Estilo

- **Inglês** no código: nomes de arquivos, funções e variáveis, comentários, testes, scripts e CI.
- **Português** na documentação, nos textos que aparecem no app, nas issues, nos commits e nos PRs.
- Textos da tela curtos e diretos, sem jargão. Pense em quem não é de TI.
- Acessibilidade: botões com nome para o leitor de tela, contraste e alvos de toque grandes.
- Mudou um comportamento? Atualize o doc da tela em [docs](docs).

## O PR

- Um assunto por PR, ligado à issue (`Closes #N` na descrição).
- Diga o que mudou, por quê, e como testar no celular.
- Sem segredos no código: chaves, senhas e certificados ficam fora do repositório (o CI roda o gitleaks).

Ao contribuir, você concorda em licenciar sua contribuição sob a [licença MIT](LICENSE) do projeto.
