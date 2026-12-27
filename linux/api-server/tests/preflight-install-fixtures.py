from pathlib import Path
import tempfile,subprocess,os,sys
stage=Path(__file__).resolve().parent
src=(Path(sys.argv[1]) if len(sys.argv)==2 else stage.parent/'packaging/preflight-install.sh').read_text()
if len(sys.argv)>2:raise SystemExit('Usage: preflight-install-fixtures.py [script]')
def require(cond,why):
 if not cond:raise RuntimeError(why)
with tempfile.TemporaryDirectory(prefix='kareta-preflight-mock-') as tmp:
 t=Path(tmp);mock=t/'bin';mock.mkdir();pkg=t/'mock.deb';pkg.write_bytes(b'not a real package')
 marker=t/'mysql-8.0';script=t/'preflight.sh';script.write_text(src.replace('/var/lib/mysql-8.0',str(marker)))
 require(src.count('/var/lib/mysql-8.0')==2,'unexpected marker source')
 (mock/'dpkg-deb').write_text('#!/bin/bash\n[[ "$1" == -f ]] || exit 99\ncase "$3" in Package) echo "${PACKAGE:-kareta-microcore}";; Architecture) echo "${PACKAGE_ARCH:-amd64}";; *) exit 99;;esac\n')
 (mock/'dpkg').write_text('#!/bin/bash\ncase "$1" in --audit) printf "%s" "$AUDIT";; --print-architecture) echo "${HOST_ARCH:-amd64}";; *) exit 99;;esac\n')
 (mock/'dpkg-query').write_text('#!/bin/bash\n[[ "$1" == -W && "$#" == 2 ]] || exit 99\nprintf "%s\\n" "$INVENTORY"\nexit "$INVENTORY_EXIT"\n')
 (mock/'df').write_text('#!/bin/bash\ncase "$1 $2" in "-Pk /usr") v="$FREE_U";; "-Pk /var") v="$FREE_V";; "-Pi /usr") v="$INODES_U";; "-Pi /var") v="$INODES_V";; *) exit 99;;esac\n[[ "$v" != fail ]] || exit 1\nprintf "Filesystem Total Used Available Use%% Mounted\nmock 10000000 0 %s 0%% mock\n" "$v"\n[[ "$v" != multi ]] || echo extra\n')
 (mock/'stat').write_text('#!/bin/bash\n[[ "$1 $2" == "-c %d" ]] || exit 99\ncase "$3" in /usr) v="$DEV_U";; /var) v="$DEV_V";; *) exit 99;;esac\n[[ "$v" != fail ]] || exit 1\necho "$v"\n')
 (mock/'apt-get').write_text('#!/bin/bash\n[[ "$1 $2 $3" == "-s --no-remove install" && "$#" == 4 ]] || exit 99\nprintf "simulation\n" > "$TRACE"\nprintf "%s\n" "$PLAN"\nexit "$PLAN_EXIT"\n')
 for f in mock.iterdir():f.chmod(0o755)
 base=dict(os.environ,PATH=str(mock)+':'+os.environ['PATH'],PACKAGE='kareta-microcore',PACKAGE_ARCH='amd64',HOST_ARCH='amd64',AUDIT='',INVENTORY='base-files\tinstalled',INVENTORY_EXIT='0',FREE_U='4000000',FREE_V='4000000',INODES_U='4000',INODES_V='4000',DEV_U='7',DEV_V='7',PLAN='Inst kareta-microcore (candidate)',PLAN_EXIT='0',TRACE=str(t/'trace'))
 cases=[
 ('shared exact boundary',{},True,True,'Preflight only'),
 ('split exact boundary',dict(DEV_V='9',FREE_U='2000000',FREE_V='2000000',INODES_U='2000',INODES_V='2000'),True,True,'Preflight only'),
 ('wrong package',{'PACKAGE':'other'},False,False,'Unexpected package'),
 ('foreign arch',{'HOST_ARCH':'arm64'},False,False,'Require an amd64'),
 ('wrong package arch',{'PACKAGE_ARCH':'arm64'},False,False,'Require an amd64'),
 ('dpkg audit',{'AUDIT':'pending'},False,False,'pending repairs'),
 ('low bytes',{'FREE_U':'3999999'},False,False,'4 GB'),
 ('low bytes other shared view',{'FREE_V':'3999999'},False,False,'4 GB'),
 ('low inodes shared',{'INODES_V':'3999'},False,False,'4000 free inodes'),
 ('low inodes split',{'DEV_V':'9','INODES_V':'1999'},False,False,'2000 free inodes'),
 ('bad df numeric',{'INODES_U':'NaN'},False,False,'Cannot confirm disk'),
 ('bad df too long',{'FREE_U':'9999999999999999'},False,False,'Cannot confirm disk'),
 ('df failed',{'FREE_V':'fail'},False,False,'Cannot confirm disk'),
 ('df ambiguous',{'FREE_V':'multi'},False,False,'Cannot confirm disk'),
 ('stat failed',{'DEV_U':'fail'},False,False,'Cannot confirm filesystem'),
 ('stat bad',{'DEV_U':'/bad'},False,False,'Invalid filesystem'),
 ('APT removal',{'PLAN':'Remv mysql-server'},False,True,'APT plans removal'),
 ('APT failure',{'PLAN':'cannot resolve','PLAN_EXIT':'100'},False,True,'APT simulation failed'),
 ('fresh engine install',{'PLAN':'Inst mysql-server-8.0 (8.0)\nConf mysql-server-8.0 (8.0)'},True,True,'Preflight only'),
 ('existing mysql no engine changes',{'INVENTORY':'mysql-server-8.0:amd64\tinstalled'},True,True,'Preflight only'),
 ('existing mysql upgrade',{'INVENTORY':'mysql-server-8.0:amd64\tinstalled','PLAN':'Inst mysql-server-core-8.0 [8.0] (8.1)'},False,True,'change an installed database engine'),
 ('existing MariaDB reconfigure',{'INVENTORY':'mariadb-server\tinstalled','PLAN':'Conf mariadb-server:amd64 (11.4)'},False,True,'change an installed database engine'),
 ('existing mysql new MariaDB',{'INVENTORY':'mysql-server\tinstalled','PLAN':'Inst mariadb-server (11.4)'},False,True,'change an installed database engine'),
 ('residual config is not installed engine',{'INVENTORY':'mysql-server-8.0\tconfig-files','PLAN':'Inst mariadb-server (11.4)'},True,True,'Preflight only'),
 ('inventory command fails',{'INVENTORY_EXIT':'1'},False,False,'Cannot confirm installed database'),
 ('inventory malformed',{'INVENTORY':'mysql-server installed'},False,False,'Cannot confirm installed database'),
 ('inventory unknown status',{'INVENTORY':'mysql-server\tunknown'},False,False,'Cannot confirm installed database'),
 ('inventory empty',{'INVENTORY':''},False,False,'Cannot confirm installed database')]
 trace=t/'trace'
 for label,env,ok,apt,msg in cases:
  trace.unlink(missing_ok=True)
  p=subprocess.run(['bash',str(script),str(pkg)],env=base|env,capture_output=True,text=True)
  require((p.returncode==0)==ok,(label,p.returncode,p.stderr,p.stdout))
  require(trace.exists()==apt,(label,'APT unexpected'))
  require(msg in p.stderr+p.stdout,(label,'wrong message',p.stderr+p.stdout))
  if label=='APT failure':require('cannot resolve' in p.stderr,'diagnostic lost')
  print('PASS',label)
 for kind in ('dir','symlink'):
  if kind=='dir':marker.mkdir()
  else:marker.symlink_to(t/'missing')
  trace.unlink(missing_ok=True)
  p=subprocess.run(['bash',str(script),str(pkg)],env=base,capture_output=True,text=True)
  require(p.returncode!=0 and not trace.exists() and 'Previous MySQL data directory' in p.stderr,'marker unsafe')
  if kind=='dir':marker.rmdir()
  else:marker.unlink()
  print('PASS marker',kind)
 print('PASS 30 cases, mock read-only simulation only; no real apt/dpkg or system mutation.')
