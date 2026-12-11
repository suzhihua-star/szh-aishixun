import type { ImportRowRequest } from '../types/api'

/** 与智联 2024 Excel 完全一致的 19 列表头。 */
export const ZHILIAN_CSV_HEADERS = [
  '企业名称', '招聘岗位', '工作城市', '工作区域', '最低月薪', '最高月薪', '职位描述',
  '学历要求', '要求经验', '招聘人数', '招聘类别', '初级分类', '公司地点', '工作地点',
  '招聘发布日期', '招聘结束日期', '招聘发布年份', '招聘结束年份', '来源'
] as const

const REQUIRED_HEADERS = ['企业名称', '招聘岗位', '工作城市', '招聘发布日期'] as const

/** 与 19 列智联 CSV 对齐后的单文件上限（原 5 MB 放不下 13,464 行）。 */
export const MAX_IMPORT_BYTES = 50 * 1024 * 1024

export interface CsvParseError {
  rowNo: number
  message: string
}

export interface CsvParseResult {
  rows: ImportRowRequest[]
  errors: CsvParseError[]
}

/** 浏览器默认按 UTF-8 解码；Excel 在中文 Windows 上常导出 GBK，回退一次。 */
export function decodeCsvBytes(buffer: ArrayBuffer): string {
  const bytes = new Uint8Array(buffer)
  // BOM 是编码的权威声明：Excel/WPS 的 UTF-8 CSV 即使个别字节损坏，也不能整文件回退 GBK。
  if (bytes.length >= 3 && bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf) {
    return new TextDecoder('utf-8').decode(buffer)
  }
  if (bytes.length >= 2 && bytes[0] === 0xff && bytes[1] === 0xfe) {
    return new TextDecoder('utf-16le').decode(buffer)
  }
  if (bytes.length >= 2 && bytes[0] === 0xfe && bytes[1] === 0xff) {
    return new TextDecoder('utf-16be').decode(buffer)
  }
  const utf8 = new TextDecoder('utf-8').decode(buffer)
  const replacements = (utf8.match(/\uFFFD/g) ?? []).length
  if (replacements === 0 || replacements / Math.max(utf8.length, 1) < 0.005) {
    return utf8
  }
  try {
    return new TextDecoder('gbk').decode(buffer)
  } catch {
    return utf8
  }
}

/**
 * 解析智联 19 列 CSV：按表头名取列，顺序可变；支持引号内的逗号/换行。
 * 省份不在这张表里，留空交给后端区域字典补齐。
 */
export function parseZhilianCsv(text: string): CsvParseResult {
  const errors: CsvParseError[] = []
  const records = parseCsvRows(text.replace(/^\uFEFF/, ''))
  if (records.length === 0) {
    return { rows: [], errors: [{ rowNo: 0, message: 'CSV 为空' }] }
  }

  const headers = records[0].map((header) => header.trim())
  const indexOf = new Map<string, number>()
  headers.forEach((header, index) => {
    if (header) {
      indexOf.set(header, index)
    }
  })
  const missing = REQUIRED_HEADERS.filter((header) => !indexOf.has(header))
  if (missing.length) {
    return { rows: [], errors: [{ rowNo: 1, message: `缺少表头：${missing.join('、')}` }] }
  }

  const rows: ImportRowRequest[] = []
  for (let index = 1; index < records.length; index++) {
    const record = records[index]
    if (record.every((cell) => cell.trim() === '')) {
      continue
    }
    const cell = (header: string): string => {
      const position = indexOf.get(header)
      return position === undefined ? '' : (record[position] ?? '').trim()
    }

    const enterpriseName = cell('企业名称')
    const jobName = cell('招聘岗位')
    const city = cell('工作城市')
    const publishDate = normalizeDate(cell('招聘发布日期'))
    const missingFields: string[] = []
    if (!enterpriseName) missingFields.push('企业名称')
    if (!jobName) missingFields.push('招聘岗位')
    if (!city) missingFields.push('工作城市')
    if (!publishDate) missingFields.push('招聘发布日期')
    if (missingFields.length || !publishDate) {
      errors.push({ rowNo: index + 1, message: `缺少必填字段：${missingFields.join('、')}` })
      continue
    }

    rows.push({
      rowNo: index,
      enterpriseName,
      jobName,
      province: '',
      city,
      publishDate,
      description: cell('职位描述') || null,
      salaryMin: parseSalary(cell('最低月薪')),
      salaryMax: parseSalary(cell('最高月薪')),
      educationRaw: cell('学历要求') || null,
      experienceRaw: cell('要求经验') || null,
      postingType: cell('招聘类别') || null,
      jobCategory: cell('初级分类') || null
    })
  }

  return { rows, errors }
}

/** RFC 4180 简化解析：引号字段、双引号转义、字段内换行。 */
export function parseCsvRows(text: string): string[][] {
  const rows: string[][] = []
  let row: string[] = []
  let field = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const char = text[i]
    if (quoted) {
      if (char === '"') {
        if (text[i + 1] === '"') {
          field += '"'
          i++
        } else {
          quoted = false
        }
      } else {
        field += char
      }
      continue
    }
    if (char === '"') {
      quoted = true
    } else if (char === ',') {
      row.push(field)
      field = ''
    } else if (char === '\n' || char === '\r') {
      if (char === '\r' && text[i + 1] === '\n') {
        i++
      }
      row.push(field)
      rows.push(row)
      row = []
      field = ''
    } else {
      field += char
    }
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field)
    rows.push(row)
  }
  return rows
}

export function normalizeDate(raw: string): string | null {
  const value = raw.trim().split(/[ T]/)[0]
  const match = /^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$/.exec(value)
  if (!match) {
    return null
  }
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const date = new Date(Date.UTC(year, month - 1, day))
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) {
    return null
  }
  return `${match[1]}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

function parseSalary(raw: string): number | null {
  const value = raw.replace(/[,，¥￥元\/月\s]/g, '')
  if (!value) {
    return null
  }
  const number = Number(value)
  return Number.isFinite(number) ? Math.round(number) : null
}
