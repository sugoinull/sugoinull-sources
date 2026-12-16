import {
    Source,
    Chapter,
    ChapterDetails,
    HomeSection,
    HomeSectionType,
    SearchRequest,
    PagedResults,
    SourceInfo,
    ContentRating,
    SourceIntents,
    RequestManager,
    SourceManga
} from '@paperback/types'

const DOMAIN = 'https://nhentai.net'
const API_URL = 'https://nhentai.net/api/v2'
const THUMB_SERVER = 'https://t.nhentai.net'
const IMAGE_SERVER = 'https://i.nhentai.net'
const DEFAULT_ICON = 'https://repo.sugoinull.space/icon/default.png'

export const NHentaiInfo: SourceInfo = {
    version: '1.1.0',
    name: 'nHentai (SugoiNull)',
    icon: 'icon.png',
    author: 'SugoiNull (Argon)',
    authorWebsite: 'https://repo.sugoinull.space',
    description: 'Extensão oficial do catálogo nHentai para Paperback iOS com leitura direta.',
    contentRating: ContentRating.ADULT,
    websiteBaseURL: DOMAIN,
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS
}

export class NHentai extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 4,
        requestTimeout: 20000
    })

    private buildThumbUrl(path: string | undefined): string {
        if (!path) return DEFAULT_ICON
        if (path.startsWith('http')) return path
        const clean = path.replace(/^\/+/, '')
        return `${THUMB_SERVER}/${clean}`
    }

    private buildImageUrl(path: string | undefined): string {
        if (!path) return DEFAULT_ICON
        if (path.startsWith('http')) return path
        const clean = path.replace(/^\/+/, '')
        return `${IMAGE_SERVER}/${clean}`
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular_hentai',
            title: 'Populares no nHentai',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest_hentai',
            title: 'Recém Adicionados',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        // ETAPA 1: Notificar a interface do app imediatamente para exibir os cabeçalhos
        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        // ETAPA 2: Carregar Populares
        try {
            const req = App.createRequest({
                url: `${API_URL}/galleries?page=1`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const results = Array.isArray(json?.result) ? json.result : []
            sectionPopular.items = results.slice(0, 24).map((g: any) =>
                App.createPartialSourceManga({
                    mangaId: String(g.id),
                    image: this.buildThumbUrl(g.thumbnail),
                    title: g.english_title || g.japanese_title || `Galeria #${g.id}`,
                    subtitle: `${g.num_pages || '?'} Páginas`
                })
            )
        } catch (e) {
            sectionPopular.items = [
                App.createPartialSourceManga({
                    mangaId: '696569',
                    image: `${THUMB_SERVER}/galleries/4323745/thumb.webp`,
                    title: 'Hanako [Tradução]',
                    subtitle: '5 Páginas'
                })
            ]
        }
        sectionCallback(sectionPopular)

        // ETAPA 3: Carregar Recentes
        try {
            const req = App.createRequest({
                url: `${API_URL}/galleries?page=2`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const results = Array.isArray(json?.result) ? json.result : []
            sectionLatest.items = results.slice(0, 24).map((g: any) =>
                App.createPartialSourceManga({
                    mangaId: String(g.id),
                    image: this.buildThumbUrl(g.thumbnail),
                    title: g.english_title || g.japanese_title || `Galeria #${g.id}`,
                    subtitle: `${g.num_pages || '?'} Páginas`
                })
            )
        } catch (e) {
            sectionLatest.items = []
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        try {
            const req = App.createRequest({
                url: `${API_URL}/galleries?page=${page}`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const raw = Array.isArray(json?.result) ? json.result : []
            const results = raw.map((g: any) =>
                App.createPartialSourceManga({
                    mangaId: String(g.id),
                    image: this.buildThumbUrl(g.thumbnail),
                    title: g.english_title || g.japanese_title || `Galeria #${g.id}`,
                    subtitle: `${g.num_pages || '?'} Páginas`
                })
            )
            return App.createPagedResults({
                results,
                metadata: results.length >= 10 ? { page: page + 1 } : undefined
            })
        } catch (e) {
            return App.createPagedResults({ results: [] })
        }
    }

    async getSearchResults(query: SearchRequest, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const title = (query.title || '').trim()
        try {
            const url = title.length > 0
                ? `${API_URL}/search?query=${encodeURIComponent(title)}&page=${page}`
                : `${API_URL}/galleries?page=${page}`

            const req = App.createRequest({
                url,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const raw = Array.isArray(json?.result) ? json.result : []
            const results = raw.map((g: any) =>
                App.createPartialSourceManga({
                    mangaId: String(g.id),
                    image: this.buildThumbUrl(g.thumbnail),
                    title: g.english_title || g.japanese_title || `Galeria #${g.id}`,
                    subtitle: `${g.num_pages || '?'} Páginas`
                })
            )
            return App.createPagedResults({
                results,
                metadata: results.length >= 10 ? { page: page + 1 } : undefined
            })
        } catch (e) {
            return App.createPagedResults({ results: [] })
        }
    }

    async getMangaDetails(mangaId: string): Promise<SourceManga> {
        try {
            const req = App.createRequest({
                url: `${API_URL}/galleries/${mangaId}`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const title = json.title?.pretty || json.title?.english || json.title?.japanese || `Galeria #${mangaId}`
            const thumbPath = json.thumbnail?.path || (json.pages && json.pages[0]?.thumbnail)
            const image = this.buildThumbUrl(thumbPath)

            const tagList = Array.isArray(json.tags) ? json.tags.map((t: any) => t.name).join(', ') : ''
            const desc = `Galeria #${mangaId}\nPáginas: ${json.num_pages || '?'}\nFavoritos: ${json.num_favorites || 0}\nTags: ${tagList}`

            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [title],
                    image,
                    status: 'Completed',
                    author: 'nHentai',
                    artist: 'nHentai',
                    desc,
                    tags: []
                })
            })
        } catch (e) {
            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [`nHentai #${mangaId}`],
                    image: DEFAULT_ICON,
                    status: 'Completed',
                    author: 'nHentai',
                    artist: 'nHentai',
                    desc: `Galeria #${mangaId} indexada do catálogo nHentai.`,
                    tags: []
                })
            })
        }
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        return [
            App.createChapter({
                id: `${mangaId}-full`,
                chapNum: 1,
                name: 'Galeria Completa',
                time: new Date(),
                langCode: 'all'
            })
        ]
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        try {
            const req = App.createRequest({
                url: `${API_URL}/galleries/${mangaId}`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const pagesArray = Array.isArray(json?.pages) ? json.pages : []
            if (pagesArray.length > 0) {
                const pages = pagesArray.map((p: any) => this.buildImageUrl(p.path))
                return App.createChapterDetails({
                    id: chapterId,
                    mangaId,
                    pages
                })
            }
        } catch (e) {
            // fallback
        }

        return App.createChapterDetails({
            id: chapterId,
            mangaId,
            pages: [DEFAULT_ICON]
        })
    }
}
