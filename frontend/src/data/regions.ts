import cityProvinceRaw from './city-province.json'

const cityProvince = cityProvinceRaw as Record<string, string>

/** 省份下拉的稳定顺序；只保留区域字典中实际出现的省份。 */
export const PROVINCES: string[] = Array.from(new Set(Object.values(cityProvince)))
  .sort((left, right) => left.localeCompare(right, 'zh-CN'))

/** 省 -> 城市列表；城市名使用区域字典的键（如“南京”），与后端 region_code 对齐。 */
export const CITIES_BY_PROVINCE: Record<string, string[]> = PROVINCES.reduce(
  (result, province) => {
    result[province] = Object.keys(cityProvince)
      .filter((city) => cityProvince[city] === province)
      .sort((left, right) => left.localeCompare(right, 'zh-CN'))
    return result
  },
  {} as Record<string, string[]>
)
