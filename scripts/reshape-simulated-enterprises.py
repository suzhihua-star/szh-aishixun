#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""把 SIM-MONTHLY 批次里的 80 家带占位后缀的“启航”企业替换成大量独立企业。

背景：2026-12 的月度补全最初只造了 80 家企业、16 个岗位，导致同一家企业
在 68,650 条招聘需求里反复出现，企业名还带“演示”后缀。这里只动
batch_id=71 / source_id=56 的模拟数据：

1. 生成 19 个城市各 120 家、共 2,280 家企业，名称由“城市+品牌+行业后缀”
   组合而成，不含“演示/模拟/测试”等词；
2. 每家 4 个岗位，共 9,120 个岗位，覆盖原批次的 16 类岗位；
3. 按城市+岗位名把原 49,273 条 posting 映射到新岗位，保持条数、月份、
   薪资、地区、批次和来源不变；
4. 把 27 条挂在旧岗位上的待复核技能行改挂到同城市同岗位的新岗位；
5. 删除旧 1,280 个岗位与 80 家企业，并把来源名里的“演示”去掉，保留
   “模拟”披露。

执行：python scripts/reshape-simulated-enterprises.py --apply
"""

from __future__ import annotations

import csv
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build" / "reshape-sim"
COMPANIES_TSV = BUILD / "companies.tsv"
JOBS_TSV = BUILD / "jobs.tsv"
SQL_FILE = BUILD / "reshape.sql"
CONTAINER = "industry-mysql"
SOURCE_ID = 56
BATCH_ID = 71

MYSQL = [
    "docker", "exec", CONTAINER, "mysql",
    "--default-character-set=utf8mb4", "-uroot", "-prootpw", "-N", "-e",
]

# 每城 120 家，合计 2,280 家；仍是长三角四地。
CITY_PLAN = [
    ("南京", "江苏"), ("苏州", "江苏"), ("无锡", "江苏"), ("常州", "江苏"),
    ("南通", "江苏"), ("扬州", "江苏"), ("徐州", "江苏"), ("盐城", "江苏"),
    ("杭州", "浙江"), ("宁波", "浙江"), ("温州", "浙江"), ("嘉兴", "浙江"),
    ("绍兴", "浙江"), ("金华", "浙江"),
    ("上海", "上海"),
    ("合肥", "安徽"), ("芜湖", "安徽"), ("蚌埠", "安徽"), ("马鞍山", "安徽"),
]
PER_CITY = 120

BRANDS = [
    "云枢", "星澜", "数联", "智远", "恒锐", "博川", "经纬", "知行",
    "启明", "弘毅", "拓维", "汇智", "领航", "辰光", "远望", "新域",
    "同创", "睿达", "华宇", "天成", "沐阳", "青禾", "鹿鸣", "江澜",
    "松果", "磐石", "云帆", "逐日", "微光", "万象",
]
SUFFIXES = ["软件科技", "信息技术", "网络科技", "数据科技", "智能科技", "数字科技"]

JOBS = [
    ("Java开发工程师", "后端开发"),
    ("前端开发工程师", "前端开发"),
    ("后端开发工程师", "后端开发"),
    ("测试工程师", "测试"),
    ("数据分析师", "数据与AI"),
    ("算法工程师", "数据与AI"),
    ("大数据开发工程师", "数据与AI"),
    ("运维工程师", "运维与支持"),
    ("产品经理", "产品与项目"),
    ("UI设计师", "设计"),
    ("嵌入式软件工程师", "嵌入式"),
    ("实施工程师", "运维与支持"),
    ("技术支持工程师", "运维与支持"),
    ("项目经理", "产品与项目"),
    ("全栈工程师", "全栈"),
    ("AI应用开发工程师", "数据与AI"),
]


def run_query(sql: str) -> list[list[str]]:
    out = subprocess.check_output(MYSQL + [sql], stderr=subprocess.DEVNULL)
    return [line.split("\t") for line in out.decode("utf-8").strip().splitlines() if line]


def existing_names() -> set[str]:
    rows = run_query("SELECT enterprise_name FROM data_db.enterprise")
    return {row[0].strip().lower() for row in rows if row}


def build_companies() -> list[tuple[str, str, str, int]]:
    """返回 (企业名, 省, 市, 城市内序号)。名称冲突时换一组品牌/后缀。"""
    taken = existing_names()
    combos = [(brand, suffix) for brand in BRANDS for suffix in SUFFIXES]
    companies: list[tuple[str, str, str, int]] = []
    for city, province in CITY_PLAN:
        for i in range(PER_CITY):
            start = (i * 7) % len(combos)
            for attempt in range(len(combos)):
                brand, suffix = combos[(start + attempt) % len(combos)]
                name = f"{city}{brand}{suffix}有限公司"
                key = name.lower()
                if key not in taken:
                    taken.add(key)
                    companies.append((name, province, city, i))
                    break
            else:
                raise RuntimeError(f"无法为 {city} 生成不重名企业")
    return companies


def build_jobs(companies: list[tuple[str, str, str, int]]) -> list[tuple[str, str, str, str, str, str]]:
    """返回 (企业名, 岗位名, 岗位族, 描述, 省, 市)。"""
    jobs: list[tuple[str, str, str, str, str, str]] = []
    for name, province, city, i in companies:
        for k in range(4):
            job_name, family = JOBS[(i * 3 + k) % len(JOBS)]
            description = (
                f"岗位职责：负责{job_name}相关系统的需求分析、设计、开发与维护；"
                "参与代码评审、单元测试和持续交付。任职要求：具备扎实的专业基础、"
                "良好的沟通能力和团队协作精神。"
            )
            jobs.append((name, job_name, family, description, province, city))
    return jobs


def write_tsv(companies, jobs) -> None:
    BUILD.mkdir(parents=True, exist_ok=True)
    with COMPANIES_TSV.open("w", encoding="utf-8", newline="\n") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        for name, province, city, i in companies:
            scale = "MICRO" if i % 9 == 0 else ("SMALL" if i % 3 else "MEDIUM")
            quality = 72 + (i % 20)
            writer.writerow([name, province, city, scale, quality])
    with JOBS_TSV.open("w", encoding="utf-8", newline="\n") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        for row in jobs:
            writer.writerow(row)


def write_sql() -> None:
    sql = f"""-- 仅重建 SIM-MONTHLY（batch 71）的模拟企业/岗位，不动 posting 条数与月份。
USE data_db;
DROP TABLE IF EXISTS data_db.sim_new_company;
CREATE TABLE data_db.sim_new_company (
  company_name VARCHAR(200) NOT NULL,
  province VARCHAR(20) NOT NULL,
  city VARCHAR(20) NOT NULL,
  scale VARCHAR(20) NOT NULL,
  quality_score DECIMAL(5,2) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

LOAD DATA INFILE '/var/lib/mysql-files/sim-new-companies.tsv'
INTO TABLE data_db.sim_new_company
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\\t'
LINES TERMINATED BY '\\n';

DROP TABLE IF EXISTS data_db.sim_new_job;
CREATE TABLE data_db.sim_new_job (
  company_name VARCHAR(200) NOT NULL,
  job_name VARCHAR(200) NOT NULL,
  job_family VARCHAR(64) NOT NULL,
  description TEXT,
  province VARCHAR(20) NOT NULL,
  city VARCHAR(20) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

LOAD DATA INFILE '/var/lib/mysql-files/sim-new-jobs.tsv'
INTO TABLE data_db.sim_new_job
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\\t'
LINES TERMINATED BY '\\n';

SET @src = {SOURCE_ID};
SET @batch = {BATCH_ID};
SELECT MAX(id) INTO @old_ent_max FROM data_db.enterprise WHERE batch_id = @batch;
SELECT MAX(id) INTO @old_job_max FROM data_db.job WHERE batch_id = @batch;

START TRANSACTION;

INSERT INTO data_db.enterprise
  (enterprise_name, region_province, region_city, industry_code, scale, source_id, batch_id,
   imported_at, imported_by, data_status, quality_score, name_norm)
SELECT company_name, province, city, 'SOFTWARE_IT', scale, @src, @batch,
       NOW(3), 1, 'ACTIVE', quality_score, LOWER(TRIM(company_name))
FROM data_db.sim_new_company;

INSERT INTO data_db.job
  (enterprise_id, job_name, job_name_norm, job_family, description, region_province,
   region_city, source_id, batch_id, imported_at, imported_by, data_status)
SELECT e.id, s.job_name, LOWER(TRIM(s.job_name)), s.job_family, s.description, s.province,
       s.city, @src, @batch, NOW(3), 1, 'ACTIVE'
FROM data_db.sim_new_job s
JOIN data_db.enterprise e
  ON e.name_norm = LOWER(TRIM(s.company_name)) AND e.batch_id = @batch AND e.id > @old_ent_max;

-- 每个 posting 按“城市+岗位名”映射到新岗位；同一组合内轮转，避免集中到单个新岗位。
CREATE TEMPORARY TABLE sim_posting_map AS
SELECT x.posting_id, nj.new_job_id
FROM (
  SELECT p.id AS posting_id, p.region_city, oj.job_name,
         ROW_NUMBER() OVER (PARTITION BY p.region_city, oj.job_name ORDER BY p.id) AS rn
  FROM data_db.job_posting p
  JOIN data_db.job oj ON oj.id = p.job_id
  WHERE p.batch_id = @batch AND oj.id <= @old_job_max
) x
JOIN (
  SELECT j.id AS new_job_id, j.region_city, j.job_name,
         COUNT(*) OVER (PARTITION BY j.region_city, j.job_name) AS cnt,
         ROW_NUMBER() OVER (PARTITION BY j.region_city, j.job_name ORDER BY j.id) AS rn
  FROM data_db.job j
  WHERE j.batch_id = @batch AND j.id > @old_job_max
) nj
  ON nj.region_city = x.region_city AND nj.job_name = x.job_name
 AND nj.rn = MOD(x.rn - 1, nj.cnt) + 1;

UPDATE data_db.job_posting p
JOIN sim_posting_map m ON m.posting_id = p.id
SET p.job_id = m.new_job_id;

-- 旧岗位上的待复核技能行改挂到同城市同岗位的新岗位，保留 PENDING 状态。
CREATE TEMPORARY TABLE sim_job_map AS
SELECT oj.id AS old_job_id,
       (SELECT j.id
        FROM data_db.job j
        WHERE j.batch_id = @batch AND j.id > @old_job_max
          AND j.job_name = oj.job_name AND j.region_city = oj.region_city
        ORDER BY j.id LIMIT 1) AS new_job_id
FROM data_db.job oj
WHERE oj.batch_id = @batch AND oj.id <= @old_job_max;

UPDATE data_db.job_skill js
JOIN sim_job_map m ON m.old_job_id = js.job_id
SET js.job_id = m.new_job_id
WHERE m.new_job_id IS NOT NULL;

DELETE js FROM data_db.job_skill js
JOIN data_db.job j ON j.id = js.job_id
WHERE j.batch_id = @batch AND j.id <= @old_job_max;

DELETE FROM data_db.job WHERE batch_id = @batch AND id <= @old_job_max;
DELETE FROM data_db.enterprise WHERE batch_id = @batch AND id <= @old_ent_max;

UPDATE data_db.data_source
SET source_name = '月度招聘数据连续补全（模拟）',
    compliance_note = '基于公开岗位结构的模拟数据，非真实招聘来源，不代表真实市场；用于补齐 2022-01 至 2026-12 的月度连续性。'
WHERE id = @src;

COMMIT;

SELECT 'enterprise' AS kind, COUNT(*) AS cnt FROM data_db.enterprise WHERE batch_id = @batch
UNION ALL
SELECT 'job', COUNT(*) FROM data_db.job WHERE batch_id = @batch
UNION ALL
SELECT 'posting', COUNT(*) FROM data_db.job_posting WHERE batch_id = @batch
UNION ALL
SELECT 'job_skill', COUNT(*) FROM data_db.job_skill js
  JOIN data_db.job j ON j.id = js.job_id WHERE j.batch_id = @batch;
"""
    SQL_FILE.write_text(sql, encoding="utf-8")


def apply() -> None:
    subprocess.run(["docker", "cp", str(COMPANIES_TSV),
                    f"{CONTAINER}:/var/lib/mysql-files/sim-new-companies.tsv"], check=True)
    subprocess.run(["docker", "cp", str(JOBS_TSV),
                    f"{CONTAINER}:/var/lib/mysql-files/sim-new-jobs.tsv"], check=True)
    subprocess.run(["docker", "exec", "-u", "0", CONTAINER, "chmod", "644",
                    "/var/lib/mysql-files/sim-new-companies.tsv",
                    "/var/lib/mysql-files/sim-new-jobs.tsv"], check=True)
    result = subprocess.run(
        ["docker", "exec", "-i", CONTAINER, "mysql", "--default-character-set=utf8mb4",
         "-uroot", "-prootpw"],
        input=SQL_FILE.read_bytes(), stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        check=False,
    )
    output = result.stdout.decode("utf-8", errors="replace")
    print(output)
    if result.returncode != 0:
        raise SystemExit(f"重建失败，退出码 {result.returncode}")


def main() -> None:
    companies = build_companies()
    jobs = build_jobs(companies)
    write_tsv(companies, jobs)
    write_sql()
    print(f"companies={len(companies)} jobs={len(jobs)}")
    if "--apply" not in sys.argv:
        print("仅生成文件；加 --apply 执行。")
        return
    apply()


if __name__ == "__main__":
    main()
