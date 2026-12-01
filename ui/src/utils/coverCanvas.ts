export interface CoverText {
  layout: 'headline' | 'centered'
  title: string
  excerpt: string
  series: string
  logo?: HTMLImageElement
}

export type CoverFormat = 'original' | 'share' | 'landscape' | 'square'

export interface CoverComposition extends CoverText {
  format: CoverFormat
  cropX: number
  cropY: number
  compose: boolean
}

export function paintCover(
  canvas: HTMLCanvasElement,
  source: HTMLImageElement,
  width: number,
  height: number,
  x: number,
  y: number,
  text?: CoverText,
) {
  const context = canvas.getContext('2d')
  if (!context) return
  const scale = Math.max(width / source.naturalWidth, height / source.naturalHeight)
  const scaledWidth = source.naturalWidth * scale
  const scaledHeight = source.naturalHeight * scale
  context.clearRect(0, 0, width, height)
  context.imageSmoothingQuality = 'high'
  context.drawImage(
    source,
    (width - scaledWidth) * x,
    (height - scaledHeight) * y,
    scaledWidth,
    scaledHeight,
  )
  if (text) {
    paintText(context, width, height, text)
  }
}

function paintText(
  context: CanvasRenderingContext2D,
  width: number,
  height: number,
  text: CoverText,
) {
  const centered = text.layout === 'centered'
  const shade = context.createLinearGradient(0, 0, 0, height)
  shade.addColorStop(0, centered ? 'rgba(6, 21, 31, .52)' : 'rgba(6, 21, 31, .18)')
  shade.addColorStop(0.44, centered ? 'rgba(6, 21, 31, .62)' : 'rgba(6, 21, 31, .25)')
  shade.addColorStop(1, 'rgba(6, 21, 31, .93)')
  context.fillStyle = shade
  context.fillRect(0, 0, width, height)

  const pad = Math.round(Math.min(width, height) * 0.095)
  const maxWidth = width - pad * 2
  const unit = Math.min(width, height * 1.45)
  const titleSize = Math.round(unit * 0.062)
  const excerptSize = Math.round(unit * 0.026)
  const lineHeight = titleSize * 1.18
  const excerptHeight = excerptSize * 1.4
  const font = 'system-ui, "PingFang SC", "Microsoft YaHei", sans-serif'
  const setFont = (weight: number, size: number) => {
    context.font = weight + ' ' + size + 'px ' + font
  }

  setFont(720, titleSize)
  const titles = wrapTitle(context, text.title, maxWidth)
  setFont(400, excerptSize)
  const excerpts = wrapText(context, text.excerpt, maxWidth, 2)
  setFont(620, excerptSize)
  const series = wrapText(context, text.series, maxWidth * 0.75, 1)

  const logoSize = text.logo ? excerptSize * 2.2 : 0
  const brandHeight = Math.max(series.length ? excerptHeight : 0, logoSize)
  const brandGap = brandHeight ? titleSize * 0.38 : 0
  const excerptGap = excerpts.length ? titleSize * 0.24 : 0
  const blockHeight =
    brandHeight +
    brandGap +
    titles.length * lineHeight +
    excerptGap +
    excerpts.length * excerptHeight
  let y = centered ? (height - blockHeight) / 2 : height - pad - blockHeight

  context.textBaseline = 'top'
  context.textAlign = 'left'
  if (brandHeight) {
    const seriesWidth = series.length ? context.measureText(series[0]).width : 0
    const logoGap = logoSize && series.length ? excerptSize * 0.52 : 0
    let x = centered ? (width - (seriesWidth + logoSize + logoGap)) / 2 : pad
    if (text.logo) {
      const scale = Math.min(logoSize / text.logo.naturalWidth, logoSize / text.logo.naturalHeight)
      const w = text.logo.naturalWidth * scale
      const h = text.logo.naturalHeight * scale
      context.drawImage(text.logo, x + (logoSize - w) / 2, y + (brandHeight - h) / 2, w, h)
      x += logoSize + logoGap
    }
    if (series.length) {
      context.fillStyle = '#9fe6e0'
      context.fillText(series[0], x, y + (brandHeight - excerptSize) / 2)
    }
    y += brandHeight + brandGap
  }

  const x = centered ? width / 2 : pad
  context.textAlign = centered ? 'center' : 'left'
  context.fillStyle = '#ffffff'
  setFont(720, titleSize)
  for (const line of titles) {
    context.fillText(line, x, y)
    y += lineHeight
  }
  y += excerptGap
  context.fillStyle = '#e1eef0'
  setFont(400, excerptSize)
  for (const line of excerpts) {
    context.fillText(line, x, y)
    y += excerptHeight
  }
}

function wrapTitle(context: CanvasRenderingContext2D, title: string, maxWidth: number) {
  const lines = wrapText(context, title, maxWidth, 3)
  const last = lines[lines.length - 1]
  if (
    lines.length < 2 ||
    !last ||
    last.endsWith('…') ||
    context.measureText(last).width > maxWidth * 0.4
  ) {
    return lines
  }
  const preferredWidth =
    (context.measureText(title.trim().replace(/\s+/g, ' ')).width / lines.length) * 1.14
  const balanced = wrapText(context, title, Math.min(maxWidth, preferredWidth), 3)
  return balanced.length === lines.length && !balanced[balanced.length - 1]?.endsWith('…')
    ? balanced
    : lines
}

function wrapText(
  context: CanvasRenderingContext2D,
  value: string,
  maxWidth: number,
  maxLines: number,
) {
  const tokens =
    value
      .trim()
      .replace(/\s+/g, ' ')
      .match(/[A-Za-z0-9_'’-]+|./gu) || []
  const lines: string[] = []
  let line = ''
  for (const token of tokens) {
    if (line && context.measureText(line + token).width > maxWidth) {
      lines.push(line.trimEnd())
      line = ''
    }
    for (const character of token) {
      if (context.measureText(line + character).width > maxWidth) {
        lines.push(line.trimEnd())
        line = ''
      }
      if (line || character !== ' ') {
        line += character
      }
    }
  }
  if (line) lines.push(line)
  if (lines.length <= maxLines) return lines
  const visible = lines.slice(0, maxLines)
  const tail = Array.from(visible[maxLines - 1])
  while (tail.length && context.measureText(tail.join('') + '…').width > maxWidth) {
    tail.pop()
  }
  visible[maxLines - 1] = tail.join('').trimEnd() + '…'
  return visible
}
