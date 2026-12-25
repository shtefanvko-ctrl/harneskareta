#!/usr/bin/env python3
"""Operator-only preflight+sign, no network or source writes."""
import argparse,importlib.util,json,pathlib,stat,subprocess,sys
def validator(path):
 spec=importlib.util.spec_from_file_location('source_preflight',path)
 m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
def stamp(root,name):
 p=root/name;s=p.lstat()
 if not stat.S_ISREG(s.st_mode) or s.st_nlink!=1 or s.st_mode&0o022:raise ValueError('protected independent snapshot asset required: '+name)
 return(s.st_dev,s.st_ino,s.st_size,s.st_mtime_ns,s.st_ctime_ns,s.st_mode,s.st_nlink)
def main():
 ap=argparse.ArgumentParser();ap.add_argument('node',type=pathlib.Path);ap.add_argument('state',type=pathlib.Path);ap.add_argument('snapshot',type=pathlib.Path);ap.add_argument('generation',type=int)
 ap.add_argument('--validator',type=pathlib.Path,default=pathlib.Path(__file__).with_name('validate-catalog-snapshot.py'))
 a=ap.parse_args();root=a.snapshot
 if not 0<a.generation<=2**63-1:raise ValueError('generation bounds')
 rs=root.lstat()
 if not stat.S_ISDIR(rs.st_mode) or rs.st_mode&0o022:raise ValueError('protected snapshot directory required')
 pre=validator(a.validator)
 pre.require_checkpointed(root)
 names=[x+'.sqlite' for x in pre.DATASETS]+[x+'.sha256' for x in pre.DATASETS]+list(pre.METADATA)+list(pre.ATTRIBUTION)+['osk-overview.png']
 names += [pathlib.Path(x).stem+'.sha256' for x in pre.METADATA if (root/(pathlib.Path(x).stem+'.sha256')).exists()]
 before={n:stamp(root,n) for n in names};report=pre.run(root)
 if {n:stamp(root,n) for n in names}!=before:raise ValueError('snapshot changed during preflight')
 pre.require_checkpointed(root)
 result=subprocess.run([str(a.node.resolve()),'catalog-manifest',str(a.state),str(root),str(a.generation)],capture_output=True,timeout=120)
 if result.returncode!=0:raise ValueError('catalog signing command failed')
 pre.require_checkpointed(root)
 if {n:stamp(root,n) for n in names}!=before:raise ValueError('snapshot changed during signing')
 now=root.lstat()
 if (now.st_dev,now.st_ino)!=(rs.st_dev,rs.st_ino):raise ValueError('snapshot root changed')
 data=dict(x.split('=',1) for x in result.stdout.decode('ascii').splitlines())
 if set(data)!={'owner','manifest','signature'}:raise ValueError('unexpected signed response')
 print(json.dumps({'generation':a.generation,'snapshot':report,'signed':data},ensure_ascii=False))
if __name__=='__main__':
 try:main()
 except(ValueError,OSError,subprocess.SubprocessError) as e:print(str(e),file=sys.stderr);sys.exit(2)
