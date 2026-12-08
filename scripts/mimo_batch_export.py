# -*- coding: utf-8 -*-
"""导出岗位描述为 MiMo Batch 输入（JSONL）。

提示词正文从 docs/prompts/ai-business-prompts.md 的 P1 + P7 小节抽取，与
MimoAiPromptCatalog 的运行时逻辑保持一致；不在脚本里复制提示词。

用法：
  python scripts/mimo_batch_export.py --limit 5 --out logs/mimo-batch-input.jsonl
  python scripts/mimo_batch_export.py --all --out logs/mimo-batch-input.jsonl
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PROMPT_FILE = ROOT / 'docs' / 'prompts' / 'ai-business-prompts.md'
CONTAINER = 'industry-mysql'
DB = 'data_db'
MODEL = 'mimo-v2.6-flash'


def section(text: str, heading: str) -> str | None:
    start = text.find(heading)
    if start < 0:
        return None
    nxt = text.find('\n## ', start + len(heading))
    return text[start:] if nxt < 0 else text[start:nxt]


def load_prompt() -> str:
    if not PROMPT_FILE.is_file():
        raise SystemExit(f'提示词文件不存在：{PROMPT_FILE}')
    text = PROMPT_FILE.read_text(encoding='utf-8')
    p1 = section(text, '## P1')
    p7 = section(text, '## P7')
    if not p1:
        raise SystemExit('提示词文件缺少 P1 小节')
    prompt = p1.strip()
    if p7:
        prompt += '\n\n' + p7.strip()
    return prompt + '\n\n只输出一个 JSON 对象，不要 Markdown 围栏或解释性前后缀。'


def mysql_json_rows(sql: str) -> list[dict]:
    """用 docker exec 里的一次性连接取 JSON 行，避免 PowerShell 管道的编码问题。"""
    proc = subprocess.run(
        ['docker', 'exec', CONTAINER, 'sh', '-c',
         f'mysql -uroot -prootpw --default-character-set=utf8mb4 -N -B -e "{sql}" {DB}'],
        capture_output=True)
    if proc.returncode != 0:
        raise SystemExit('查询失败：' + proc.stderr.decode('utf-8', errors='replace'))
    rows = []
    for line in proc.stdout.decode('utf-8', errors='replace').splitlines():
        line = line.strip()
        if not line or line == 'NULL':
            continue
        try:
            rows.append(json.loads(line))
        except json.JSONDecodeError:
            continue
    return rows


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--limit', type=int, default=5)
    parser.add_argument('--all', action='store_true')
    parser.add_argument('--out', default='logs/mimo-batch-input.jsonl')
    args = parser.parse_args()

    where = "p.status = 'ACTIVE' AND j.description IS NOT NULL AND CHAR_LENGTH(j.description) >= 20"
    limit_clause = '' if args.all else f' LIMIT {max(1, args.limit)}'
    sql = (
        "SELECT JSON_OBJECT('id', p.id, 'job_id', p.job_id, "
        "'title', j.job_name, 'text', j.description, "
        "'enterprise', e.enterprise_name) "
        f"FROM job_posting p JOIN job j ON j.id = p.job_id "
        f"JOIN enterprise e ON e.id = j.enterprise_id "
        f"WHERE {where} ORDER BY p.id{limit_clause}"
    )
    rows = mysql_json_rows(sql)
    if not rows:
        raise SystemExit('没有可导出的岗位描述')

    prompt = load_prompt()
    out = ROOT / args.out
    out.parent.mkdir(parents=True, exist_ok=True)
    with out.open('w', encoding='utf-8', newline='\n') as fh:
        for row in rows:
            payload = {'job_id': row.get('job_id'), 'title': row.get('title'),
                       'text': row.get('text'), 'enterprise': row.get('enterprise')}
            body = {
                'model': MODEL,
                'temperature': 0.2,
                'max_completion_tokens': 1200,
                'response_format': {'type': 'json_object'},
                'messages': [
                    {'role': 'system', 'content': prompt},
                    {'role': 'user', 'content': json.dumps(payload, ensure_ascii=False)},
                ],
            }
            fh.write(json.dumps({
                'custom_id': f"posting-{row['id']}",
                'method': 'POST',
                'url': '/v1/chat/completions',
                'body': body,
            }, ensure_ascii=False) + '\n')
    size = out.stat().st_size
    print(f'导出 {len(rows)} 条 -> {out}（{size} 字节，约 {size/1024/1024:.2f} MB）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
