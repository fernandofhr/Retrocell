# RetroCell

Aplicativo Android (10 ou mais novo) que transforma o celular em um celular antigo nos dias e horários escolhidos.

## Gerar o APK

**Pelo GitHub, sem instalar nada**

1. Crie um repositório e envie todo o conteúdo desta pasta, inclusive a pasta oculta `.github`.
2. Abra a aba **Actions** e espere "Gerar APK" terminar.
3. Baixe **RetroCell-apk** no fim da página da execução e extraia o `app-debug.apk`.

**Pelo Android Studio**

Abra esta pasta, espere sincronizar e use **Build > Build APK(s)**.

## Instalar e testar

1. Copie o APK para o celular, abra e autorize a instalação.
2. Abra o RetroCell, escolha horário, dias e aplicativos e toque em **Habilitar RetroCell**.
3. Ligue as duas permissões pedidas: **acesso ao uso** e **sobrepor a outros apps**. Se o Android não deixar, volte ao aplicativo, toque em **Está bloqueado**, depois nos três pontinhos e em "Permitir configurações restritas".

O RetroCell não pede acessibilidade nem leitura de SMS. Essas permissões fazem o Google Play Protect barrar a instalação de APKs baixados pelo navegador.

Os APKs feitos pelo GitHub usam a mesma assinatura de teste, então o novo instala por cima do anterior. Se o Android recusar, desinstale o antigo primeiro.

## Onde fica cada coisa

| Arquivo | Função |
|---|---|
| `MainActivity` | Tela de configuração |
| `RetroActivity` | O celular antigo |
| `VisorView`, `TeclaView`, `Icones` | Desenho do visor e das teclas |
| `VigiaService` | Percebe o aplicativo aberto e volta para o celular antigo |
| `Aparelho` | Monta o corpo do celular antigo |
| `ChamadaRetro` | Tela de chamada por cima da original |
| `Escudo` | Mantém o aparelho numa camada fixa, acima dos outros aplicativos |
| `RaizView` | Percebe as passadas da saída de emergência |
| `Regras` | Listas de aplicativos bloqueados e liberados |
| `Agenda` | Contas de dias e horários |
| `Saida` | Saída de emergência: 10 passadas, contagem a partir da 7ª |
| `Cobrinha`, `TecladoAntigo`, `Mensagens`, `CameraAntiga` | As funções |

Para bloquear mais uma rede social, acrescente o pacote em `REDES_SOCIAIS`, no arquivo `Regras.java`.

## O que continua funcionando no modo retrô

Chamadas recebidas, despertador, teclado, notificações e o aplicativo de SMS padrão. Configurações, loja de aplicativos e navegadores ficam bloqueados.
