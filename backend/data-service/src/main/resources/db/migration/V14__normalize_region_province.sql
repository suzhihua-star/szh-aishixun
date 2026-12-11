-- V14：省级行政区统一为标准全称，修正源数据里“江苏/北京”这类简称，
-- 以及 2024 北京数据被误标成“重庆市”的历史脏数据。
-- 目的：统计、筛选、导出都按同一套省名匹配，不再依赖查询兼容。

-- 1) 城市为北京、省份却被写成重庆市的记录，按城市纠正为北京市。
UPDATE job_posting
SET region_province = '北京市'
WHERE region_city IN ('北京', '北京市')
  AND region_province IN ('北京', '重庆市');

UPDATE job
SET region_province = '北京市'
WHERE region_city IN ('北京', '北京市')
  AND region_province IN ('北京', '重庆市');

UPDATE enterprise
SET region_province = '北京市'
WHERE region_city IN ('北京', '北京市')
  AND region_province IN ('北京', '重庆市');

-- 2) 省级简称统一为标准全称；已带后缀的值不在映射表里，不会被改写。
CREATE TEMPORARY TABLE tmp_province_norm (
    bare_name VARCHAR(32) NOT NULL PRIMARY KEY,
    canonical_name VARCHAR(64) NOT NULL
);

INSERT INTO tmp_province_norm (bare_name, canonical_name) VALUES
('北京', '北京市'),
('天津', '天津市'),
('上海', '上海市'),
('重庆', '重庆市'),
('河北', '河北省'),
('山西', '山西省'),
('辽宁', '辽宁省'),
('吉林', '吉林省'),
('黑龙江', '黑龙江省'),
('江苏', '江苏省'),
('浙江', '浙江省'),
('安徽', '安徽省'),
('福建', '福建省'),
('江西', '江西省'),
('山东', '山东省'),
('河南', '河南省'),
('湖北', '湖北省'),
('湖南', '湖南省'),
('广东', '广东省'),
('海南', '海南省'),
('四川', '四川省'),
('贵州', '贵州省'),
('云南', '云南省'),
('陕西', '陕西省'),
('甘肃', '甘肃省'),
('青海', '青海省'),
('台湾', '台湾省'),
('内蒙古', '内蒙古自治区'),
('广西', '广西壮族自治区'),
('西藏', '西藏自治区'),
('宁夏', '宁夏回族自治区'),
('新疆', '新疆维吾尔自治区'),
('香港', '香港特别行政区'),
('澳门', '澳门特别行政区');

UPDATE job_posting jp
JOIN tmp_province_norm t ON jp.region_province = t.bare_name
SET jp.region_province = t.canonical_name;

UPDATE job j
JOIN tmp_province_norm t ON j.region_province = t.bare_name
SET j.region_province = t.canonical_name;

UPDATE enterprise e
JOIN tmp_province_norm t ON e.region_province = t.bare_name
SET e.region_province = t.canonical_name;

DROP TEMPORARY TABLE tmp_province_norm;

-- 3) 省份口径已变化，旧 READY 快照不再复用；保留记录供审计追溯。
UPDATE stat_snapshot
SET status = 'SUPERSEDED'
WHERE status = 'READY';
