# -*- coding: utf-8 -*-
"""上传 JSONL 并创建 MiMo Batch 任务。

需要环境变量 MIMO_API_KEY（sk- 开头）。Batch 基础地址默认
https://batch-api-cn.xiaomimimo.com/v1，可用 MIMO_BATCH_BASE_URL 覆盖。

用法：
  $env:MIMO_API_KEY='sk-...'; python scripts/mimo_batch_submit.py --file logs/mimo-batch-input.jsonl
"""

from __future__ import annotations

import argparse
import json
import mimetypes
import os
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from uuid import uuid4

ROOT = Path(__file__).resolve().parent.parent
STATE = ROOT / 'logs' / 'mimo-batch-state.json'


def base_url() -> str:
    return os.environ.get('MIMO_BATCH_BASE_URL', 'https://batch-api-cn.xiaomimimo.com/v1').rstrip('/')


def api_key() -> str:
    key = os.environ.get('MIMO_API_KEY', '').strip()
    if not key:
        raise SystemExit('缺少 MIMO_API_KEY（sk- 开头），请先在当前终端设置环境变量')
    return key


def multipart(fields: dict, file_field: str, file_path: Path) -> tuple[bytes, str]:
    boundary = '----mimo' + uuid4().hex
    parts: list[bytes] = []
    for name, value in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    mime = mimetypes.guess_type(file_path.name)[0] or 'application/octet-stream'
    parts.append(
        f'--{boundary}\r\nContent-Disposition: form-data; name="{file_field}"; filename="{file_path.name}"\r\n'
        f'Content-Type: {mime}\r\n\r\n'.encode())
    parts.append(file_path.read_bytes())
    parts.append(f'\r\n--{boundary}--\r\n'.encode())
    return b''.join(parts), f'multipart/form-data; boundary={boundary}'


def request(path: str, data: bytes | None = None, content_type: str | None = None,
            method: str = 'POST') -> dict:
    req = urllib.request.Request(base_url() + path, data=data, method=method)
    req.add_header('Authorization', 'Bearer ' + api_key())
    if content_type:
        req.add_header('Content-Type', content_type)
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            body = resp.read().decode('utf-8', errors='replace')
    except urllib.error.HTTPError as ex:
        detail = ex.read().decode('utf-8', errors='replace')
        raise SystemExit(f'HTTP {ex.code}：{detail[:500]}')
    except urllib.error.URLError as ex:
        raise SystemExit(f'网络错误：{ex.reason}')
    try:
        return json.loads(body)
    except json.JSONDecodeError:
        raise SystemExit('响应不是 JSON：' + body[:300])


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--file', default='logs/mimo-batch-input.jsonl')
    parser.add_argument('--name', default='')
    parser.add_argument('--window', default='24h', choices=['24h'])
    parser.add_argument('--state', default='logs/mimo-batch-state.json')
    args = parser.parse_args()

    path = ROOT / args.file
    if not path.is_file() or path.stat().st_size == 0:
        raise SystemExit(f'输入文件不存在或为空：{path}')
    key = api_key()
    name = args.name or f'industry-extract-{datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S")}'

    payload, ctype = multipart({'purpose': 'batch'}, 'file', path)
    uploaded = request('/files', payload, ctype)
    file_id = uploaded.get('id')
    print(f"上传成功：{file_id}（{uploaded.get('bytes')} 字节，过期 {uploaded.get('expire_at')}）")

    body = json.dumps({
        'input_file_id': file_id,
        'endpoint': '/v1/chat/completions',
        'completion_window': args.window,
        'name': name,
    }).encode()
    batch = request('/batches', body, 'application/json')
    batch_id = batch.get('id')
    print(f"任务创建：{batch_id} 状态={batch.get('status')} 输入={file_id}")

    state_path = ROOT / args.state
    state_path.parent.mkdir(parents=True, exist_ok=True)
    state_path.write_text(json.dumps({
        'batch_id': batch_id,
        'input_file_id': file_id,
        'output_file_id': batch.get('output_file_id'),
        'name': name,
        'window': args.window,
        'api_key_hint': key[:6] + '...',
        'source_file': args.file,
        'lines': sum(1 for _ in path.open(encoding='utf-8')),
        'created_at': datetime.now(timezone.utc).isoformat(),
    }, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'状态已记录：{state_path.relative_to(ROOT)}；之后可用 mimo_batch_fetch.py 查看/下载')
    return 0


if __name__ == '__main__':
    sys.exit(main())
