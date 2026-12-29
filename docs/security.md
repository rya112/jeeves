# Segurança do app e dos dados

O que o Jeeves protege, como, e o que fica de fora. Para avisar sobre uma falha, veja o [SECURITY.md](../SECURITY.md).

## O que há para proteger

- **O acesso à conta Google** (o token). O mais importante, e limitado: as três permissões são só de leitura.
- **A última leitura**: títulos e horários dos eventos, títulos e datas das tarefas e nomes dos calendários.
- **Os dados de finanças**: valores, datas, categorias, descrições, renda, contas fixas e limites. Não podem ser relidos de outro lugar, então perdê-los também é um risco ([como são guardados](architecture.md#dados-próprios)).
- **O próprio app**: que o APK instalado seja o que saiu deste código.

## O acesso ao Google

- O login é do Android. O app não vê a senha e **não grava o token**: ele pede um ao Google Play Services a cada leitura e o descarta no fim.
- O token só é enviado ao Google: no cabeçalho dos pedidos e, ao desvincular, no corpo do pedido que o cancela. Ele não aparece em log nem nas mensagens de erro.
- Os endereços são fixos no código, só por HTTPS, só com as autoridades certificadoras do sistema e sem seguir redirecionamento.
- O app pede só os campos que mostra. Descrição, local, links e e-mails de convidados não são baixados.
- **Desvincular** cancela o acesso no Google e apaga a cópia do celular. Se o Google não confirmar, o app diz onde retirar o acesso à mão.

## Os dados no celular

- Configuração, última leitura do Google e finanças ficam em três arquivos na área privada do app, que outros apps não leem, e fora do backup do Android e da cópia para um celular novo.
- O Android guarda esses arquivos cifrados até o primeiro desbloqueio depois de ligar o celular. O app não acrescenta outra camada de cifra: a chave ficaria no mesmo aparelho e não protegeria de quem já tem o celular desbloqueado ou acesso de root.
- O APK de teste e o publicado **não são depuráveis**: um computador ligado por USB não abre os arquivos do app. Só a versão usada no emulador do CI é.
- O texto dos avisos é montado na hora de avisar; não fica guardado no sistema antes disso.
- Quem vem da versão web: na primeira abertura, o app apaga o que ela guardou (armazenamento do WebView e textos dos avisos agendados).

## A aba Finanças

- Vem protegida: para abrir, o Android pede a biometria ou a senha do celular. O app só recebe a resposta, sim ou não, e não precisa de permissão para isso.
- Sair do app ou apagar a tela bloqueia de novo. A exceção é o seletor de arquivos do backup e da importação: enquanto ele está aberto, e por até 2 minutos, a aba continua desbloqueada.
- Fazer um backup e desligar a proteção pedem a confirmação outra vez.
- Com a aba na tela, capturas, gravação de tela e a lista de apps recentes não mostram o conteúdo (`FLAG_SECURE`).

O que isso **não** cobre:

- **É uma proteção da tela, não do arquivo.** Ela não acrescenta cifra aos dados guardados: vale o que está em [Os dados no celular](#os-dados-no-celular).
- Quem sabe a senha do celular, ou tem a digital cadastrada nele, abre a aba.
- Sem bloqueio de tela no celular, a aba fica aberta, e o app avisa.
- Uma foto da tela tirada com outro aparelho.
- A tela Hoje e os avisos ficam fora do bloqueio. Eles dizem quantas contas vencem ou estão atrasadas, nunca nomes nem valores.

## O extrato e a fatura importados

- O app só alcança o arquivo que a pessoa escolhe no seletor do Android. Ele é lido na memória, não é copiado nem enviado.
- O arquivo pode conter qualquer coisa: o leitor limita o tamanho e a quantidade de movimentos e recusa o que não entende.
- **O número da conta não é guardado** nem vai para log. Se aparecer na descrição de um movimento, escrito do mesmo jeito que no cabeçalho do arquivo, é retirado. Para reconhecer repetidos, fica só um código que não permite descobri-lo.
- **Da fatura, o nome e o final do cartão nem são lidos.**
- As descrições do banco são guardadas como vieram, e podem trazer nomes e outros dados de quem pagou ou recebeu.
- O arquivo original continua onde foi salvo, sem cifra. Apague-o depois de importar.

## O backup das finanças

O arquivo sai do celular e pode parar em outras mãos. Por isso, ele é cifrado:

- **AES-256-GCM**, com a chave derivada da senha por PBKDF2-HMAC-SHA256 (600 mil iterações). O sal e o nonce são novos a cada arquivo.
- Qualquer byte alterado, inclusive no cabeçalho, faz o app recusar o arquivo. Nada muda no celular antes de o conteúdo ser aberto, conferido e confirmado pela pessoa.
- A senha não é guardada, não vai para log e não entra no estado que o Android salva das telas. O app exige pelo menos 10 caracteres, mas quem tem o arquivo pode tentar senhas sem limite: **uma senha fraca continua sendo fraca**.
- O nome do arquivo tem a data, e o tamanho dá uma ideia de quantos lançamentos há.
- O app não pede acesso aos arquivos do celular nem ao Drive: só alcança o arquivo que a pessoa escolhe no seletor do Android.

O formato está descrito em `core` (`Backup.kt`).

## A tela de bloqueio

Os avisos mostram títulos de eventos e tarefas e quantas contas estão em aberto. Se o celular estiver com **ocultar conteúdo sensível** ligado para a tela de bloqueio, aparece só "Resumo da manhã" ou "Check-in da noite". Sem essa opção, o Android mostra o texto inteiro: a escolha fica em Configurações › Notificações.

## O que outros apps alcançam

Só a tela principal pode ser aberta de fora, sem receber dados. O alarme dos avisos é interno. As bibliotecas do Google e do AndroidX expõem mais dois componentes, que só o sistema e o Google Play Services podem chamar.

O CI compara as permissões e os componentes expostos de cada APK com uma lista fechada (`scripts/check-apk.sh`). Se uma biblioteca trouxer algo a mais, o CI falha.

| Permissão | Para quê |
|---|---|
| Internet | Ler a agenda e as tarefas do Google |
| Notificações | Mostrar os avisos, se a pessoa ligar |
| Alarme exato | Avisar na hora certa, se a pessoa permitir |
| Iniciar com o celular | Reagendar o aviso depois de reiniciar |

## A cadeia de build

- Actions fixadas por SHA; o Gradle, por checksum.
- Bibliotecas em versões exatas (`gradle/libs.versions.toml`), só dos repositórios do Google e do Maven Central (para os plugins, também o do Gradle), com atualização semanal pelo Dependabot. O CI recusa um PR que traga uma versão com falha grave conhecida.
- O Gradle confere o SHA-256 de cada biblioteca e plugin que baixa (`gradle/verification-metadata.xml`) e recusa o que não está na lista. Isso protege de um arquivo trocado depois; a primeira versão de cada um vale pela confiança nos repositórios. O Android SDK e o emulador do CI ficam de fora.
- O CodeQL analisa os workflows. O código Kotlin ainda não passa por ele, porque a versão usada aqui é mais nova que a suportada; por enquanto, ele tem só o lint do Android e os testes.
- A `main` só muda por PR com o CI verde.
- O CI procura segredos no código (gitleaks). A chave de teste é um segredo do repositório; a de publicação só existirá no ambiente `release`.
- A assinatura é conferida contra o certificado registrado antes de publicar ([versões](release.md)).

## O que fica de fora

- Celular com root, ou desbloqueado na mão de outra pessoa.
- Falhas do Android ou do Google Play Services.
- O que outros apps com acesso às notificações leem delas: quem dá esse acesso é a pessoa, nas configurações do Android.
