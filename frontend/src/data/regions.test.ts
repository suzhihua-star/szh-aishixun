import { describe, expect, it } from 'vitest'
import { CITIES_BY_PROVINCE, PROVINCES } from './regions'

describe('regions', () => {
  it('按省份提供城市，且江苏包含南京', () => {
    expect(PROVINCES).toContain('江苏省')
    expect(CITIES_BY_PROVINCE['江苏省']).toContain('南京')
    expect(CITIES_BY_PROVINCE['浙江省']).toContain('杭州')
  })

  it('每个省份都有至少一个城市', () => {
    for (const province of PROVINCES) {
      expect(CITIES_BY_PROVINCE[province].length).toBeGreaterThan(0)
    }
  })
})
