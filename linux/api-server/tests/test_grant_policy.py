import pathlib,subprocess,unittest
p=pathlib.Path(__file__).resolve().parent.parent/'install/grant-policy.py'
a='`kareta_api_reader`@`localhost`';u='GRANT USAGE ON *.* TO '+a;s='GRANT SELECT ON `kareta_microcore_api`.`public_service` TO '+a;t='GRANT SELECT ON `kareta_microcore_api`.`public_provider` TO '+a
class GrantPolicy(unittest.TestCase):
 def run_policy(self,lines):return subprocess.run(['python3',str(p)],input='\n'.join(lines),text=True,capture_output=True)
 def test_full(self):self.assertEqual((self.run_policy([u,s,t]).returncode,self.run_policy([u,s,t]).stdout),(0,''))
 def test_interrupted(self):self.assertEqual(self.run_policy([u,s]).stdout,'public_provider\n');self.assertEqual(self.run_policy([u]).stdout,'public_service\npublic_provider\n')
 def test_hash(self):self.assertEqual(self.run_policy([u+" IDENTIFIED BY PASSWORD '*"+'1'*40+"'",s,t]).returncode,0)
 def test_reject(self):
  for extra in [s+' WITH GRANT OPTION','GRANT SELECT ON *.* TO '+a,'GRANT ALL PRIVILEGES ON `kareta_microcore_api`.* TO '+a,'GRANT INSERT ON `kareta_microcore_api`.`public_service` TO '+a,'GRANT `admin_role` TO '+a,'GRANT PROXY ON `root`@`localhost` TO '+a,s.replace('localhost','%'),s,u]:
   with self.subTest(extra=extra):
    x=self.run_policy([u,s,t,extra]);self.assertNotEqual(x.returncode,0);self.assertEqual(x.stdout,'');self.assertNotIn(extra,x.stderr)
 def test_missing_usage(self):self.assertNotEqual(self.run_policy([s,t]).returncode,0)
if __name__=='__main__':unittest.main()
