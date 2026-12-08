# -*- coding: utf-8 -*-
"""查询 MiMo Batch 任务状态，完成后下载结果。

用法：
  python scripts/mimo_batch_fetch.py            # 查状态；完成则下载
  python scripts/mimo_batch_fetch.py --wait     # 每 60s 轮询直到完成/失败（最多 2 小时）
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
STATE = ROOT / 'logs' / 'mimo-batch-state.json'
OUTPUT = ROOT / 'logs' / 'mimo-batch-output.jsonl'
ERRORS = ROOT / 'logs' / 'mimo-batch-errors.jsonl'


def base_url() -> str:
    return os.environ.get('MIMO_BATCH_BASE_URL', 'https://batch-api-cn.xiaomimimo.com/v1').rstrip('/')


def api_key() -> str:
    key = os.environ.get('MIMO_API_KEY', '').strip()
    if not key:
        raise SystemExit('缺少 MIMO_API_KEY，请先在当前终端设置环境变量')
    return key


def get(path: str, raw: bool = False):
    req = urllib.request.Request(base_url() + path, method='GET')
    req.add_header('Authorization', 'Bearer ' + api_key())
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            body = resp.read()
    except urllib.error.HTTPError as ex:
        raise SystemExit(f'HTTP {ex.code}：{ex.read().decode("utf-8", errors="replace")[:500]}')
    return body if raw else json.loads(body.decode('utf-8', errors='replace'))


def download(file_id: str, target: Path) -> int:
    data = get(f'/files/{file_id}/content', raw=True)
    target.write_bytes(data)
    count = sum(1 for line in data.decode('utf-8', errors='replace').splitlines() if line.strip())
    print(f'下载 {file_id} -> {target}（{len(data)} 字节，{count} 行）')
    return count


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--wait', action='store_true')
    parser.add_argument('--interval', type=int, default=60)
    parser.add_argument('--state', default='logs/mimo-batch-state.json')
    args = parser.parse_args()

    state_path = ROOT / args.state
    if not state_path.is_file():
        raise SystemExit(f'找不到任务状态 {state_path}，请先运行 mimo_batch_submit.py')
    state = json.loads(state_path.read_text(encoding='utf-8'))
    batch_id = state['batch_id']

    deadline = time.time() + 2 * 3600
    while True:
        batch = get(f'/batches/{batch_id}')
        status = batch.get('status')
        counts = batch.get('request_counts') or {}
        print(f"状态={status} 完成={counts.get('completed')}/{counts.get('total')} 失败={counts.get('failed')}")
        if status in ('completed', 'failed', 'expired', 'cancelled'):
            break
        if not args.wait:
            print('任务仍在执行；加 --wait 可轮询，或稍后再查')
            return 0
        if time.time() > deadline:
            raise SystemExit('等待超时（2 小时），任务仍在执行')
        time.sleep(args.interval)

    if batch.get('output_file_id'):
        download(batch['output_file_id'], OUTPUT)
        state['output_file_id'] = batch['output_file_id']
    if batch.get('error_file_id'):
        download(batch['error_file_id'], ERRORS)
        state['error_file_id'] = batch['error_file_id']
    state['status'] = status
    state['checked_at'] = time.strftime('%Y-%m-%dT%H:%M:%S%z')
    state_path.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'状态已更新：{state_path.relative_to(ROOT)}')
    if status == 'completed':
        print('下一步：python scripts/mimo_batch_writeback.py（把结果写回 extract_result / job_skill）')
    return 0 if status == 'completed' else 1


if __name__ == '__main__':
    sys.exit(main())
