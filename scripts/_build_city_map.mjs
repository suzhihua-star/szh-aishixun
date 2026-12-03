// 用 china-division 的省/市数据给智联样本的 270 个城市补省份，输出到 data-service 资源目录。
import { createRequire } from 'node:module'
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'

const require = createRequire(import.meta.url)
const pca = require(process.env.TEMP + '/cnmap/node_modules/china-division/dist/pca-code.json')
const cities = JSON.parse(readFileSync('F:/dsh/AI实训/logs/cities.json', 'utf8'))

const strip = (name) =>
  String(name)
    .replace(/(省|市|自治区|特别行政区|地区|盟|自治州|自治县|县)$/g, '')
    .replace(/^香港特别行政区$/, '香港')
    .replace(/^澳门特别行政区$/, '澳门')

const nameToProvince = new Map()
for (const province of pca) {
  const pName = strip(province.name)
  for (const city of province.children || []) {
    nameToProvince.set(strip(city.name), province.name)
  }
}

const mapping = {}
const missing = []
for (const city of cities) {
  const key = strip(city)
  let province = nameToProvince.get(key)
  if (!province) {
    // 智联城市里有些写作“黔东南”等简称，尝试后缀匹配
    for (const [name, value] of nameToProvince) {
      if (name.startsWith(key) || key.startsWith(name)) {
        province = value
        break
      }
    }
  }
  if (province) {
    mapping[city] = province
  } else {
    missing.push(city)
  }
}

const outDir = 'F:/dsh/AI实训/backend/data-service/src/main/resources/dataset'
mkdirSync(outDir, { recursive: true })
writeFileSync(outDir + '/city-province.json', JSON.stringify(mapping, null, 0), 'utf8')
console.log('mapped', Object.keys(mapping).length, 'missing', missing.length)
if (missing.length) console.log('missing sample', missing.slice(0, 20))
