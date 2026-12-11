import { describe, expect, it } from 'vitest'
import {
  MAX_IMPORT_BYTES,
  ZHILIAN_CSV_HEADERS,
  decodeCsvBytes,
  normalizeDate,
  parseCsvRows,
  parseZhilianCsv
} from './importCsv'

const HEADER = ZHILIAN_CSV_HEADERS.join(',')

function row(values: Record<string, string>): string {
  return ZHILIAN_CSV_HEADERS.map((header) => values[header] ?? '').join(',')
}

describe('智联 19 列 CSV 解析', () => {
  it('按表头名取列，支持引号内逗号与换行', () => {
    const csv = [
      '\uFEFF' + HEADER,
      '"示例,科技有限公司",Java开发工程师,南京,雨花台区,"9,000","14,000","负责后端, 接口',
      '与维护",本科,1-3年,2,全职,后端开发,南京市雨花台区,南京市雨花台区,2024/6/13 00:00:00,,2024,,智联招聘'
    ].join('\n')

    const result = parseZhilianCsv(csv)

    expect(result.errors).toEqual([])
    expect(result.rows).toHaveLength(1)
    expect(result.rows[0]).toMatchObject({
      rowNo: 1,
      enterpriseName: '示例,科技有限公司',
      jobName: 'Java开发工程师',
      province: '',
      city: '南京',
      publishDate: '2024-06-13',
      salaryMin: 9000,
      salaryMax: 14000,
      educationRaw: '本科',
      experienceRaw: '1-3年',
      postingType: '全职',
      jobCategory: '后端开发'
    })
    expect(result.rows[0].description).toContain('\n与维护')
  })

  it('列顺序可变，仍按表头名匹配', () => {
    const reversed = [...ZHILIAN_CSV_HEADERS].reverse()
    const values: Record<string, string> = {
      企业名称: 'A公司',
      招聘岗位: '测试工程师',
      工作城市: '苏州',
      最低月薪: '8000',
      最高月薪: '12000',
      招聘发布日期: '2024-08-01',
      学历要求: '大专',
      要求经验: '经验不限',
      招聘类别: '全职',
      初级分类: '测试'
    }
    const line = reversed.map((header) => values[header] ?? '').join(',')
    const result = parseZhilianCsv(`${reversed.join(',')}\n${line}`)

    expect(result.errors).toEqual([])
    expect(result.rows[0]).toMatchObject({
      enterpriseName: 'A公司',
      city: '苏州',
      publishDate: '2024-08-01',
      educationRaw: '大专'
    })
  })

  it('缺表头时整体拒绝并指出缺哪几列', () => {
    const result = parseZhilianCsv('企业名称,招聘岗位\nA,B')

    expect(result.rows).toEqual([])
    expect(result.errors[0].message).toContain('工作城市')
    expect(result.errors[0].message).toContain('招聘发布日期')
  })

  it('缺必填字段时按行报错，不阻断其他行', () => {
    const csv = [
      HEADER,
      row({ 招聘岗位: 'Java开发', 工作城市: '南京' }),
      row({ 企业名称: 'B公司', 招聘岗位: '测试', 工作城市: '苏州', 招聘发布日期: '2024-06-02' })
    ].join('\n')

    const result = parseZhilianCsv(csv)

    expect(result.rows).toHaveLength(1)
    expect(result.rows[0].enterpriseName).toBe('B公司')
    expect(result.errors).toEqual([{ rowNo: 2, message: '缺少必填字段：企业名称、招聘发布日期' }])
  })

  it('日期支持时间后缀与斜杠格式，非法日期报错', () => {
    expect(normalizeDate('2024-06-13 00:00:00')).toBe('2024-06-13')
    expect(normalizeDate('2024/6/3')).toBe('2024-06-03')
    expect(normalizeDate('2024-13-01')).toBeNull()

    const csv = [
      HEADER,
      row({ 企业名称: 'C公司', 招聘岗位: '运维', 工作城市: '杭州', 招聘发布日期: '2024-13-01' })
    ].join('\n')
    const result = parseZhilianCsv(csv)

    expect(result.rows).toEqual([])
    expect(result.errors[0].message).toContain('招聘发布日期')
  })

  it('引号字段按 RFC 4180 还原', () => {
    expect(parseCsvRows('a,"b""c",d\n1,2,3')).toEqual([
      ['a', 'b"c', 'd'],
      ['1', '2', '3']
    ])
  })

  it('UTF-8 文件解码且 50 MB 上限常量生效', () => {
    const bytes = new TextEncoder().encode('企业名称,招聘岗位').buffer as ArrayBuffer
    expect(decodeCsvBytes(bytes)).toBe('企业名称,招聘岗位')
    expect(MAX_IMPORT_BYTES).toBe(50 * 1024 * 1024)
  })

  it('带 UTF-8 BOM 时即使个别字节损坏也不整文件回退 GBK', () => {
    const encoded = new TextEncoder().encode('\uFEFF企业名称,招聘岗位\nA,B')
    const bytes = new Uint8Array(encoded.length + 1)
    bytes.set(encoded)
    bytes[encoded.length] = 0x80

    const decoded = decodeCsvBytes(bytes.buffer as ArrayBuffer)

    expect(decoded).toContain('企业名称')
    expect(decoded).not.toContain('锘')
  })
})
