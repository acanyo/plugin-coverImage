import { axiosInstance } from '@halo-dev/api-client'
import { isAxiosError } from 'axios'

const api = '/apis/coverimage.lik.cc/v1alpha1'
export const coverManagePermission = 'plugin:coverImage:manage'

export interface CoverCandidate {
  image: Blob
  source?: string
  articleImage?: boolean
  textLayout?: boolean
  title?: string
  excerpt?: string
}

export interface MissingPost {
  name: string
  title: string
}

export interface MissingPostPage {
  items: MissingPost[]
  hasNext: boolean
}

interface CoverResult {
  status: 'success' | 'skipped' | 'failed'
  imageUrl?: string
  message?: string
}

async function loadPreview(path: string, body: object): Promise<CoverCandidate> {
  const { data, headers } = await axiosInstance.post<Blob>(api + path, body, {
    responseType: 'blob',
  })
  const mediaType = headers['x-cover-media-type']
  const source = headers['x-cover-source']
  return {
    image: new Blob([data], { type: mediaType || data.type }),
    source: typeof source === 'string' ? decodeURIComponent(source) : undefined,
  }
}

export function generatePreview(postName: string, options: object) {
  return loadPreview('/previews/' + encodeURIComponent(postName) + '/generate', options)
}

export async function previewArticleImage(
  postName: string,
  source: string,
): Promise<CoverCandidate> {
  if (source.startsWith('data:')) {
    const comma = source.indexOf(',')
    const header = source.slice(5, comma)
    const type = header.split(';')[0]
    if (comma < 0 || !type.startsWith('image/')) throw new Error('正文中的嵌入图片格式无效')
    const payload = decodeURIComponent(source.slice(comma + 1))
    const content = header.endsWith(';base64')
      ? Uint8Array.from(atob(payload), (character) => character.charCodeAt(0))
      : payload
    return { image: new Blob([content], { type }), articleImage: true }
  }
  try {
    const url = new URL(source, document.baseURI)
    const response = await fetch(url, {
      credentials: 'same-origin',
      signal: AbortSignal.timeout(15_000),
    })
    if (!response.ok) {
      throw new Error('图片无法加载')
    }
    const image = await response.blob()
    const reference = source.startsWith('/') && !source.startsWith('//') ? source : url.href
    const sourceUrl = url.protocol === 'http:' || url.protocol === 'https:' ? reference : undefined
    return { image, source: sourceUrl, articleImage: true }
  } catch {
    const result = await loadPreview(
      '/previews/' + encodeURIComponent(postName) + '/article-image',
      { source },
    )
    return { ...result, articleImage: true }
  }
}

export async function applyCover(
  postName: string,
  image: Blob,
  source?: string,
  articleImage?: boolean,
) {
  const url = new URL(api + '/covers/' + encodeURIComponent(postName), location.origin)
  if (source) url.searchParams.set('source', source)
  if (articleImage) url.searchParams.set('articleImage', 'true')
  const response = await fetch(url, {
    method: 'PUT',
    credentials: 'same-origin',
    headers: {
      Accept: 'application/json',
      'Content-Type': image.type || 'application/octet-stream',
      'X-Requested-With': 'XMLHttpRequest',
    },
    body: image,
  })
  const data: (CoverResult & { detail?: string }) | undefined = await response
    .json()
    .catch(() => undefined)
  if (!response.ok) {
    throw new Error(data?.detail || data?.message || '应用封面失败（HTTP ' + response.status + '）')
  }
  if (!data?.imageUrl) {
    throw new Error('应用封面后未收到图片地址')
  }
  return data.imageUrl
}

export async function listMissingCovers(category: string, page: number) {
  const { data } = await axiosInstance.get<MissingPostPage>(api + '/missing-covers', {
    params: { category, page },
  })
  return data
}

export async function fillMissingCover(postName: string) {
  const response = await fetch(api + '/missing-covers/' + encodeURIComponent(postName), {
    method: 'PUT',
    credentials: 'same-origin',
    headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
  })
  const data: (CoverResult & { detail?: string }) | undefined = await response
    .json()
    .catch(() => undefined)
  if (!response.ok || !data) {
    throw new Error(data?.detail || data?.message || '补齐封面失败（HTTP ' + response.status + '）')
  }
  if (data.status === 'failed') {
    throw new Error(data.message || '补齐封面失败')
  }
  return data
}

export async function coverError(error: unknown, fallback: string) {
  if (isAxiosError(error)) {
    let data = error.response?.data
    if (data instanceof Blob) {
      const body = await data.text()
      try {
        data = JSON.parse(body)
      } catch {
        data = undefined
      }
    }
    return data?.detail || data?.message || data?.reason || error.message || fallback
  }
  return error instanceof Error ? error.message : fallback
}
