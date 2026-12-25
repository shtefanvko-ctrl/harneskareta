#!/usr/bin/env python3
"""Resolve one exact Cargo integration-test binary; never glob/select stale file."""
import json, pathlib, sys, os
if len(sys.argv)!=3:raise SystemExit("usage: cargo-jsonl target-dir")
root=pathlib.Path(sys.argv[2]).resolve(strict=True)
paths=set()
for line in pathlib.Path(sys.argv[1]).read_text().splitlines():
    row=json.loads(line)
    if row.get("reason")=="compiler-artifact" and row.get("target",{}).get("name")=="catalog_registry_lan" and row.get("target",{}).get("kind")==["test"] and row.get("profile",{}).get("test") is True and row.get("executable"):
        resolved=pathlib.Path(row["executable"]).resolve(strict=True)
        if not resolved.is_relative_to(root) or not resolved.is_file() or not os.access(resolved,os.X_OK):
            raise SystemExit("test artifact not executable under target")
        paths.add(resolved)
if len(paths)!=1:raise SystemExit("expected exactly one current native registry test target")
print(paths.pop())
