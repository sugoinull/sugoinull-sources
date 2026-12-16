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

const DOMAIN = 'https://www.manganato.gg'
const DEFAULT_ICON = 'https://sugoinull.github.io/icon/default.png'
const USER_AGENT = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36'

export const MangaNatoInfo: SourceInfo = {
    version: '1.0.0',
    name: 'MangaNato (SugoiNull)',
    icon: 'icon.png',
    author: 'SugoiNull',
    authorWebsite: 'https://sugoinull.github.io',
    description: 'Catálogo MangaNato (.gg) com capítulos via API JSON e leitura rápida em WebP (SugoiNull).',
    contentRating: ContentRating.MATURE,
    websiteBaseURL: DOMAIN,
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS | SourceIntents.CLOUDFLARE_BYPASS_REQUIRED
}

export class MangaNato extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 4,
        requestTimeout: 20000,
        interceptor: {
            interceptRequest: async (request: Request): Promise<Request> => {
                request.headers = {
                    ...(request.headers ?? {}),
                    'user-agent': USER_AGENT,
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN
                }
                return request
            },
            interceptResponse: async (response: Response): Promise<Response> => {
                return response
            }
        }
    })

    async getCloudflareBypassRequestAsync(): Promise<Request> {
        return App.createRequest({
            url: `${DOMAIN}/`,
            method: 'GET',
            headers: { 'user-agent': USER_AGENT }
        })
    }

    private extractSlug(href: string | undefined): string {
        if (!href) return ''
        const m = href.match(/\/manga\/([^/?#]+)/i)
        return m ? m[1] : href.replace(/^\/+|\/+$/g, '')
    }

    private parseListing($: any, selector: string): any[] {
        const items: any[] = []
        const seen = new Set<string>()
        $(selector).each((_: number, el: any) => {
            const node = $(el)
            const link = node.find('h3 a, a.list-story-item, a[href*="/manga/"]').first()
            const mangaId = this.extractSlug(link.attr('href'))
            if (!mangaId || seen.has(mangaId)) return
            seen.add(mangaId)

            const title = (link.attr('title') || link.text() || mangaId).trim()
            const imgEl = node.find('img').first()
            const img = (imgEl.attr('data-src') || imgEl.attr('src') || '').trim()
            const subtitle = node.find('a.list-story-item-wrap-chapter, a[href*="/chapter"]').first().text().trim()

            items.push(App.createPartialSourceManga({
                mangaId,
                image: img.startsWith('http') ? img : DEFAULT_ICON,
                title,
                subtitle: subtitle || undefined
            }))
        })
        return items
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular',
            title: 'Populares no MangaNato',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest',
            title: 'Últimos Capítulos',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga-list/hot-manga?page=1`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionPopular.items = this.parseListing($, 'div.list-comic-item-wrap').slice(0, 24)
        } catch {
            sectionPopular.items = []
        }
        sectionCallback(sectionPopular)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga-list/latest-manga?page=1`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionLatest.items = this.parseListing($, 'div.list-comic-item-wrap').slice(0, 24)
        } catch {
            sectionLatest.items = []
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const path = homepageSectionId === 'latest' ? 'latest-manga' : 'hot-manga'
        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga-list/${path}?page=${page}`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            const results = this.parseListing($, 'div.list-comic-item-wrap')
            const hasNext = $('div.panel_page_number a.page_select + a[href]').length > 0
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
        const rawQuery = (query.title || '').trim()
        if (!rawQuery) {
            return this.getViewMoreItems('popular', metadata)
        }
        const slug = rawQuery.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '')
        try {
            const url = page === 1 ? `${DOMAIN}/search/story/${slug}` : `${DOMAIN}/search/story/${slug}?page=${page}`
            const res = await this.requestManager.schedule(App.createRequest({ url, method: 'GET' }), 1)
            if (res.status === 403 || res.status === 503) {
                return App.createPagedResults({ results: [] })
            }
            const $ = this.cheerio.load(res.data as string)
            const results = this.parseListing($, 'div.panel_story_list div.story_item, div.list-comic-item-wrap')
            const hasNext = $('div.panel_page_number a.page_select + a[href]').length > 0
            return App.createPagedResults({
                results,
                metadata: hasNext ? { page: page + 1 } : undefined
            })
        } catch {
            return App.createPagedResults({ results: [] })
        }
    }

    async getMangaDetails(mangaId: string): Promise<SourceManga> {
        const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga/${mangaId}`, method: 'GET' }), 1)
        const $ = this.cheerio.load(res.data as string)
        const title = $('ul.manga-info-text h1, h1').first().text().trim() || mangaId
        const imgEl = $('div.manga-info-pic img').first()
        const rawImg = (imgEl.attr('data-src') || imgEl.attr('src') || '').trim()
        const image = rawImg.startsWith('http') ? rawImg : DEFAULT_ICON

        let author = 'MangaNato'
        let status = 'Ongoing'
        $('ul.manga-info-text li').each((_: number, el: any) => {
            const txt = $(el).text()
            if (/author/i.test(txt)) {
                const a = $(el).find('a').map((__: number, n: any) => $(n).text().trim()).get().join(', ')
                if (a) author = a
            } else if (/status/i.test(txt)) {
                if (/completed/i.test(txt)) status = 'Completed'
            }
        })
        const desc = ($('div#contentBox, div#noidungm').first().text() || '').trim()

        return App.createSourceManga({
            id: mangaId,
            mangaInfo: App.createMangaInfo({
                titles: [title],
                image,
                status,
                author,
                artist: author,
                desc,
                tags: []
            })
        })
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        try {
            const req = App.createRequest({
                url: `${DOMAIN}/api/manga/${mangaId}/chapters?limit=5000&offset=0`,
                method: 'GET',
                headers: { accept: 'application/json', referer: `${DOMAIN}/manga/${mangaId}` }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const list = Array.isArray(json?.data?.chapters) ? json.data.chapters : []
            return list.map((ch: any, idx: number) => {
                const chapNum = typeof ch.chapter_num === 'number' ? ch.chapter_num : (parseFloat(ch.chapter_num) || (list.length - idx))
                return App.createChapter({
                    id: String(ch.chapter_slug),
                    chapNum,
                    name: String(ch.chapter_name || ch.chapter_slug),
                    time: ch.updated_at ? new Date(ch.updated_at) : new Date(),
                    langCode: 'en'
                })
            })
        } catch {
            return []
        }
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        const res = await this.requestManager.schedule(App.createRequest({
            url: `${DOMAIN}/manga/${mangaId}/${chapterId}`,
            method: 'GET'
        }), 1)
        const html = String(res.data || '')
        const $ = this.cheerio.load(html)
        const pages: string[] = []
        const seen = new Set<string>()

        $('div.container-chapter-reader img').each((_: number, el: any) => {
            const raw = ($(el).attr('data-src') || $(el).attr('src') || '').trim()
            if (raw.startsWith('http') && !raw.includes('loadingimg') && !seen.has(raw)) {
                seen.add(raw)
                pages.push(raw)
            }
        })

        if (pages.length === 0) {
            const cdnMatch = html.match(/var\s+cdns\s*=\s*\[\s*"([^"]+)"/)
            const imgsMatch = html.match(/var\s+chapterImages\s*=\s*\[([^\]]+)\]/)
            if (cdnMatch && imgsMatch) {
                const cdn = cdnMatch[1].replace(/\\\//g, '/').replace(/\/+$/, '')
                const re = /"([^"]+)"/g
                let m: RegExpExecArray | null
                while ((m = re.exec(imgsMatch[1])) !== null) {
                    const p = m[1].replace(/\\\//g, '/').replace(/^\/+/, '')
                    pages.push(`${cdn}/${p}`)
                }
            }
        }

        return App.createChapterDetails({
            id: chapterId,
            mangaId,
            pages: pages.length > 0 ? pages : [DEFAULT_ICON]
        })
    }
}
