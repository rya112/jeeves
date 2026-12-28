# Jeeves

Um assistente pessoal para Android, em Kotlin. Por enquanto, ele reúne os compromissos e as tarefas do Google do dia e avisa de manhã e à noite. **Do Google, só lê:** não muda nada na sua agenda nem nas suas tarefas. Sem servidor e sem rastreamento.

## O que faz

- **Agenda:** os eventos de hoje do Google Agenda ([docs/calendar.md](docs/calendar.md)).
- **Tarefas:** as tarefas abertas do Google Tarefas.
- **Um vínculo só:** a agenda e as tarefas vêm juntas, com o login do Android ([docs/google-account.md](docs/google-account.md)).
- **Avisos:** resumo da manhã e check-in da noite, agendados no próprio celular ([docs/reminders.md](docs/reminders.md)).
- **Finanças**: gastos, receitas e contas fixas, com quanto resta no mês, guardados só no celular, com a aba protegida pela biometria ou senha do aparelho, importação de extrato (OFX) e da fatura do cartão C6 (CSV) e backup cifrado ([docs/finances.md](docs/finances.md)).

Para criar, mudar ou concluir compromissos e tarefas, use os apps do Google.

## Instalar

O APK sai em [Releases](https://github.com/rya112/jeeves/releases), para Android 8 ou mais novo.

- **Passo a passo para quem nunca instalou um APK:** [docs/installation.md](docs/installation.md).
- **Conferir o checksum e o certificado de assinatura:** [docs/release.md](docs/release.md#conferir-o-apk).

## Privacidade

- Não há servidor do Jeeves, analytics nem telemetria.
- A agenda e as tarefas vêm direto do Google para o celular, com permissão só de leitura. A última leitura fica na área privada do app; desvincular apaga.
- Os dados de finanças ficam na área privada do app e só saem no backup cifrado, quando você faz um. Desinstalar o app os apaga.
- O app não vê a sua senha nem guarda o token de acesso: quem cuida do login é o Android.

O que sai do aparelho está em [docs/architecture.md](docs/architecture.md#o-que-sai-do-aparelho); como os dados são protegidos, em [docs/security.md](docs/security.md).

## Desenvolvimento

Requer o JDK 21 e o Android SDK (o Android Studio traz os dois).

```
core   regras puras: agenda, tarefas, avisos, finanças e leitura das respostas do Google e dos arquivos do banco
app    o app: telas (Compose), login, conexão, arquivos e alarme
```

```bash
./gradlew ktlintCheck         # formatação (ktlintFormat corrige)
./gradlew :core:test          # testes
./gradlew :app:lintRelease    # lint do Android
./gradlew :app:assembleDebug  # APK para o emulador
```

## Contribuir

Comece por uma issue; veja o [CONTRIBUTING.md](CONTRIBUTING.md) e o [código de conduta](CODE_OF_CONDUCT.md). Falha de segurança: não abra issue; siga o [SECURITY.md](SECURITY.md).

## Licença e contato

[MIT](LICENSE). Projeto independente feito no Brasil. Contato: contato@ricardoakatsuka.com.br.
