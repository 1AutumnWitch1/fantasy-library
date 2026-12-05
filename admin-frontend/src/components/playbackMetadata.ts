import type { Edition, VideoFormat } from '../api/editorialMedia'

export const editions: Record<Edition, string> = { EPISODE: '正片', OVA: 'OVA', SPECIAL: '特别篇', PREVIEW: '预告' }
export const qualities = ['2160p', '1440p', '1080p', '720p', '480p', '360p']
export const videoAccept = '.mp4,.webm,video/mp4,video/webm'
export const defaultTitle = (edition: Edition, number: number) =>
  edition === 'EPISODE' ? `第 ${number} 集` : `${editions[edition]} ${number}`
export const validNumber = (value: unknown): value is number =>
  typeof value === 'number' && Number.isInteger(value) && value > 0 && value <= 999999
export const validDuration = (value: unknown): value is number =>
  typeof value === 'number' && Number.isInteger(value) && value > 0 && value <= 9999999
export const fileIssue = (file: File) => !file.size || file.size > 5 * 1024 ** 3 ? '文件必须非空且不超过 5 GiB' : ''

export function episodeFromName(name: string, fallback: Edition) {
  const stem = name.normalize('NFKC').replace(/\.[^.]+$/, '')
  const edition = /(?:^|[^A-Za-z])OVA(?=\d|[^A-Za-z]|$)/i.test(stem) ? 'OVA'
    : /特别篇|(?:^|[^A-Za-z])(?:SPECIAL|SP)(?=\d|[^A-Za-z]|$)/i.test(stem) ? 'SPECIAL'
    : /预告|(?:^|[^A-Za-z])(?:PREVIEW|PV)(?=\d|[^A-Za-z]|$)/i.test(stem) ? 'PREVIEW' : fallback
  const multiple = /(?:E\d+\s*[-~–]?\s*E\d+|第\s*\d+\s*[-~–]\s*\d+\s*集|(?:^|[^A-Za-z0-9])(?:S\d+)?E\d+\s*[-~–]\s*\d+)/i.test(stem)
  const matches = [stem.match(/第\s*(\d+)\s*[集话話]/), stem.match(/(?:^|[^A-Za-z0-9])(?:S\d{1,3}[ ._-]*)?E(?:P)?\s*(\d+)(?!\d|\.\d)/i),
    stem.match(/(?:OVA|SPECIAL|SP|PV|预告|特别篇)[ ._-]*(\d+)(?!\d|\.\d)/i), stem.match(/^\s*(\d+)\s*$/)]
  const number = multiple ? NaN : Number(matches.find(Boolean)?.[1])
  return { edition, number: validNumber(number) ? number : null }
}

export function formatFromUrl(address: string): VideoFormat | undefined {
  try {
    const path = new URL(address, window.location.origin).pathname.toLowerCase()
    if (path.endsWith('.m3u8')) return 'HLS'
    if (path.endsWith('.webm')) return 'WEBM'
    if (path.endsWith('.mp4')) return 'MP4'
  } catch { /* The editor will validate the address on save. */ }
}

export function readVideoMetadata(url: string): Promise<{ quality?: string; duration?: number }> {
  return new Promise(resolve => {
    const video = document.createElement('video')
    video.preload = 'metadata'
    const finish = (result: { quality?: string; duration?: number }) => {
      clearTimeout(timer)
      video.onloadedmetadata = null
      video.onerror = null
      video.removeAttribute('src')
      video.load()
      resolve(result)
    }
    const timer = window.setTimeout(() => finish({}), 6000)
    video.onloadedmetadata = () => {
      const duration = Math.round(video.duration)
      // The shorter dimension also represents the resolution of vertical videos.
      const resolution = Math.min(video.videoWidth, video.videoHeight)
      finish({ quality: resolution ? resolution + 'p' : undefined, duration: validDuration(duration) ? duration : undefined })
    }
    video.onerror = () => finish({})
    video.src = url
  })
}

export async function inspectFile(file: File) {
  const bytes = new Uint8Array(await file.slice(0, 512).arrayBuffer())
  const header = new TextDecoder('ascii').decode(bytes)
  const format: VideoFormat | undefined = header.slice(4, 8) === 'ftyp' ? 'MP4'
    : bytes[0] === 0x1a && bytes[1] === 0x45 && bytes[2] === 0xdf && bytes[3] === 0xa3 && header.includes('webm') ? 'WEBM' : undefined
  const url = URL.createObjectURL(file)
  try { return { format, ...await readVideoMetadata(url) } }
  finally { URL.revokeObjectURL(url) }
}

export function durationLabel(seconds?: number | null) {
  if (!seconds) return '时长待确认'
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}
