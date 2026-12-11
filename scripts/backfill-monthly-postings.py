#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""一次性补齐 2022-01～2026-12 月度招聘数据（模拟数据）。

口径：每个月补到至少 1000 条，已有月份不删除、不覆盖；新增数据挂在独立的
“SIM-MONTHLY / 月度招聘数据连续补全（模拟）”来源与单一批次下，便于整体回滚，
也避免把模拟数据冒充成智联真实来源。企业名由城市+品牌+行业后缀组合生成，
不使用“演示/模拟/测试”等字样，也不复用少数几家企业。

实现方式：生成 TSV -> docker cp 到 MySQL 容器 -> LOAD DATA 到 staging ->
一个事务内写 enterprise / job / job_posting，并同步写 import_batch 记录。
"""

from __future__ import annotations

import calendar
import csv
import hashlib
import subprocess
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build" / "sim-backfill"
TSV = BUILD / "sim-monthly-backfill.tsv"
SQL = BUILD / "sim-monthly-backfill.sql"
CONTAINER = "industry-mysql"
SOURCE_CODE = "SIM-MONTHLY"
SOURCE_NAME = "月度招聘数据连续补全（模拟）"
BATCH_NO = "IMP20261211SIMBACKFILL01"
FILE_NAME = "sim-monthly-backfill-2022-2026.tsv"
START_YEAR, END_YEAR = 2022, 2026
TARGET_PER_MONTH = 1000

MYSQL = [
    "docker", "exec", CONTAINER, "mysql",
    "--default-character-set=utf8mb4", "-uroot", "-prootpw", "-N", "-e",
]

# 城市 -> 省份 -> 企业数；每城 120 家，合计 2,280 家，全部落在长三角四地。
CITY_PLAN = [
    ("南京", "江苏", 120), ("苏州", "江苏", 120), ("无锡", "江苏", 120),
    ("常州", "江苏", 120), ("南通", "江苏", 120), ("扬州", "江苏", 120),
    ("徐州", "江苏", 120), ("盐城", "江苏", 120),
    ("杭州", "浙江", 120), ("宁波", "浙江", 120), ("温州", "浙江", 120),
    ("嘉兴", "浙江", 120), ("绍兴", "浙江", 120), ("金华", "浙江", 120),
    ("上海", "上海", 120),
    ("合肥", "安徽", 120), ("芜湖", "安徽", 120), ("蚌埠", "安徽", 120),
    ("马鞍山", "安徽", 120),
]

# 企业名 = 城市 + 品牌 + 行业后缀；组合空间足够每城 120 家不重名。
BRANDS = [
    "云枢", "星澜", "数联", "智远", "恒锐", "博川", "经纬", "知行",
    "启明", "弘毅", "拓维", "汇智", "领航", "辰光", "远望", "新域",
    "同创", "睿达", "华宇", "天成", "沐阳", "青禾", "鹿鸣", "江澜",
    "松果", "磐石", "云帆", "逐日", "微光", "万象",
]
SUFFIXES = ["软件科技", "信息技术", "网络科技", "数据科技", "智能科技", "数字科技"]

# 岗位、技能关键词、初级分类、基准月薪（元）。
JOBS = [
    ("Java开发工程师", "Java、Spring Boot、MySQL、Redis、微服务", "后端开发", 12000),
    ("前端开发工程师", "Vue 3、TypeScript、ECharts、HTML/CSS", "前端开发", 10000),
    ("后端开发工程师", "Java、Spring Cloud、MySQL、消息队列", "后端开发", 11000),
    ("测试工程师", "功能测试、接口测试、自动化测试、SQL", "测试", 9000),
    ("数据分析师", "SQL、Python、pandas、指标体系、可视化", "数据与AI", 10000),
    ("算法工程师", "机器学习、深度学习、Python、模型评估", "数据与AI", 18000),
    ("大数据开发工程师", "Hadoop、Spark、Flink、数据仓库", "数据与AI", 14000),
    ("运维工程师", "Linux、Docker、Kubernetes、监控告警", "运维与支持", 9000),
    ("产品经理", "需求分析、原型设计、项目管理、数据分析", "产品与项目", 12000),
    ("UI设计师", "Figma、交互设计、视觉规范、组件库", "设计", 8000),
    ("嵌入式软件工程师", "C/C++、RTOS、驱动开发、通信协议", "嵌入式", 11000),
    ("实施工程师", "Linux、数据库、客户培训、项目交付", "运维与支持", 8000),
    ("技术支持工程师", "故障排查、SQL、客户沟通、工单系统", "运维与支持", 7000),
    ("项目经理", "项目计划、风险管理、敏捷协作、交付验收", "产品与项目", 15000),
    ("全栈工程师", "Vue、Java、MySQL、RESTful API", "全栈", 12000),
    ("AI应用开发工程师", "大模型 API、RAG、Prompt、Python", "数据与AI", 16000),
]

EDU = [
    ("BACHELOR", "本科"), ("BACHELOR", "本科"), ("BACHELOR", "本科"),
    ("BACHELOR", "本科"), ("BACHELOR", "本科"), ("BACHELOR", "本科"),
    ("COLLEGE", "大专"), ("COLLEGE", "大专"),
    ("MASTER", "硕士"), ("UNLIMITED", "不限"),
]

EXP = [
    ("应届", 0, 0), ("1-3年", 1, 3), ("1-3年", 1, 3), ("1-3年", 1, 3),
    ("1-3年", 1, 3), ("3-5年", 3, 5), ("3-5年", 3, 5), ("3-5年", 3, 5),
    ("5-10年", 5, 10), ("不限", None, None),
]


def run_query(sql: str) -> list[list[str]]:
    # mysql 会把“命令行密码”警告写到 stderr；不能并进 stdout，否则会被当成查询结果。
    out = subprocess.check_output(MYSQL + [sql], stderr=subprocess.DEVNULL)
    return [line.split("\t") for line in out.decode("utf-8").strip().splitlines() if line]


def existing_counts() -> dict[str, int]:
    rows = run_query(
        "SELECT DATE_FORMAT(publish_date,'%Y-%m'), COUNT(*) FROM data_db.job_posting "
        "WHERE publish_date BETWEEN '2022-01-01' AND '2026-12-31' GROUP BY 1"
    )
    return {row[0]: int(row[1]) for row in rows if len(row) >= 2}


def build_enterprises() -> list[tuple[str, str, str]]:
    """返回 (企业名, 省, 市)；名称由城市+品牌+后缀组合，不复用少数企业。"""
    combos = [(brand, suffix) for brand in BRANDS for suffix in SUFFIXES]
    result: list[tuple[str, str, str]] = []
    for city, province, count in CITY_PLAN:
        for i in range(count):
            start = (i * 7) % len(combos)
            brand, suffix = combos[start]
            result.append((f"{city}{brand}{suffix}有限公司", province, city))
    return result


def month_days(year: int, month: int) -> int:
    return calendar.monthrange(year, month)[1]


def write_tsv() -> tuple[int, int, str]:
    counts = existing_counts()
    enterprises = build_enterprises()
    combo_space = len(enterprises) * 4
    BUILD.mkdir(parents=True, exist_ok=True)

    total = 0
    row_no = 0
    monthly: list[tuple[str, int, int]] = []
    with TSV.open("w", encoding="utf-8", newline="\n") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        for year in range(START_YEAR, END_YEAR + 1):
            for month in range(1, 13):
                key = f"{year:04d}-{month:02d}"
                current = counts.get(key, 0)
                deficit = max(0, TARGET_PER_MONTH - current)
                monthly.append((key, current, deficit))
                for i in range(deficit):
                    combo = total % combo_space
                    ent_index = combo // 4
                    job_slot = combo % 4
                    enterprise = enterprises[ent_index]
                    job = JOBS[(ent_index * 3 + job_slot) % len(JOBS)]
                    day = min(1 + (i % 28), month_days(year, month))
                    publish = date(year, month, day)
                    row_no += 1
                    total += 1

                    factor = {
                        "上海": 1.25, "杭州": 1.12, "南京": 1.10, "苏州": 1.08,
                    }.get(enterprise[2], 1.0)
                    salary_min = int(round(job[3] * factor / 1000.0)) * 1000 + (i % 5) * 500
                    salary_max = salary_min + 5000 + (i % 4) * 1500

                    education, education_raw = EDU[i % len(EDU)]
                    experience_raw, exp_min, exp_max = EXP[i % len(EXP)]
                    job_name, skills, category, _ = job
                    description = (
                        f"岗位职责：负责{job_name}相关系统的需求分析、设计、开发与维护；"
                        f"参与代码评审、单元测试和持续交付。任职要求：熟悉{skills}；"
                        "具备良好的沟通能力和团队协作精神。"
                    )
                    writer.writerow([
                        key, row_no, enterprise[0], job_name, enterprise[1], enterprise[2],
                        publish.isoformat(), description, salary_min, salary_max,
                        education, education_raw, exp_min if exp_min is not None else "\\N",
                        exp_max if exp_max is not None else "\\N", experience_raw,
                        "FULL_TIME", category,
                    ])

    digest = hashlib.sha256(TSV.read_bytes()).hexdigest()
    print(f"TSV: {TSV}  rows={total}  sha256={digest}")
    zero = [item for item in monthly if item[2] > 0]
    print(f"months_to_fill={len(zero)}  total_add={total}")
    print("sample:", zero[:3], "...", zero[-3:])
    return total, row_no, digest


def write_sql(total: int, digest: str) -> None:
    sql = f"""-- 模拟月度补全：单一批次，一次导入。
-- 只新增，不覆盖；重复执行前先检查 import_batch.file_hash。
DROP TABLE IF EXISTS data_db.sim_backfill_staging;
CREATE TABLE data_db.sim_backfill_staging (
  month_code VARCHAR(7) NOT NULL,
  row_no INT NOT NULL,
  enterprise_name VARCHAR(200) NOT NULL,
  job_name VARCHAR(200) NOT NULL,
  province VARCHAR(20) NOT NULL,
  city VARCHAR(20) NOT NULL,
  publish_date DATE NOT NULL,
  description TEXT,
  salary_min INT,
  salary_max INT,
  education VARCHAR(20),
  education_raw VARCHAR(32),
  experience_min INT,
  experience_max INT,
  experience_raw VARCHAR(32),
  posting_type VARCHAR(20),
  job_category VARCHAR(64)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

LOAD DATA INFILE '/var/lib/mysql-files/{FILE_NAME}'
INTO TABLE data_db.sim_backfill_staging
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\\t'
LINES TERMINATED BY '\\n';

START TRANSACTION;

INSERT INTO data_db.data_source
  (source_code, source_name, source_type, authorized, authorization_doc, authorization_date,
   authorized_by, compliance_note, update_freq, status)
VALUES
  ('{SOURCE_CODE}', '{SOURCE_NAME}', 'MANUAL', 1, 'DEMO-SIMULATED-BACKFILL', CURDATE(),
   1, '基于公开岗位结构的模拟数据，非真实招聘来源，不代表真实市场；用于补齐 2022-01 至 2026-12 的月度连续性。',
   'MONTHLY', 'ACTIVE')
ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id);
SET @source_id = LAST_INSERT_ID();
SET @cnt = (SELECT COUNT(*) FROM data_db.sim_backfill_staging);

INSERT INTO data_db.import_batch
  (batch_no, source_id, import_mode, file_name, file_hash, total_rows, success_rows,
   failed_rows, duplicate_rows, status, operator_id, started_at)
VALUES
  ('{BATCH_NO}', @source_id, 'TEMPLATE', '{FILE_NAME}', '{digest}', @cnt, @cnt,
   0, 0, 'IMPORTED', 1, NOW(3));
SET @batch_id = LAST_INSERT_ID();

INSERT INTO data_db.enterprise
  (enterprise_name, region_province, region_city, industry_code, scale, source_id, batch_id,
   imported_at, imported_by, data_status, quality_score, name_norm)
SELECT s.enterprise_name, s.province, s.city, 'SOFTWARE_IT', 'SMALL', @source_id, @batch_id,
       NOW(3), 1, 'ACTIVE', 80.00, LOWER(TRIM(s.enterprise_name))
FROM data_db.sim_backfill_staging s
LEFT JOIN data_db.enterprise e
  ON e.name_norm = LOWER(TRIM(s.enterprise_name)) AND e.source_id = @source_id
WHERE e.id IS NULL
GROUP BY s.enterprise_name, s.province, s.city;

INSERT INTO data_db.job
  (enterprise_id, job_name, job_name_norm, description, region_province, region_city,
   source_id, batch_id, imported_at, imported_by, data_status)
SELECT e.id, s.job_name, LOWER(TRIM(s.job_name)), MAX(s.description), s.province, s.city,
       @source_id, @batch_id, NOW(3), 1, 'ACTIVE'
FROM data_db.sim_backfill_staging s
JOIN data_db.enterprise e
  ON e.name_norm = LOWER(TRIM(s.enterprise_name)) AND e.source_id = @source_id
LEFT JOIN data_db.job j
  ON j.enterprise_id = e.id AND j.job_name_norm = LOWER(TRIM(s.job_name))
WHERE j.id IS NULL
GROUP BY e.id, s.job_name, s.province, s.city;

INSERT INTO data_db.job_posting
  (job_id, external_id, source_id, batch_id, region_province, region_city,
   education, education_raw, experience_min, experience_max, experience_raw,
   posting_type, job_category, salary_min, salary_max, publish_date, publish_year,
   dedupe_key, imported_at, imported_by, import_row_no, status)
SELECT j.id, NULL, @source_id, @batch_id, s.province, s.city,
       s.education, s.education_raw, s.experience_min, s.experience_max, s.experience_raw,
       s.posting_type, s.job_category, s.salary_min, s.salary_max, s.publish_date,
       YEAR(s.publish_date),
       MD5(CONCAT(LOWER(TRIM(s.enterprise_name)), '|', LOWER(TRIM(s.job_name)), '|',
                  LOWER(TRIM(s.city)), '|', DATE_FORMAT(s.publish_date, '%Y-%m-%d'))),
       NOW(3), 1, s.row_no, 'ACTIVE'
FROM data_db.sim_backfill_staging s
JOIN data_db.enterprise e
  ON e.name_norm = LOWER(TRIM(s.enterprise_name)) AND e.source_id = @source_id
JOIN data_db.job j
  ON j.enterprise_id = e.id AND j.job_name_norm = LOWER(TRIM(s.job_name));

UPDATE data_db.import_batch
SET total_rows = @cnt, success_rows = @cnt, failed_rows = 0, duplicate_rows = 0,
    status = 'IMPORTED'
WHERE id = @batch_id;

COMMIT;

SELECT 'batch' AS kind, id, batch_no, status, total_rows, success_rows
FROM data_db.import_batch WHERE id = @batch_id;
"""
    SQL.write_text(sql, encoding="utf-8")
    print(f"SQL: {SQL}")


def apply() -> None:
    existing = run_query(
        f"SELECT id FROM data_db.import_batch WHERE file_hash = "
        f"'{hashlib.sha256(TSV.read_bytes()).hexdigest()}'"
    )
    if existing:
        print(f"跳过：同一文件哈希已有批次 {existing[0][0]}")
        return

    subprocess.run(["docker", "cp", str(TSV), f"{CONTAINER}:/var/lib/mysql-files/{FILE_NAME}"],
                   check=True)
    subprocess.run(["docker", "exec", "-u", "0", CONTAINER, "chmod", "644",
                    f"/var/lib/mysql-files/{FILE_NAME}"], check=True)
    result = subprocess.run(
        ["docker", "exec", "-i", CONTAINER, "mysql", "--default-character-set=utf8mb4",
         "-uroot", "-prootpw"],
        input=SQL.read_bytes(), stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        check=False,
    )
    output = result.stdout.decode("utf-8", errors="replace")
    print(output)
    if result.returncode != 0:
        raise SystemExit(f"导入失败，退出码 {result.returncode}")


def main() -> None:
    total, _, digest = write_tsv()
    if total == 0:
        print("所有月份已达到目标条数，无需补数。")
        return
    write_sql(total, digest)
    if "--apply" not in sys.argv:
        print("仅生成文件；加 --apply 执行导入。")
        return
    apply()


if __name__ == "__main__":
    main()
