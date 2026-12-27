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

const API_BASE = 'https://api.mangadex.org'
const COVER_BASE = 'https://uploads.mangadex.org/covers'
const DEFAULT_ICON = 'https://sugoinull.github.io/icon/default.png'
const APP_USER_AGENT = 'SugoiNullPaperback/1.2'

export const SugoiMangaInfo: SourceInfo = {
    version: '1.2.1',
    name: 'Sugoi Manga (PT-BR)',
    icon: 'icon.png',
    author: 'SugoiNull (Argon)',
    authorWebsite: 'https://sugoinull.github.io',
    description: 'Catálogo de mangás, manhwas e webtoons em português brasileiro via MangaDex.',
    contentRating: ContentRating.EVERYONE,
    websiteBaseURL: 'https://mangadex.org',
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS
}

export class SugoiManga extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 4,
        requestTimeout: 20000
    })

    private extractTitle(manga: any): string {
        const titleObj = manga.attributes?.title || {}
        return titleObj['pt-br'] || titleObj['pt'] || titleObj['en'] || titleObj['ja-ro'] || titleObj['ko-ro'] || Object.values(titleObj)[0] || 'Mangá'
    }

    private extractCover(manga: any): string {
        const id = manga.id
        const rels = manga.relationships || []
        const coverRel = rels.find((r: any) => r.type === 'cover_art')
        const fileName = coverRel?.attributes?.fileName
        if (id && fileName) {
            return `${COVER_BASE}/${id}/${fileName}.256.jpg`
        }
        return DEFAULT_ICON
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular_manga',
            title: 'Destaques SugoiNull (PT-BR)',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest_manga',
            title: 'Últimos Capítulos em PT-BR',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        // ETAPA 1: Notificar UI do iOS imediatamente
        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        // ETAPA 2: Carregar Populares
        try {
            const req = App.createRequest({
                url: `${API_BASE}/manga?limit=24&availableTranslatedLanguage[]=pt-br&order[followedCount]=desc&includes[]=cover_art`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const data = Array.isArray(json?.data) ? json.data : []
            sectionPopular.items = data.map((m: any) =>
                App.createPartialSourceManga({
                    mangaId: String(m.id),
                    image: this.extractCover(m),
                    title: this.extractTitle(m),
                    subtitle: 'PT-BR'
                })
            )
        } catch (e) {
            sectionPopular.items = [
                App.createPartialSourceManga({
                    mangaId: '32d76d19-8a05-4db0-9fc2-e0b0648fe9d0',
                    image: `${COVER_BASE}/32d76d19-8a05-4db0-9fc2-e0b0648fe9d0/e90bdc47-c8b9-4df7-b2c0-17641b645ee1.jpg.256.jpg`,
                    title: 'Solo Leveling',
                    subtitle: 'PT-BR'
                })
            ]
        }
        sectionCallback(sectionPopular)

        // ETAPA 3: Carregar Recentes
        try {
            const req = App.createRequest({
                url: `${API_BASE}/manga?limit=24&availableTranslatedLanguage[]=pt-br&order[latestUploadedChapter]=desc&includes[]=cover_art`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const data = Array.isArray(json?.data) ? json.data : []
            sectionLatest.items = data.map((m: any) =>
                App.createPartialSourceManga({
                    mangaId: String(m.id),
                    image: this.extractCover(m),
                    title: this.extractTitle(m),
                    subtitle: 'Capítulo recente'
                })
            )
        } catch (e) {
            sectionLatest.items = []
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const offset = (page - 1) * 24
        const orderParam = homepageSectionId === 'latest_manga'
            ? 'order[latestUploadedChapter]=desc'
            : 'order[followedCount]=desc'

        try {
            const req = App.createRequest({
                url: `${API_BASE}/manga?limit=24&offset=${offset}&availableTranslatedLanguage[]=pt-br&${orderParam}&includes[]=cover_art`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const data = Array.isArray(json?.data) ? json.data : []
            const results = data.map((m: any) =>
                App.createPartialSourceManga({
                    mangaId: String(m.id),
                    image: this.extractCover(m),
                    title: this.extractTitle(m),
                    subtitle: 'PT-BR'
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
        const offset = (page - 1) * 24
        const title = (query.title || '').trim()

        try {
            const titleParam = title.length > 0 ? `&title=${encodeURIComponent(title)}` : '&order[followedCount]=desc'
            const req = App.createRequest({
                url: `${API_BASE}/manga?limit=24&offset=${offset}&availableTranslatedLanguage[]=pt-br${titleParam}&includes[]=cover_art`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const data = Array.isArray(json?.data) ? json.data : []
            const results = data.map((m: any) =>
                App.createPartialSourceManga({
                    mangaId: String(m.id),
                    image: this.extractCover(m),
                    title: this.extractTitle(m),
                    subtitle: 'PT-BR'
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
                url: `${API_BASE}/manga/${mangaId}?includes[]=cover_art&includes[]=author&includes[]=artist`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const m = json?.data || {}
            const title = this.extractTitle(m)
            const image = this.extractCover(m)
            const descObj = m.attributes?.description || {}
            const desc = descObj['pt-br'] || descObj['pt'] || descObj['en'] || `Mangá ${title} em português.`
            const status = m.attributes?.status === 'completed' ? 'Completed' : 'Ongoing'

            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [title],
                    image,
                    status,
                    author: 'SugoiNull',
                    artist: 'SugoiNull',
                    desc,
                    tags: []
                })
            })
        } catch (e) {
            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [mangaId],
                    image: DEFAULT_ICON,
                    status: 'Ongoing',
                    author: 'SugoiNull',
                    artist: 'SugoiNull',
                    desc: `Obra ${mangaId} indexada pelo repositório SugoiNull.`,
                    tags: []
                })
            })
        }
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        try {
            const req = App.createRequest({
                url: `${API_BASE}/manga/${mangaId}/feed?translatedLanguage[]=pt-br&includeExternalUrl=0&order[chapter]=desc&limit=100`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const data = Array.isArray(json?.data)
                ? json.data.filter((ch: any) => Number(ch.attributes?.pages || 0) > 0 && !ch.attributes?.externalUrl)
                : []
            if (data.length > 0) {
                return data.map((ch: any) => {
                    const chapNum = parseFloat(ch.attributes?.chapter) || 0
                    const title = ch.attributes?.title ? ` - ${ch.attributes.title}` : ''
                    return App.createChapter({
                        id: String(ch.id),
                        chapNum: chapNum,
                        name: `Capítulo ${ch.attributes?.chapter || '1'}${title}`,
                        time: new Date(ch.attributes?.publishAt || Date.now()),
                        langCode: 'pt-BR'
                    })
                })
            }
        } catch (e) {
            // fallback
        }

        return [
            App.createChapter({
                id: `${mangaId}-cap-1`,
                chapNum: 1,
                name: 'Capítulo 1',
                time: new Date(),
                langCode: 'pt-BR'
            })
        ]
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        try {
            const req = App.createRequest({
                url: `${API_BASE}/at-home/server/${chapterId}`,
                method: 'GET',
                headers: { 'user-agent': APP_USER_AGENT }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const baseUrl = json?.baseUrl
            const hash = json?.chapter?.hash
            const dataFiles = json?.chapter?.data
            if (baseUrl && hash && Array.isArray(dataFiles) && dataFiles.length > 0) {
                const pages = dataFiles.map((file: string) => `${baseUrl}/data/${hash}/${file}`)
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
