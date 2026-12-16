# Projeto SugoiNull — Extensões Aniyomi, Mihon & Paperback (iOS)

Fork independente e repositório próprio de extensões para **Aniyomi**, **Mihon**, **Tachiyomi** (Android) e **Paperback** (iOS), mantido de forma privada e autônoma.

---

## 📌 Visão Geral & Diretrizes do Fork

Este projeto **não depende e não consome repositórios externos** comunitários (como `aniyomiorg`, `keiyoushi` ou outros forks). Todas as extensões são mantidas, diagnosticadas e atualizadas diretamente a partir do código-fonte local e da análise empírica dos sites alvos (com suporte de IA Argon).

### Regras de Ouro
1. **Nunca buscar atualizações em repositórios de terceiros**: todo o ciclo de vida e engenharia reversa ocorrem internamente.
2. **Preservação de Código**: as árvores de código recuperadas (`recovered/`) são permanentes e mantidas no repositório como baseline histórico e de segurança.
3. **Assinatura Padronizada**: todos os APKs de produção são assinados com a keystore oficial `sugoinull`.
4. **Sem Processos Órfãos**: builds e tarefas auxiliares no servidor não mantêm daemons persistentes (como Gradle Daemons zumbis).

---

## 📂 Estrutura do Projeto

A raiz do projeto localiza-se em [`/mnt/HDKross/SugoiNull`](file:///mnt/HDKross/SugoiNull):

```text
SugoiNull/
├── aniyome.md                   # Documentação técnica central e guia operacional
├── README.md                    # Este documento consolidado
├── aniyome/                     # Chaves de assinatura e ambiente release
│   ├── signingkey.jks           # Keystore ativa (alias: sugoinull)
│   └── .release-signing.env     # Variáveis de ambiente para assinatura (segredo)
├── aniyomi-extensions/          # Código-fonte Kotlin/Gradle do fork Android (Aniyomi/Mihon)
│   ├── src/                     # Árvore ativa de extensões (Anime & Manga)
│   └── recovered/               # Cópia preservada dos códigos recuperados
├── paperback-extensions/        # Código-fonte TypeScript/Toolchain para iOS (Paperback)
│   ├── src/                     # Extensões ativas (SugoiManga, AnimeFire, NHentai)
│   ├── deploy.sh                # Script de compilação dual e deploy para produção
│   └── bundles/                 # Artefatos compilados (index.js, source.js, info.json)
├── recovered/                   # Diretório de salvaguarda dos fontes recuperados
├── sugoinull-repo/              # Repositório de distribuição estático (porta 9099)
│   ├── apk/                     # APKs assinados e compilados (Android)
│   ├── index.json               # Metadados completos do catálogo Android
│   ├── index.min.json           # Índice consumido pelo Aniyomi/Mihon
│   ├── repo.json                # Metadados do repositório e fingerprint SHA-256
│   └── paperback/               # Repositório consumido pelo Paperback (iOS)
│       ├── versioning.json      # Catálogo e versionamento para o app iOS
│       └── index.html           # Landing page do repositório com deep links
├── sugoinull-github-io/         # Espelho público hospedado no GitHub Pages
└── docs/                        # Relatórios de auditoria e análises técnicas (Argon)
    └── PAPERBACK_ARGON.md       # Guia completo da arquitetura Paperback iOS
```

---

## 🌐 URLs Públicas do Repositório

### 📱 Android (Aniyomi, Mihon ou compatíveis)

* **Endpoint Principal (Cloudflare / Nginx VPS):**
  ```text
  https://repo.sugoinull.space/index.min.json
  ```
* **Endpoint Espelho (GitHub Pages):**
  ```text
  https://sugoinull.github.io/index.min.json
  ```
* **Fingerprint SHA-256 do Certificado:**
  ```text
  fcc1deddc40bb5bb19ccb6983d167a2e37c4e3790361286d0464d3c5ce475cd7
  ```

### 🍏 iOS (Paperback v0.8 & v0.9)

* **URL do Repositório:**
  ```text
  https://repo.sugoinull.space/paperback
  ```
* **Manifest do Repositório (Versioning):**
  ```text
  https://repo.sugoinull.space/paperback/versioning.json
  ```
* **Adicionar no Paperback via Deep Link (Safari iOS):**
  ```text
  paperback://addRepo?displayName=SugoiNull%20iOS&url=https%3A%2F%2Frepo.sugoinull.space%2Fpaperback
  ```
* **Landing Page e Visualizador Interativo:**
  ```text
  https://repo.sugoinull.space/paperback/index.html
  ```

---

## 📦 Catálogo de Extensões Mantidas

### 🎬 Extensões de Anime (Aniyomi)

| Extensão | Idioma | Versão | Pacote | Status / Endpoint Ativo |
| :--- | :---: | :---: | :--- | :--- |
| **Anime Fire** | `pt-BR` | `14.10` | `eu.kanade.tachiyomi.animeextension.pt.animefire` | Operacional (`animefire.one` / `api.animefire.one` HLS) |
| **Aniture PT** | `pt-BR` | `14.6` | `eu.kanade.tachiyomi.animeextension.pt.aniturept` | Operacional (`aniture-pt.com.br`) |
| **AnimesDrive** | `pt-BR` | `14.5` | `eu.kanade.tachiyomi.animeextension.pt.animesdrive` | Operacional (`animesdrive.cloud` / `animeq-player`) |
| **Otakulogia** | `pt-BR` | `14.3` | `eu.kanade.tachiyomi.animeextension.pt.otakulogia` | Operacional (`otakulogia.com` / GraphQL) |
| **HStream** | `all` | `14.3` | `eu.kanade.tachiyomi.animeextension.all.hstream` | Operacional (`hstream.moe` / `/player/api` + XSRF) |

### 📖 Extensões de Manga / Quadrinhos (Mihon / Tachiyomi)

| Extensão | Idioma | Versão | Pacote | Status / Provedor |
| :--- | :---: | :---: | :--- | :--- |
| **E-Hentai** | `all` | `1.4.27` | `eu.kanade.tachiyomi.extension.all.ehentai` | Operacional (`e-hentai.org`) |
| **Hitomi** | `all` | `1.4.42` | `eu.kanade.tachiyomi.extension.all.hitomi` | Operacional (`hitomi.la / gg.js`) |
| **nHentai** | `all` | `1.4.6` | `eu.kanade.tachiyomi.extension.all.nhentaiupdated` | Operacional (`nhentai.net`) |
| **Pururin** | `all` | `1.4.11` | `eu.kanade.tachiyomi.extension.all.pururin` | Operacional (`pururin.me`) |
| **Hentai20** | `en` | `1.4.40` | `eu.kanade.tachiyomi.extension.en.hentai20` | Operacional (`hentai20.io`) |
| **Hentai2Read** | `en` | `1.4.19` | `eu.kanade.tachiyomi.extension.en.hentai2read` | Operacional (`hentai2read.com`) |
| **nHentai EN** | `en` | `1.4.2` | `eu.kanade.tachiyomi.extension.en.nhentaiupdateden` | Operacional (`nhentai.net / language:english`) |

### 🍏 Extensões para iOS (Paperback v0.8 / v0.9)

| Extensão | Idioma | Versão | Identificador | Capacidades | Status / Provedor |
| :--- | :---: | :---: | :--- | :--- | :--- |
| **Sugoi Manga** | `pt-BR` | `1.2.0` | `SugoiManga` | Destaques, Recentes, Busca, Leitor | Operacional (MangaDex API PT-BR) |
| **Anime Fire** | `pt-BR` | `1.1.0` | `AnimeFire` | Destaques, Lançamentos, Busca, Detalhes | Operacional (`api.animefire.one`) |
| **nHentai** | `all` | `1.1.0` | `NHentai` | Populares, Recentes, Busca, Leitor Direto | Operacional (`nhentai.net/api/v2`) |

---

## 🛠️ Procedimento de Build & Publicação

### 1. Build da Extensão com Assinatura Oficial

```bash
cd /mnt/HDKross/SugoiNull/aniyomi-extensions

# Carregar toolchain Android (JDK 21 + SDK) e credenciais de assinatura
source /mnt/servidor/android/env.sh
ln -sfn ../aniyome/signingkey.jks ./signingkey.jks
source /mnt/HDKross/SugoiNull/aniyome/.release-signing.env
export ALIAS='sugoinull'

# Compilar release da extensão desejada (exemplo: AnimeFire)
./gradlew :src:pt:animefire:assembleRelease --no-daemon
```
> **Nota**: Utilize sempre `--no-daemon` para evitar deixar processos Gradle zumbis no servidor.

### 2. Atualizar o Repositório Local

1. Copiar o APK gerado em `aniyomi-extensions/src/.../build/outputs/apk/release/` para `sugoinull-repo/apk/` e `sugoinull-github-io/apk/`.
2. Atualizar o arquivo `index.json` com os novos valores de `version`, `versionCode`, e nome do arquivo `.apk`.
3. Minificar o JSON para consumo rápido:
   ```bash
   jq -c . /mnt/HDKross/SugoiNull/sugoinull-repo/index.json > /mnt/HDKross/SugoiNull/sugoinull-repo/index.min.json
   cp /mnt/HDKross/SugoiNull/sugoinull-repo/index.json /mnt/HDKross/SugoiNull/sugoinull-repo/index.min.json /mnt/HDKross/SugoiNull/sugoinull-github-io/
   ```

### 3. Deploy no Servidor de Produção (Opcional / Quando Ativo)

```bash
rsync -av --delete /mnt/HDKross/SugoiNull/sugoinull-repo/ /opt/sugoinull-repo/
sudo systemctl restart sugoinull-repo
```

---

### 🍏 4. Compilação e Deploy das Extensões Paperback (iOS)

```bash
cd /mnt/HDKross/SugoiNull/paperback-extensions

# Compilação e atualização do repositório estático local
./deploy.sh
```

O script `deploy.sh` compila os fontes TypeScript com o `paperback-cli`, assegura a retrocompatibilidade dual (0.8 / 0.9 com `source.js`, `index.js`, `info.json` e ícones) e sincroniza com `sugoinull-repo/paperback` e `sugoinull-github-io/paperback` (e `/opt/sugoinull-repo/paperback` quando disponível).

---

## 📚 Documentação Adicional

* [GIT_GITHUB.md](file:///mnt/HDKross/SugoiNull/docs/GIT_GITHUB.md): Guia de multi-conta GitHub (`sugoinull` vs `nullkalahar`), checklist anti-erro para `commit`/`push` e Secrets do GitHub Actions.
* [aniyome.md](file:///mnt/HDKross/SugoiNull/aniyome.md): Guia operacional central para Android (Aniyomi / Mihon).
* [PAPERBACK_ARGON.md](file:///mnt/HDKross/SugoiNull/docs/PAPERBACK_ARGON.md): Guia de engenharia, arquitetura e manutenção para Paperback iOS com Argon IA.
