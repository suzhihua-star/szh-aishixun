import { describe, expect, it } from 'vitest'
import { canAuthorizeSource } from './permissions'

describe('source permissions', () => {
  it('SYSTEM_ADMIN 可以授权来源', () => {
    expect(canAuthorizeSource(['SYSTEM_ADMIN'])).toBe(true)
  })

  it('同时拥有多个角色时仍按 SYSTEM_ADMIN 判定', () => {
    expect(canAuthorizeSource(['SAFETY_ADMIN', 'SYSTEM_ADMIN'])).toBe(true)
  })

  it('安全管理员与数据分析员不能授权来源', () => {
    expect(canAuthorizeSource(['SAFETY_ADMIN'])).toBe(false)
    expect(canAuthorizeSource(['DATA_ANALYST'])).toBe(false)
    expect(canAuthorizeSource([])).toBe(false)
  })
})
