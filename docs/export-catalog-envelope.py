#!/usr/bin/env python3
"""Operator-only public envelope export, not trust verification.
Input must be the successful preflight+sign JSON; the Linux node verifies again.
Never overwrite an existing envelope or touch private identity.
"""
import argparse, json, os, pathlib, re, tempfile
def main():
    ap=argparse.ArgumentParser();ap.add_argument('report',type=pathlib.Path);ap.add_argument('output',type=pathlib.Path);a=ap.parse_args()
    if not a.report.is_file() or a.report.is_symlink() or not 0<a.report.stat().st_size<=65536:
        raise ValueError('invalid operator report')
    r=json.loads(a.report.read_bytes());v=r['signed']
    if set(v)!={'owner','manifest','signature'} or r['snapshot']['databases']!=19 or r['snapshot']['companions']!=9:
        raise ValueError('complete operator report required')
    for k,n in [('owner',64),('signature',128)]:
        if not isinstance(v[k],str) or len(v[k])!=n or not re.fullmatch('[0-9a-f]+',v[k]):
            raise ValueError('invalid signed '+k)
    raw=v['manifest']
    if not isinstance(raw,str) or len(raw)%2 or not 0<len(raw)<=16384 or not re.fullmatch('[0-9a-f]+',raw):
        raise ValueError('invalid manifest encoding')
    payload=bytes.fromhex(raw);domain=b'microcore:catalog-manifest:v1\0'
    if not payload.startswith(domain) or len(payload)<len(domain)+9:
        raise ValueError('invalid manifest domain')
    g=int.from_bytes(payload[len(domain):len(domain)+8],'big')
    if g!=r['generation'] or not 0<g<=2**63-1 or payload[len(domain)+8]!=28:
        raise ValueError('invalid generation/coverage')
    target=a.output;root=target.parent
    if not root.is_dir() or root.is_symlink():raise ValueError('invalid output directory')
    fd,temp=tempfile.mkstemp(prefix='.catalog-envelope-',dir=root)
    try:
        with os.fdopen(fd,'wb') as f:
            f.write(('owner='+v['owner']+'\nmanifest='+raw+'\nsignature='+v['signature']+'\n').encode('ascii'))
            f.flush();os.fsync(f.fileno())
        # Atomic create only: link then unlink private temp, not replace previously issued envelope.
        os.link(temp,target,follow_symlinks=False);os.unlink(temp);temp=None
        d=os.open(root,os.O_DIRECTORY|os.O_RDONLY|os.O_NOFOLLOW);os.fsync(d);os.close(d)
    finally:
        if temp is not None:os.unlink(temp)
    print('Public signed envelope exported; verify signature and source again before serving.')
if __name__=='__main__':main()
