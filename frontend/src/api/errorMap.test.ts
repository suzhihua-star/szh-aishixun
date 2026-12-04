import { describe, expect, it } from 'vitest'
import { hintForCode, hintForHttp, messageForCode, knownBusinessCodes } from './errorMap'

/**
 * T058：错误文案必须给「为什么 + 怎么办」，且不能把英文异常/裸码直接暴露给用户。
 */
const ENGLISH_ONLY = /^[A-Za-z0-9 .,:'"()\-]+$/

describe('errorMap', () => {
  it('422 业务码都带原因与处理建议', () => {
    for (const code of [3101, 3102, 3103, 3104, 3105]) {
      const hint = hintForCode(code)
      expect(hint.key).toBe(code)
      expect(hint.title.length).toBeGreaterThan(0)
      expect(hint.reason.length).toBeGreaterThan(8)
      expect(hint.action.length).toBeGreaterThan(8)
      expect(ENGLISH_ONLY.test(hint.title)).toBe(false)
    }
  })

  it('403 与 503 都有明确原因与下一步', () => {
    const forbidden = hintForHttp(403)
    expect(forbidden.title).toContain('权限')
    expect(forbidden.action).toMatch(/联系管理员|有权限/)

    const unavailable = hintForHttp(503)
    expect(unavailable.reason).toMatch(/审计|AI|存储|不可用/)
    expect(unavailable.action).toMatch(/重试|运维/)
  })

  it('未知业务码给通用说明，不暴露原始码', () => {
    const hint = hintForCode(9999)
    expect(hint.key).toBe(-1)
    expect(hint.title).toBe('请求未能完成')
    expect(hint.title).not.toContain('9999')
    expect(hint.action).toContain('traceId')
  })

  it('messageForCode 保持兼容且不再返回英文', () => {
    expect(messageForCode(2001)).toBe('登录已过期')
    expect(ENGLISH_ONLY.test(messageForCode(3101))).toBe(false)
  })

  it('登记的业务码都能取到非空提示', () => {
    for (const code of knownBusinessCodes) {
      const hint = hintForCode(code)
      expect(hint.title.length, `code ${code}`).toBeGreaterThan(0)
      expect(hint.reason.length, `code ${code}`).toBeGreaterThan(0)
      expect(hint.action.length, `code ${code}`).toBeGreaterThan(0)
    }
  })
})
