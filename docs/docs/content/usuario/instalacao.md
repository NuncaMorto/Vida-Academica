# Instalação e Atualizações

O **Vida Acadêmica** funciona em smartphones e tablets **Android 8.0 (API 26) ou superior**, sem depender de loja de aplicativos para o canal Beta. Todos os pacotes instaláveis são publicados na página oficial de downloads e nos lançamentos do GitHub.

- **Página de Downloads:** [nuncamorto.github.io/Vida-Academica](https://nuncamorto.github.io/Vida-Academica/)
- **Releases no GitHub:** [github.com/NuncaMorto/Vida-Academica/releases](https://github.com/NuncaMorto/Vida-Academica/releases)

> [!NOTE]
> **Canais de lançamento:** Durante a fase de testes contínuos (branch `develop`), as compilações Android saem como **Pre-release** (`-debug.apk`). As versões estáveis (branch `main`) geram o APK de produção assinado sem o sufixo `-debug`.

---

## 1. Instalação Direta no Android (APK)

1. Acesse a [página oficial de downloads](https://nuncamorto.github.io/Vida-Academica/) (ou a aba [Releases](https://github.com/NuncaMorto/Vida-Academica/releases)) pelo navegador do celular.
2. Toque em **Baixar APK Android** para obter a compilação mais recente.
3. Ao concluir o download, toque no arquivo `.apk` na barra de notificações ou no aplicativo **Arquivos / Downloads** do aparelho.
4. Se o Android exibir o aviso *"Por segurança, seu smartphone não tem permissão para instalar apps desconhecidos desta fonte"*:
   - Toque em **Configurações**.
   - Ative a opção **"Permitir desta fonte"** (ou **"Instalar apps desconhecidos"**) para o navegador ou gerenciador de arquivos utilizado.
   - Volte para a tela anterior.
5. Toque em **Instalar** e aguarde a conclusão.
6. Toque em **Abrir** para iniciar a configuração descrita em [Primeiros Passos](primeiros-passos.md).

> [!TIP]
> Após instalar o aplicativo, você pode desativar novamente a permissão de *"Instalar apps desconhecidos"* para o navegador caso queira usar apenas o atualizador interno do próprio Vida Acadêmica nas próximas versões.

---

## 2. Verificação de Integridade (SHA-256)

Cada lançamento publicado no GitHub acompanha o arquivo `SHA256SUMS.txt` (e arquivos `.sha256` individuais). Na [página de downloads](https://nuncamorto.github.io/Vida-Academica/), você também pode expandir **Verificar integridade SHA-256** para visualizar e copiar o resumo esperado antes de instalar.

Caso queira conferir o arquivo baixado no computador antes de transferi-lo para o celular:

### Windows (PowerShell)

```powershell
Set-Location $env:USERPROFILE\Downloads
Get-FileHash .\Vida-Academica-*.apk -Algorithm SHA256
Get-Content .\SHA256SUMS.txt
```

### Linux (Bash)

```bash
cd ~/Downloads
sha256sum -c SHA256SUMS.txt --ignore-missing
```

### macOS (Terminal)

```bash
cd ~/Downloads
shasum -a 256 Vida-Academica-*.apk
cat SHA256SUMS.txt
```

Compare o hash exibido pelo comando com a linha correspondente ao arquivo `.apk` em `SHA256SUMS.txt`. Os caracteres hexadecimais devem ser idênticos.

---

## 3. Atualizador Automático Interno (In-App)

Depois de instalado, o **Vida Acadêmica** verifica periodicamente se há novas versões publicadas no GitHub Releases (e também permite verificação manual em **Perfil → Configurações → Atualizações**):

- O download do novo APK e a conferência de integridade **SHA-256** ocorrem em segundo plano, sem travar a interface.
- Ao término da verificação, o aplicativo abre o instalador nativo do Android para aplicar a atualização.
- **Seus dados são preservados:** o atualizador utiliza cache temporário isolado e não apaga nem sobrescreve seu banco local, faltas, notas, anotações ou configurações.

> [!IMPORTANT]
> Se você ainda não concedeu a permissão *"Instalar apps desconhecidos"* ao **Vida Acadêmica**, o próprio atualizador solicitará essa autorização na primeira atualização interna para abrir o instalador do sistema.

---

## 4. Instalação via Cabo USB (ADB)

Para usuários avançados ou desenvolvedores que preferem instalar pelo computador usando o **Android Debug Bridge (`adb`)**:

1. No celular Android, ative o **Modo Desenvolvedor** (*Configurações → Sobre o telefone → toque 7 vezes em Número da versão*).
2. Em *Configurações → Opções do desenvolvedor*, ative a **Depuração USB**.
3. Conecte o aparelho ao computador via cabo USB e aceite a autorização RSA exibida na tela do smartphone.
4. Confirme a detecção do dispositivo e execute a instalação preservando os dados existentes com a flag `-r`:

```powershell
adb devices
adb install -r "$env:USERPROFILE\Downloads\Vida-Academica-<versao>.apk"
```

Ou no Linux/macOS:

```bash
adb devices
adb install -r ~/Downloads/Vida-Academica-<versao>.apk
```

> [!WARNING]
> Nunca use o comando de desinstalação antes de atualizar sem antes exportar um backup em `.ufopbackup`. A flag `-r` do `adb install` e a instalação normal por cima do APK existente mantêm seus dados intactos. Para saber como fazer backup portátil, consulte [Privacidade, Segurança e Backup](privacidade-e-backup.md).

---

## 5. Status do Aplicativo para iOS (iPhone e iPad)

O cliente nativo para **iOS 17+** em **Swift / SwiftUI** (pasta `ios-app/` do repositório) é mantido ativamente em paridade funcional com o Android — incluindo as 5 abas, o motor compartilhado em Rust, widgets WidgetKit, mapa 2D offline e leitores de PDF.

- **Distribuição oficial:** a publicação na **App Store** e eventuais pacotes `.ipa` assinados estão planejados para o marco de lançamento estável **`v1.0.0`**.
- **Acompanhamento:** quando os pacotes iOS estiverem disponíveis, o botão **iOS (.ipa)** será habilitado automaticamente na [página oficial de downloads](https://nuncamorto.github.io/Vida-Academica/) e listado nos [Releases do GitHub](https://github.com/NuncaMorto/Vida-Academica/releases).
- **Compilação própria (macOS + Xcode):** desenvolvedores com macOS podem consultar as instruções em [Clientes Android e iOS](../dev/android-e-ios.md).
