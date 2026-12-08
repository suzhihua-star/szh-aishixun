# -*- coding: utf-8 -*-
"""把 MiMo Batch 输出写回 AI 库：extract_task / extract_result + data_db.job_skill。

默认 dry-run：只生成 SQL 文件不执行。加 --apply 才真正写入。

用法：
  python scripts/mimo_batch_writeback.py                    # 生成 logs/mimo-writeback.sql
  python scripts/mimo_batch_writeback.py --apply            # 执行
  python scripts/mimo_batch_writeback.py --file logs/x.jsonl --out logs/y.sql
"""

from __future__ import annotations

import argparse
import hashlib
import json
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONTAINER = 'industry-mysql'
PROMPT_VERSION = 'mimo-extract@1.0.0'
MODEL_FALLBACK = 'mimo-v2.6-flash'

SKILL_TYPES = {'TECH', 'TOOL', 'ENGINEERING', 'DOMAIN', 'GENERAL'}


def q(value) -> str:
    if value is None:
        return 'NULL'
    text = str(value).replace('\\', '\\\\').replace("'", "''")
    return "'" + text + "'"


def num(value, fallback=None):
    try:
        return float(value)
    except (TypeError, ValueError):
        return fallback


def docker_sql_json(sql: str) -> list[dict]:
    proc = subprocess.run(
        ['docker', 'exec', CONTAINER, 'sh', '-c',
         f'mysql -uroot -prootpw --default-character-set=utf8mb4 -N -B -e "{sql}" data_db'],
        capture_output=True)
    if proc.returncode != 0:
        raise SystemExit('查询失败：' + proc.stderr.decode('utf-8', errors='replace'))
    rows = []
    for line in proc.stdout.decode('utf-8', errors='replace').splitlines():
        line = line.strip()
        if line and line != 'NULL':
            try:
                rows.append(json.loads(line))
            except json.JSONDecodeError:
                pass
    return rows


def load_candidates(path: Path) -> tuple[list[dict], int, int]:
    """返回 (解析后的结果, 成功行数, 失败行数)。"""
    results, ok, bad = [], 0, 0
    for line in path.read_text(encoding='utf-8', errors='replace').splitlines():
        line = line.strip()
        if not line:
            continue
        try:
            item = json.loads(line)
        except json.JSONDecodeError:
            bad += 1
            continue
        custom = item.get('custom_id', '')
        posting_id = custom.split('-', 1)[1] if custom.startswith('posting-') else None
        body = (item.get('response') or {}).get('body') or {}
        content = ''
        try:
            content = body['choices'][0]['message']['content']
        except (KeyError, IndexError, TypeError):
            bad += 1
            continue
        try:
            payload = json.loads(content)
        except (json.JSONDecodeError, TypeError):
            bad += 1
            continue
        candidates = payload.get('candidates') or []
        model = body.get('model') or MODEL_FALLBACK
        if not candidates:
            bad += 1
            continue
        results.append({'posting_id': posting_id, 'model': model,
                        'candidates': candidates, 'raw': content})
        ok += 1
    return results, ok, bad


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--file', default='logs/mimo-batch-output.jsonl')
    parser.add_argument('--out', default='logs/mimo-writeback.sql')
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()

    src = ROOT / args.file
    if not src.is_file():
        raise SystemExit(f'找不到结果文件 {src}；先运行 mimo_batch_fetch.py 下载')
    results, ok, bad = load_candidates(src)
    if not results:
        raise SystemExit('结果文件中没有可用的 candidates')

    posting_ids = [r['posting_id'] for r in results if r['posting_id']]
    mapping = {}
    if posting_ids:
        ids = ','.join(posting_ids)
        for row in docker_sql_json(
                f"SELECT JSON_OBJECT('id', p.id, 'job_id', p.job_id) FROM job_posting p WHERE p.id IN ({ids})"):
            mapping[str(row['id'])] = row['job_id']

    task_no = 'MIMO-' + datetime.now().strftime('%Y%m%d%H%M%S')
    total = sum(len(r['candidates']) for r in results)
    lines = [
        '-- MiMo Batch 回写（%s）：%d 条岗位、%d 个候选' % (task_no, len(results), total),
        'SET NAMES utf8mb4;',
        f"INSERT INTO ai_db.extract_task (task_no, task_type, target_scope, model_version, status, "
        f"total_count, processed_count, failed_count, operator_id, started_at, finished_at) VALUES "
        f"({q(task_no)}, 'SKILL_EXTRACT', JSON_OBJECT('source', 'mimo-batch'), {q(MODEL_FALLBACK)}, "
        f"'SUCCEEDED', {len(results)}, {len(results)}, {bad}, 1, NOW(3), NOW(3));",
        'SET @task := LAST_INSERT_ID();',
    ]

    for r in results:
        posting_id = r['posting_id']
        job_id = mapping.get(str(posting_id))
        if not job_id:
            continue
        for c in r['candidates']:
            name = str(c.get('skillName') or c.get('text') or '').strip()[:80]
            if not name:
                continue
            ctype = str(c.get('candidateType') or 'GENERAL').upper()
            if ctype not in SKILL_TYPES:
                ctype = 'GENERAL'
            conf = num(c.get('confidence'), 0.8)
            conf = max(0.0, min(1.0, conf))
            evidence = str(c.get('evidence') or name)[:200]
            code = 'AI-' + hashlib.md5(name.encode('utf-8')).hexdigest()[:10]
            digest = hashlib.sha256((str(posting_id) + evidence + PROMPT_VERSION + r['model']).encode()).hexdigest()
            lines.append(
                "INSERT INTO data_db.skill (skill_code, skill_name, skill_type, category_code, status, source_id, imported_at, imported_by) "
                f"SELECT {q(code)}, {q(name)}, {q(ctype)}, 'GEN', 'ACTIVE', id, NOW(3), 1 FROM data_db.data_source "
                f"WHERE source_code = 'ZL2024' ON DUPLICATE KEY UPDATE skill_name = VALUES(skill_name), skill_type = VALUES(skill_type);")
            lines.append(f"SET @skill := (SELECT id FROM data_db.skill WHERE skill_name = {q(name)} LIMIT 1);")
            lines.append(
                "INSERT INTO ai_db.extract_result (task_id, job_id, posting_id, candidate_text, skill_id, candidate_type, "
                "confidence, field_risk, review_status, model_version, prompt_version, input_hash) VALUES "
                f"(@task, {int(job_id)}, {int(posting_id) if posting_id else 'NULL'}, {q(evidence)}, @skill, {q(ctype)}, "
                f"{conf:.3f}, 'KEY', 'PENDING', {q(r['model'])}, {q(PROMPT_VERSION)}, {q(digest)});")
            lines.append(
                "INSERT INTO data_db.job_skill (job_id, skill_id, posting_id, extract_source, confidence, field_risk, "
                "review_status, model_version) SELECT "
                f"{int(job_id)}, @skill, {int(posting_id) if posting_id else 'NULL'}, 'AI', {conf:.3f}, 'KEY', 'PENDING', "
                f"{q(r['model'])} FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM data_db.job_skill WHERE job_id = {int(job_id)} "
                f"AND skill_id = @skill AND posting_id <=> {int(posting_id) if posting_id else 'NULL'});")

    sql_path = ROOT / args.out
    sql_path.parent.mkdir(parents=True, exist_ok=True)
    sql = '\n'.join(lines) + '\n'
    sql_path.write_text(sql, encoding='utf-8')
    print(f'解析 {ok} 条成功、{bad} 条失败；生成 {sql_path}（{len(sql)} 字节）')
    if not args.apply:
        print('dry-run：加 --apply 执行；执行后可在「待复核」页看到候选')
        return 0

    proc = subprocess.run(
        ['docker', 'exec', '-i', CONTAINER, 'mysql', '-uroot', '-prootpw',
         '--default-character-set=utf8mb4'],
        input=sql.encode('utf-8'), capture_output=True)
    if proc.returncode != 0:
        raise SystemExit('执行失败：' + proc.stderr.decode('utf-8', errors='replace')[:800])
    print(f'执行成功：{task_no}（{len(results)} 条岗位已写入，等待人工复核）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
