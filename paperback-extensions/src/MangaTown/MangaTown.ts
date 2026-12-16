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
    SourceManga,
    Request,
    Response
} from '@paperback/types'

const DOMAIN = 'https://www.mangatown.com'
const DEFAULT_ICON = 'https://sugoinull.github.io/icon/default.png'
const USER_AGENT = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36'

export const MangaTownInfo: SourceInfo = {
    version: '1.0.0',
    name: 'MangaTown (SugoiNull)',
    icon: 'icon.png',
    author: 'SugoiNull',
    authorWebsite: 'https://sugoinull.github.io',
    description: 'Catálogo MangaTown com busca direta e carregamento em lotes controlados (SugoiNull).',
    contentRating: ContentRating.MATURE,
    websiteBaseURL: DOMAIN,
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS
}

export class MangaTown extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 3,
        requestTimeout: 20000,
        interceptor: {
            interceptRequest: async (request: Request): Promise<Request> => {
                request.headers = {
                    ...(request.headers ?? {}),
                    'user-agent': USER_AGENT,
                    referer: request.headers?.referer || `${DOMAIN}/`
                }
                return request
            },
            interceptResponse: async (response: Response): Promise<Response> => {
                return response
            }
        }
    })

    private normalizeUrl(raw: string | undefined): string {
        if (!raw) return DEFAULT_ICON
        const cleaned = raw.trim()
        if (cleaned.startsWith('http://')) return cleaned.replace(/^http:\/\//i, 'https://')
        if (cleaned.startsWith('https://')) return cleaned
        if (cleaned.startsWith('//')) return `https:${cleaned}`
        if (cleaned.startsWith('/')) return `${DOMAIN}${cleaned}`
        return `${DOMAIN}/${cleaned}`
    }

    private extractMangaId(href: string | undefined): string {
        if (!href) return ''
        const m = href.match(/\/manga\/([^/?#]+)/i)
        return m ? m[1] : href.replace(/^\/+|\/+$/g, '')
    }

    private parseListing($: any): any[] {
        const items: any[] = []
        const seen = new Set<string>()
        $('ul.manga_pic_list li').each((_: number, el: any) => {
            const node = $(el)
            const link = node.find('p.title a, a.manga_cover').first()
            const mangaId = this.extractMangaId(link.attr('href'))
            if (!mangaId || seen.has(mangaId)) return
            seen.add(mangaId)

            const title = (link.attr('title') || link.text() || mangaId).trim()
            const img = node.find('img').first().attr('src')
            items.push(App.createPartialSourceManga({
                mangaId,
                image: this.normalizeUrl(img),
                title
            }))
        })
        return items
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular',
            title: 'Populares no MangaTown',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest',
            title: 'Últimos Lançamentos',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/hot/`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionPopular.items = this.parseListing($).slice(0, 24)
        } catch {
            sectionPopular.items = []
        }
        sectionCallback(sectionPopular)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/latest/`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionLatest.items = this.parseListing($).slice(0, 24)
        } catch {
            sectionLatest.items = []
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const path = homepageSectionId === 'latest' ? 'latest' : 'hot'
        const url = page === 1 ? `${DOMAIN}/${path}/` : `${DOMAIN}/${path}/${page}.htm`
        try {
            const res = await this.requestManager.schedule(App.createRequest({ url, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            const results = this.parseListing($)
            const hasNext = $('a.next').length > 0
            return App.createPagedResults({
                results,
                metadata: hasNext ? { page: page + 1 } : undefined
            })
        } catch {
            return App.createPagedResults({ results: [] })
        }
    }

    async getSearchResults(query: SearchRequest, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const title = (query.title || '').trim()
        if (!title) {
            return this.getViewMoreItems('popular', metadata)
        }
        try {
            const url = page === 1
                ? `${DOMAIN}/search?name=${encodeURIComponent(title)}`
                : `${DOMAIN}/search?name=${encodeURIComponent(title)}&page=${page}`
            const res = await this.requestManager.schedule(App.createRequest({ url, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            const results = this.parseListing($)
            const hasNext = $('a.next').length > 0
            return App.createPagedResults({
                results,
                metadata: hasNext ? { page: page + 1 } : undefined
            })
        } catch {
            return App.createPagedResults({ results: [] })
        }
    }

    async getMangaDetails(mangaId: string): Promise<SourceManga> {
        const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga/${mangaId}/`, method: 'GET' }), 1)
        const $ = this.cheerio.load(res.data as string)
        const title = $('h1.title-top').first().text().trim() || mangaId
        const image = this.normalizeUrl($('div.detail_info img').first().attr('src'))
        let author = 'MangaTown'
        let artist = 'MangaTown'
        let status = 'Ongoing'

        $('div.detail_info ul li').each((_: number, el: any) => {
            const txt = $(el).text()
            if (/^author/i.test(txt)) {
                const a = $(el).find('a').map((__: number, n: any) => $(n).text().trim()).get().join(', ')
                if (a) author = a
            } else if (/^artist/i.test(txt)) {
                const ar = $(el).find('a').map((__: number, n: any) => $(n).text().trim()).get().join(', ')
                if (ar) artist = ar
            } else if (/^status/i.test(txt)) {
                if (/completed/i.test(txt)) status = 'Completed'
            }
        })

        const summary = ($('span#show').first().text() || '').trim()
        const licensed = ($('div.chapter_content').text() || '').toLowerCase().includes('has been licensed')
        const desc = licensed ? `[Licensed / indisponível no site]\n\n${summary}` : summary

        return App.createSourceManga({
            id: mangaId,
            mangaInfo: App.createMangaInfo({
                titles: [title],
                image,
                status,
                author,
                artist,
                desc,
                tags: []
            })
        })
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga/${mangaId}/`, method: 'GET' }), 1)
        const $ = this.cheerio.load(res.data as string)
        const chapters: Chapter[] = []

        $('ul.chapter_list li').each((index: number, el: any) => {
            const node = $(el)
            const link = node.find('a[href]').first()
            const href = (link.attr('href') || '').trim()
            if (!href) return
            const chapterId = href.replace(/^\/manga\//, '').replace(/^\/+/, '')
            const name = link.text().trim() || `Chapter ${index + 1}`
            const numMatch = href.match(/\/c(\d+(?:\.\d+)?)/i) || name.match(/(\d+(?:\.\d+)?)/)
            const chapNum = numMatch ? parseFloat(numMatch[1]) : (index + 1)
            const dateStr = node.find('span.time').text().trim()
            const parsedDate = Date.parse(dateStr)

            chapters.push(App.createChapter({
                id: chapterId,
                chapNum: Number.isFinite(chapNum) ? chapNum : 0,
                name,
                time: Number.isNaN(parsedDate) ? new Date() : new Date(parsedDate),
                langCode: 'en'
            }))
        })

        return chapters
    }

    private extractPageImage($: any): string | null {
        const raw = ($('img#image, img.image').first().attr('src') || '').trim()
        if (!raw) return null
        return this.normalizeUrl(raw)
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        const cleanPath = chapterId.replace(/^\/manga\//, '').replace(/^\/+/, '')
        const firstUrl = `${DOMAIN}/manga/${cleanPath}`
        const firstRes = await this.requestManager.schedule(App.createRequest({ url: firstUrl, method: 'GET' }), 1)
        const $first = this.cheerio.load(firstRes.data as string)

        const pageUrls: string[] = []
        const seenUrls = new Set<string>()
        $first('div.page_select select option[value]').each((_: number, el: any) => {
            const val = ($first(el).attr('value') || '').trim()
            if (!val || /featured\.html/i.test(val)) return
            const full = this.normalizeUrl(val)
            if (!seenUrls.has(full)) {
                seenUrls.add(full)
                pageUrls.push(full)
            }
        })

        const pages: string[] = []
        const firstImg = this.extractPageImage($first)
        if (firstImg) pages.push(firstImg)

        // Buscar páginas restantes em lotes pequenos (concorrência 3) para respeitar rate-limit
        const remaining = pageUrls.slice(1)
        const batchSize = 3
        for (let i = 0; i < remaining.length; i += batchSize) {
            const batch = remaining.slice(i, i + batchSize)
            const results = await Promise.all(batch.map(async (pageUrl) => {
                try {
                    const res = await this.requestManager.schedule(App.createRequest({
                        url: pageUrl,
                        method: 'GET',
                        headers: { referer: firstUrl }
                    }), 1)
                    const $p = this.cheerio.load(res.data as string)
                    return this.extractPageImage($p)
                } catch {
                    return null
                }
            }))
            for (const img of results) {
                if (img) pages.push(img)
            }
        }

        return App.createChapterDetails({
            id: chapterId,
            mangaId,
            pages: pages.length > 0 ? pages : [DEFAULT_ICON]
        })
    }
}
