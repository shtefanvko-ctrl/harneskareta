#!/usr/bin/env python3
"""Reject Android ARM64 ELF libraries without 16 KiB LOAD segment alignment."""
import pathlib,struct,sys

data=pathlib.Path(sys.argv[1]).read_bytes()
if data[:6]!=b'\x7fELF\x02\x01' or struct.unpack_from('<H',data,18)[0]!=183:
    raise SystemExit('Expected ARM64 little-endian ELF64')
phoff=struct.unpack_from('<Q',data,32)[0]
entsize,count=struct.unpack_from('<HH',data,54)
assert entsize>=56 and count>0 and phoff+entsize*count<=len(data),'Invalid program header table'
loads=0
for i in range(count):
    start=phoff+i*entsize
    typ,flags,offset,vaddr,paddr,filesz,memsz,align=struct.unpack_from('<IIQQQQQQ',data,start)
    if typ!=1:continue
    loads+=1
    if align<16384 or (vaddr-offset)%16384:
        raise SystemExit(f'LOAD segment {i}: 16KiB ELF alignment failed (p_align={align}, offset={offset}, vaddr={vaddr})')
assert loads,'No LOAD segments'
print(f'16KiB ELF alignment PASS ({loads} LOAD segments)')
