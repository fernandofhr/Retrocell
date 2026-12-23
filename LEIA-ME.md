# RetroCell

Aplicativo Android (10 ou mais novo) que transforma o celular em um celular antigo nos dias e horários escolhidos.

## Gerar o APK

**Pelo GitHub, sem instalar nada**

1. Cada envio para o repositório gera um APK na aba **Actions**, em **RetroCell-apk**.
2. Para publicar uma versão, mude `versionCode` e `versionName` em `app/build.gradle`, escreva o que mudou em `NOVIDADES.md` e envie para a `main`. A página de Releases é criada sozinha.

**Pelo Android Studio**

Abra esta pasta, espere sincronizar e use **Build > Build APK(s)**.

## Instalar e testar

1. Copie o APK para o celular, abra e autorize a instalação.
2. Abra o RetroCell, escolha horário, dias e aplicativos e toque em **Habilitar RetroCell**.
3. Ligue as duas permissões pedidas: **acesso ao uso** e **sobrepor a outros apps**. Se o Android não deixar, volte ao aplicativo, toque em **Está bloqueado**, depois nos três pontinhos e em "Permitir configurações restritas".

O RetroCell não pede acessibilidade nem leitura de SMS. Essas permissões fazem o Google Play Protect barrar a instalação de APKs baixados pelo navegador.

A assinatura definitiva fica nos segredos do repositório (`ASSINATURA` e `SENHA_ASSINATURA`), nunca no código. Só um APK com ela é publicado. Sem os segredos, o APK sai com uma assinatura de teste, e para trocar entre os dois é preciso desinstalar.

## Onde fica cada coisa

| Arquivo | Função |
|---|---|
| `MainActivity` | Tela de configuração |
| `RetroActivity` | O celular antigo |
| `VisorView`, `TeclaView`, `Icones` | Desenho do visor e das teclas |
| `VigiaService` | Percebe o aplicativo aberto e volta para o celular antigo |
| `Aparelho` | Monta o corpo do celular antigo |
| `Escudo` | Mantém o aparelho numa camada fixa, acima dos outros aplicativos |
| `RaizView` | Percebe as passadas da saída de emergência |
| `Regras` | Listas de aplicativos bloqueados e liberados |
| `Agenda`, `Programa` | Contas de dias e horários |
| `Config`, `Historico` | O que fica salvo no celular |
| `Silencio` | "Não perturbe" durante o período |
| `Saida` | Saída de emergência: 10 passadas, contagem a partir da 7ª |
| `Cobrinha`, `Calculadora`, `Escrita`, `Mensagens` | As funções |

Para bloquear mais uma rede social, acrescente o pacote em `REDES_SOCIAIS`, no arquivo `Regras.java`.

## O que continua funcionando no modo retrô

Chamadas recebidas, despertador, teclado, notificações e o aplicativo de SMS padrão. Configurações, loja de aplicativos e navegadores ficam bloqueados.
