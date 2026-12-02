# Atualizações automáticas na app (GitHub Releases)

A app **SplashControll** verifica automaticamente se existe uma versão mais recente sempre que abre (e também manualmente em **Perfil → Procurar atualizações**). Quando existe uma nova versão, o utilizador só precisa de tocar em **Atualizar agora** — a app transfere e abre a atualização automaticamente sem precisar de ir ao browser nem gerir ficheiros APK.

## 1. Configuração inicial (só uma vez)

1. Cria um repositório **público** no GitHub (por exemplo, `teu-utilizador/SplashControll-releases`). Não precisa de conter o código-fonte se não quiseres — pode servir apenas para publicar os *Releases*.
2. No ficheiro `.env` na raiz deste projeto, preenche `GITHUB_UPDATE_REPO` com `utilizador/repositorio`:
   ```properties
   GITHUB_UPDATE_REPO=teu-utilizador/SplashControll-releases
   ```
3. **Importante — assinatura consistente (`keystore.properties`)**:
   - Para o Android permitir atualizar a app **por cima da versão instalada sem perder dados**, todos os APKs publicados têm de ser assinados com a **mesma chave** (`keystore.properties`).
   - Copia `keystore.example.properties` para `keystore.properties` e aponta para o teu ficheiro `.jks` / `.keystore` (ou usa sempre o mesmo APK de *release* assinado no Android Studio em **Build → Generate Signed App Bundle / APK**).
4. Instala esta primeira compilação nos telemóveis. A partir daí, todas as próximas atualizações chegam diretamente dentro da app.

## 2. Como lançar uma nova atualização

Sempre que fizeres alterações e quiseres atualizar todos os telemóveis:

1. Em `app/build.gradle.kts`, sobe o `versionCode` (+1) e o `versionName` (ex.: de `"1.0"` para `"1.1"`):
   ```kotlin
   versionCode = 2
   versionName = "1.1"
   ```
2. Gera o APK assinado de *release* no Android Studio (**Build → Generate Signed App Bundle / APK → APK → release**).
3. No teu repositório GitHub, vai a **Releases → Draft a new release**:
   - **Tag**: escreve a nova versão, por exemplo `v1.1` (tem de corresponder ao `versionName`).
   - **Title / Description**: escreve as novidades desta versão (este texto aparece dentro do aviso na app).
   - **Attach binaries**: arrasta o ficheiro `.apk` gerado.
   - Clica em **Publish release**.

Na próxima vez que alguém abrir o **SplashControll**, aparece automaticamente o aviso **"Nova atualização disponível"** com o botão **"Atualizar agora"**.

> **Nota da primeira atualização:** Na primeira vez que um telemóvel atualiza pela própria app, o Android pede autorização uma única vez (*"Permitir desta fonte"*). A app abre diretamente esse ecrã de definição e continua a instalação mal voltes atrás.
