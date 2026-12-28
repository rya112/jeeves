# Instalar e começar a usar

Este guia é para quem nunca instalou um app fora da Play Store. O Jeeves ainda não está em loja nenhuma: ele vem como um arquivo APK, baixado da página de versões do projeto no GitHub. Leva uns cinco minutos.

Precisa de um celular Android 8 ou mais novo.

## 1. Baixar o APK

1. No celular, abra a página de versões: <https://github.com/rya112/jeeves/releases>.
2. Na versão mais nova (a primeira da lista), toque em **Assets** para abrir a lista de arquivos.
3. Toque no arquivo `jeeves-X.Y.Z.apk` (o X.Y.Z é o número da versão). O navegador baixa o arquivo.

O navegador pode avisar que "este tipo de arquivo pode ser perigoso". O aviso aparece para qualquer APK. Toque em **Baixar mesmo assim**.

Quer ter certeza de que o arquivo é o publicado, sem alteração? A conferência do checksum e do certificado está em [versões publicadas](release.md#conferir-o-apk). Ela é feita num computador e é opcional, mas recomendada.

## 2. Permitir a instalação

Por segurança, o Android só instala apps de fora da loja com a sua permissão, dada para o app que abre o arquivo (o navegador ou o gerenciador de arquivos).

1. Abra o APK baixado: toque na notificação do download ou procure em **Arquivos › Downloads**.
2. O Android avisa que o app não tem permissão para instalar apps. Toque em **Configurações**.
3. Ligue **Permitir desta fonte** e volte.
4. Toque em **Instalar**.

Os nomes mudam um pouco de uma marca para outra. Em celulares Xiaomi, Redmi e POCO, o caminho é **Configurações › Privacidade › Instalar apps desconhecidos** (ou **Proteção › Fontes desconhecidas**).

O Play Protect, do Google, pode dizer que não conhece o app. Isso acontece com todo app que não está na Play Store. Toque em **Mais detalhes › Instalar mesmo assim**. Depois de instalar, você pode desligar a permissão do passo 3 de novo.

## 3. Primeiro uso

O app abre na tela **Hoje**. Toque em **Vincular Google**, escolha a conta e deixe marcadas a agenda e as tarefas. O APK precisa estar cadastrado no Google Cloud ([conta Google](google-account.md#configurar-o-google-cloud-uma-vez)).

Em **Ajustes**, dá para ligar o resumo da manhã e o check-in da noite.

A aba **[Finanças](finances.md)** funciona sem o Google e sem configurar nada.

Do Google, o app só lê. Para criar, mudar ou concluir compromissos e tarefas, use os apps do Google.

## Atualizar

O app não procura versões novas sozinho. O número da versão, no fim de **Ajustes**, é um link para a página de versões. Quando houver uma nova, baixe o APK e instale por cima do que você tem, como no passo 2. A configuração e os dados de Finanças continuam lá.

## Desinstalar

**Desinstalar apaga os dados de Finanças**, que só existem no celular. Se você usa a aba, faça antes um [backup](finances.md#backup) e guarde o arquivo e a senha fora do celular. A agenda e as tarefas continuam no Google.

1. Em **Ajustes › Conta Google**, toque em **Desvincular**, para tirar o acesso do app na sua conta Google.
2. Desinstale como qualquer app.

## Problemas

- **"App não instalado" ao atualizar:** o APK novo foi assinado por outra chave (por exemplo, você tinha um APK de teste). Veja [quem usava o APK de teste](release.md#quem-usava-o-apk-de-teste).
- **Os avisos não chegam ou chegam atrasados:** veja os limites em [avisos](reminders.md). Em Xiaomi, Redmi e POCO, deixe o app sem restrição de bateria.
- **Outra dúvida ou um erro:** abra uma [issue](https://github.com/rya112/jeeves/issues) ou escreva para contato@ricardoakatsuka.com.br. Não mande dados pessoais.
