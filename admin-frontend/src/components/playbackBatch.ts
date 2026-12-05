import type { Edition, VideoFormat } from '../api/editorialMedia'
import { episodeFromName } from './playbackMetadata'

export interface UploadRow {
  id: number
  media: { kind: 'local'; file: File; uploaded?: { url: string; format?: VideoFormat } }
    | { kind: 'external'; url: string }
  nodeId: number
  edition: Edition
  number: number | null
  title: string
  quality: string
  duration: number | null
  format: VideoFormat | ''
  status: 'reading' | 'ready' | 'uploading' | 'saved' | 'failed'
  progress: number
  issue: string
  append: boolean
}

export function externalAddress(address: string) {
  if (!/^https:\/\//i.test(address) || /\s/.test(address) || address.length > 1000) return
  try {
    const url = new URL(address)
    if (url.hostname && !url.username && !url.password) return url
  } catch { /* Unusable URL. */ }
}

export function externalEpisode(address: URL, edition: Edition) {
  for (const [index, segment] of address.pathname.split('/').filter(Boolean).slice(-2).reverse().entries()) {
    let decoded = segment
    try { decoded = decodeURIComponent(segment) } catch { /* Keep an undecodable path segment. */ }
    // Bare numeric URL segments are often dates or CDN IDs. Use them only as media filenames.
    if (/^\d+$/.test(decoded) || (index > 0 && /^\d+\./.test(decoded))) continue
    const detected = episodeFromName(decoded, edition)
    if (detected.number) return detected
  }
  return { edition, number: null }
}

export interface BatchChanges {
  nodeId?: number
  quality?: string
  duration?: number
  format?: VideoFormat
  listed?: boolean
}
