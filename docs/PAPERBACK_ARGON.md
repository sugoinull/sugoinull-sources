# Guia de Engenharia e Operação: Paperback iOS (SugoiNull / Argon)

Documento técnico do repositório de extensões para o aplicativo **Paperback** (leitor de mangás e quadrinhos para iOS / iPadOS).

---

## 📌 Visão Geral & Arquitetura

O ecossistema **SugoiNull** mantém seu próprio repositório e cadeia de extensões para o **Paperback iOS**, operado e mantido de maneira autônoma com engenharia reversa empírica e **IA Argon**.

Diferente do ecossistema Android (Aniyomi / Mihon), que consome arquivos APK compilados com Gradle e Kotlin, o **Paperback iOS** executa extensões em JavaScript sandboxed compiladas a partir de TypeScript com o **Paperback Toolchain** (`@paperback/toolchain` e `@paperback/types`).

---

## 📂 Estrutura de Diretórios

Localizado dentro de [`/mnt/HDKross/SugoiNull`](file:///mnt/HDKross/SugoiNull):

```text
SugoiNull/
├── paperback-extensions/          # Workspace TypeScript e código-fonte das extensões
│   ├── package.json               # Dependências (@paperback/toolchain, @paperback/types)
│   ├── tsconfig.json              # Configuração do TypeScript compiler
│   ├── deploy.sh                  # Script de build, empacotamento dual e deploy
│   ├── src/                       # Fontes individuais das extensões
│   │   ├── SugoiManga/            # Fonte modelo SugoiNull (Mangás / PT-BR)
│   │   │   ├── pbconfig.ts        # Metadados, capacidades (intents), badges e autor
│   │   │   ├── main.ts            # Implementação da classe ExtensionImpl
│   │   │   └── static/icon.png    # Ícone da extensão
│   │   ├── AnimeFire/             # Fonte Anime Fire (Streaming / Episódios)
│   │   └── NHentai/               # Fonte nHentai (Acervo / API)
│   └── bundles/                   # Saída da compilação gerada pelo toolchain
├── sugoinull-repo/paperback/      # Repositório estático publicado localmente
│   ├── versioning.json            # Índice mestre consumido pelo Paperback iOS
│   ├── index.html                 # Portal web com botão "Add Repository to Paperback"
│   └── <ExtensionId>/             # Bundles (index.js, source.js, info.json, icon.png)
└── docs/
    └── PAPERBACK_ARGON.md         # Esta documentação técnica
```

---

## 🌐 Endpoints de Acesso do Repositório (iOS)

Para adicionar o repositório no aplicativo **Paperback** no iPhone ou iPad:

* **URL do Repositório (Endpoint Oficial):**
  ```text
  https://repo.sugoinull.space/paperback
  ```
* **Arquivo de Versionamento (Manifest):**
  ```text
  https://repo.sugoinull.space/paperback/versioning.json
  ```
* **Deep Link Direto (abrir no Safari do iOS):**
  ```text
  paperback://addRepo?displayName=SugoiNull%20iOS&url=https%3A%2F%2Frepo.sugoinull.space%2Fpaperback
  ```
* **Endpoint de Rede Local / Teste:**
  ```text
  http://127.0.0.1:9099/paperback/versioning.json
  ```

---

## 🛠️ Ciclo de Desenvolvimento e Manutenção (Argon)

### 1. Criar ou Atualizar uma Extensão (Paperback 0.8)

Cada extensão dentro de `src/<NomeDaExtensao>/` é composta por:

1. **`<NomeDaExtensao>.ts`**:
   Define `SourceInfo` e a classe principal herdando de `Source`:
   - `getHomePageSections(sectionCallback)`: alimenta a tela inicial do Paperback com carrosséis e seções de destaque.
   - `getViewMoreItems(homepageSectionId, metadata)`: paginação ao clicar em "Ver mais".
   - `getSearchResults(query, metadata)`: busca por título ou filtros.
   - `getMangaDetails(mangaId)`: detalhes completos da obra, autores, status, sinopse.
   - `getChapters(mangaId)`: lista de capítulos / episódios disponíveis.
   - `getChapterDetails(mangaId, chapterId)`: páginas para o leitor integrado.
2. **`includes/icon.png`**:
   Ícone oficial da fonte exibido no aplicativo.

### 2. Compilar e Gerar os Bundles

No diretório `paperback-extensions/`:

```bash
cd /mnt/HDKross/SugoiNull/paperback-extensions
npm run bundle
```

O comando transcreve os arquivos TypeScript, gera os arquivos `index.js`, minifica os metadados em `info.json`, monta `versioning.json` e gera a landing page interativa `index.html`.

### 3. Deploy e Publicação

Para compilar, assegurar compatibilidade dual (Paperback 0.8 / 0.9) e sincronizar para o servidor em produção (`/opt/sugoinull-repo/paperback`):

```bash
./deploy.sh
```

O script:
- Compila via `npx paperback-cli bundle`
- Duplica `index.js` para `source.js` e distribui `icon.png` para garantir retrocompatibilidade com versões legadas do Paperback
- Sincroniza via `rsync` para `/opt/sugoinull-repo/paperback` e repositórios locais
- Testa a resposta HTTP 200 via `curl` na porta 9099.

---

## 📊 Monitoramento no Dashboard (Porta 9090)

O status do repositório Paperback e seus serviços associados são monitorados continuamente no **Painel de Serviços**:

| ID no Dashboard | Nome Exibido | Tipo | Porta / URL | Perfil / Descrição |
| :--- | :--- | :---: | :--- | :--- |
| `sugoinull-repo` | `sugoinull-repo` | `systemd` | `9099` | Servidor estático e roteador inteligente Python (`server.py`) |
| `sugoinull-space` | `sugoinull.space (Android)` | `http` | `9099` (`/index.min.json`) | Catálogo de APKs para Aniyomi / Mihon / Tachiyomi |
| `sugoinull-paperback` | `sugoinull-paperback (iOS)` | `http` | `9099` (`/paperback/versioning.json`) | Catálogo e versionamento para Paperback v0.8+ |

---

## 🔬 Lições de Engenharia & Resolução de Problemas (Argon IA)

### 1. Padrão de Callback em Dois Estágios (`getHomePageSections`)
No Paperback 0.8, o método `getHomePageSections(sectionCallback)` requer um fluxo em duas etapas para garantir que o iOS instancie as coleções visuais corretamente:
```typescript
// 1. Instanciar o esqueleto da seção e notificar a UI imediatamente
const section = App.createHomeSection({
    id: 'popular',
    title: 'Destaques Populares',
    containsMoreItems: true,
    type: HomeSectionType.singleRowNormal
});
sectionCallback(section);

// 2. Realizar a requisição de rede, popular os itens e chamar o callback novamente
section.items = await fetchItems();
sectionCallback(section);
```

### 2. Validação Estrita de Imagens no iOS
O leitor do Paperback e as coleções UIKit/SwiftUI descartam ou colapsam cards cujas imagens de capa retornam HTTP 404. Todas as extensões utilizam:
- Pôsteres de CDNs reais em alta resolução (TMDB, MangaDex, nHentai).
- Fallback garantido para `https://repo.sugoinull.space/icon/default.png` (HTTP 200 OK).

### 3. Roteador Inteligente (`server.py`)
No `/opt/sugoinull-repo/server.py`, um handler customizado intercepta requisições do Safari/iOS que venham com colchetes de markdown codificados (`%5D(`), reescreve automaticamente para o path correto (como `source.js` ou `versioning.json`) e garante respostas com headers CORS e erros em JSON.
