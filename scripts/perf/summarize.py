"""Condenses scripts/perf/out/explain.txt to one block per query: execution time, sequential
scans (with rows read) and foreign-key trigger times. Usage: python summarize.py [explain.txt]"""
import re
import sys
from pathlib import Path

path = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent / 'out' / 'explain.txt')
heading = None
items: list[str] = []


def flush():
    if heading:
        print(heading)
        for item in items:
            print('   ' + item)


for line in path.read_text(encoding='utf-8').splitlines():
    text = line.strip()
    if text.startswith('### '):
        flush()
        heading, items = text[4:], []
        continue
    seq = re.search(r'Seq Scan on (\w+).*?actual time=[\d.]+\.\.([\d.]+) rows=(\d+) loops=(\d+)', text)
    if seq:
        items.append(f'SEQ SCAN {seq.group(1)}: {seq.group(3)} rows x {seq.group(4)} loops, {seq.group(2)} ms')
        continue
    removed = re.search(r'Rows Removed by Filter: (\d+)', text)
    if removed and items and items[-1].startswith('SEQ SCAN') and 'filtered' not in items[-1]:
        items[-1] += f', {removed.group(1)} filtered out'
        continue
    trigger = re.match(r'Trigger for constraint (\w+)(?: on (\w+))?: time=([\d.]+) calls=(\d+)', text)
    if trigger and float(trigger.group(3)) >= 1:
        items.append(f'FK {trigger.group(1)}: {trigger.group(3)} ms, {trigger.group(4)} calls')
        continue
    total = re.match(r'Execution Time: ([\d.]+) ms', text)
    if total:
        items.append(f'total {total.group(1)} ms')
flush()
