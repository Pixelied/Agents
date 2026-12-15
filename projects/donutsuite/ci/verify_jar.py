"""Verify target bytecode, entrypoints and the declared host/private-composite boundary."""
import json
from pathlib import Path
from zipfile import ZipFile

properties={}
for line in Path('gradle.properties').read_text().splitlines():
 key,separator,value=line.partition('=')
 if separator and not key.lstrip().startswith('#'):properties[key.strip()]=value.strip()
expected_version=properties['mod_version']
expected_release=expected_version.removesuffix('-host')

jars=[p for p in Path('build/libs').glob('donutsuite-*.jar') if not p.name.endswith(('-sources.jar','-dev.jar'))]
assert len(jars)==1,f'Expected one output JAR, got {jars}'
with ZipFile(jars[0]) as z:
 assert z.testzip() is None
 names=set(z.namelist());metadata=json.loads(z.read('fabric.mod.json'))
 assert metadata['id']=='donutsuite' and metadata['depends']['minecraft']=='26.3'
 private=metadata['license']=='LicenseRef-Private-Source-Composite'
 if private:
  assert metadata['version']==expected_release or metadata['version'].startswith(expected_release+'-'),f'Expected release {expected_release}, got {metadata["version"]}'
 else:
  assert metadata['version']==expected_version,f'Expected public host {expected_version}, got {metadata["version"]}'
 assert 'fabric-client-gametest' not in metadata.get('entrypoints',{}),'Test entrypoint in distributable'
 assert not any(n.startswith(('com/donutsuite/source/test/','assets/donutsuite_render_test/')) for n in names),'Test fixture in distributable'
 assert not any(n.startswith('com/donutsuite/ui/Source') and 'Test' in n for n in names),'GUI test fixture in distributable'
 assert 'donutsuite-render-tests.mixins.json' not in names,'Test mixin in distributable'
 for group in ('client','modmenu'):
  for entry in metadata['entrypoints'][group]:assert entry.replace('.','/')+'.class' in names,entry
 for name in ('core/ModuleManager','core/MasterModule','core/AtomicJsonStore','core/ModuleProvider','ui/DonutSuiteConfigScreen','ui/ItemSelectionScreen','ui/SettingEditorScreen','ui/PresetsScreen'):
  cls=z.read('com/donutsuite/'+name+'.class');assert cls[:4]==b'\xca\xfe\xba\xbe' and int.from_bytes(cls[6:8],'big')==69
 providers='META-INF/services/com.donutsuite.core.ModuleProvider'
 if private:
  assert providers in names and metadata['mixins'],'Private composite has no actual source providers/hooks'
  for config in metadata['mixins']:
   mixin=json.loads(z.read(config));assert mixin['required'] and mixin['injectors']['defaultRequire']==1
   for name in mixin.get('client',[]):assert mixin['package'].replace('.','/')+'/'+name+'.class' in names,name
 else:
  assert providers not in names and metadata['mixins']==[]
  assert not any(n.startswith(('com/corz/','ru/avdeeeeeva/','assets/corzclient/')) for n in names),'Private source leaked into host'
 print(f'PASS Java25/MC26.3 metadata and {"private source composite" if private else "public host"} boundary: {jars[0]}')
