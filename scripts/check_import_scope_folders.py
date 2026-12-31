#!/usr/bin/env python3
"""Plan ফ১ static gate: "Type Wise" and "Chapter Wise" import folders stay separate.

Fast, no Gradle. It only guards what the compiler cannot: that nobody brings back a folder default that points both screens to the
same folder, that the folder names live in CqScopeSpec only, and that each import screen is wired to its own scope's folder.
"""
import re, sys, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
src = root / 'app/src/main/java/com/questionbank/app'
fails = []
def req(cond, msg):
    if not cond: fails.append(msg)
def read(p): return (src / p).read_text(encoding='utf-8')

folder = read('domain/cqimport/CqImportFolder.kt')
multi = read('domain/cqimport/CqMultiImportFolder.kt')
spec = read('domain/cq/CqScopeSpec.kt')
vm = read('ui/question/CqImportViewModel.kt')
mvm = read('ui/question/CqMultiImportViewModel.kt')
nav = read('ui/navigation/AppNavHost.kt')

# 1) no scope-less folder in main code
main_kt = [p for p in src.rglob('*.kt')]
for p in main_kt:
    t = p.read_text(encoding='utf-8')
    req('defaultFolder(' not in t, f'{p.relative_to(root)}: defaultFolder() must not come back (use CqImportFolder.folderFor(scope))')
req(not re.search(r'folder:\s*File\s*=', folder), 'CqImportFolder.load: the folder parameter must have no default')
req(not re.search(r'base:\s*File\s*=', multi), 'CqMultiImportFolder: base must have no default')
req(not re.search(r'private val folder:\s*File\s*=', vm), 'CqImportViewModel: folder must have no default')
req(not re.search(r'private val base:\s*File\s*=', mvm), 'CqMultiImportViewModel: base must have no default')

# 2) folder names live in CqScopeSpec only
req('"Type Wise"' in spec and '"Chapter Wise"' in spec, 'CqScopeSpec must hold the two folder names')
# (the same words are also UI labels elsewhere; only the import code must not spell a folder name itself)
import_code = list((src / 'domain/cqimport').rglob('*.kt')) + [src / 'ui/question/CqImportViewModel.kt', src / 'ui/question/CqMultiImportViewModel.kt']
for p in import_code:
    t = p.read_text(encoding='utf-8')
    req('"Type Wise"' not in t and '"Chapter Wise"' not in t, f'{p.relative_to(root)}: folder names belong to CqScopeSpec only')
req('fun folderFor(scope: CqScopeSpec' in folder, 'CqImportFolder.folderFor(scope) missing')
req('scope.importFolderName' in folder, 'folderFor must use scope.importFolderName')

# 3) wiring: each screen reads its own scope's folder
def block(marker_start, marker_end):
    i = nav.find(marker_start)
    j = nav.find(marker_end, i) if i >= 0 else -1
    return nav[i:j] if i >= 0 and j >= 0 else ''
single = re.search(r'CqImportViewModel\(\s*repository = questionRepo,.*?\n\s*\)\n', nav, re.S)
req(single and 'folderFor(CqScopeSpec.TYPE)' in single.group(0), 'Type CQ import must use folderFor(CqScopeSpec.TYPE)')
req(single and 'folderFor(CqScopeSpec.CHAPTER)' not in single.group(0), 'Type CQ import must not use the Chapter folder')
multi_vm = re.search(r'CqMultiImportViewModel\(\s*repository = questionRepo,.*?\n\s*\)\n', nav, re.S)
req(multi_vm and 'base = CqImportFolder.folderFor(CqScopeSpec.TYPE)' in multi_vm.group(0), 'Multi Create base must be the Type CQ folder')
chap = re.search(r'CqImportViewModel\(\s*repository = repository,\s*topicId = chapterId,.*?\n\s*\)\n', nav, re.S)
req(chap and 'folderFor(CqScopeSpec.CHAPTER)' in chap.group(0), 'Chapter CQ import must use folderFor(CqScopeSpec.CHAPTER)')
req(chap and 'folderFor(CqScopeSpec.TYPE)' not in chap.group(0), 'Chapter CQ import must not use the Type folder')
req(len(re.findall(r'folderFor\(CqScopeSpec\.(TYPE|CHAPTER)\)', nav)) == 3, 'AppNavHost must call folderFor exactly three times (Type, Multi, Chapter)')

# 4) the app creates only empty folders; it never moves or deletes import files
for name, t in (('CqImportFolder.kt', folder), ('CqMultiImportFolder.kt', multi)):
    for bad in ('.delete(', '.deleteRecursively(', '.renameTo(', '.copyTo(', '.moveTo('):
        req(bad not in t, f'{name}: must not use {bad}')

# 5) plan ফ১-খ: the notice about old files in the import root only looks, and both import screens show it
legacy = read('domain/cqimport/LegacyImportNotice.kt')
for bad in ('.delete(', '.deleteRecursively(', '.renameTo(', '.copyTo(', '.moveTo(', '.writeText(', '.writeBytes(', '.mkdir'):
    req(bad not in legacy, f'LegacyImportNotice.kt: must only look, found {bad}')
req('"Type Wise"' not in legacy and '"Chapter Wise"' not in legacy, 'LegacyImportNotice.kt: folder names belong to CqScopeSpec only')
req('importFolderName' in legacy and 'ROOT_FOLDER_NAME' in legacy, 'LegacyImportNotice must take the folder names from CqScopeSpec and MultiImportNames')
req('LegacyImportNotice.messageFor' in vm and 'val legacyNotice' in vm, 'CqImportViewModel must expose legacyNotice from LegacyImportNotice')
req('LegacyImportNotice.messageFor' in mvm and 'val legacyNotice' in mvm, 'CqMultiImportViewModel must expose legacyNotice from LegacyImportNotice')
req('folder.parentFile' in vm and 'base.parentFile' in mvm, 'the notice must scan the PARENT of the scope folder')
screen = read('ui/question/CqImportPreviewScreen.kt')
mscreen = read('ui/question/CqMultiImportScreen.kt')
req('LegacyImportNoticeBar' in screen and 'viewModel.legacyNotice' in screen, 'CqImportPreviewScreen must show the legacy notice')
req('LegacyImportNoticeBar' in mscreen and 'viewModel.legacyNotice' in mscreen, 'CqMultiImportScreen must show the legacy notice')

# Plan ফ৪: strict (card copy) and soft (import) DAO doors in both scopes, and no crossed wiring.
tdao = read('data/local/dao/TypeCqQuestionDao.kt')
cdao = read('data/local/dao/ChapterCqDataDao.kt')
nav = read('ui/navigation/AppNavHost.kt')
cstore = read('data/repository/cq/ChapterCqQuestionStoreImpl.kt')
req('insertGroupForImport' in tdao and 'soft = true' in tdao, 'Type DAO must keep its soft import door')
req('saveChapterGroupForImport' in cdao and 'ImportConceptCheck.refusal' in cdao, 'Chapter DAO must judge the concept in its soft import door')
req('container.chapterCqImportConceptSaver' in nav and 'PlainCqImportConceptSaver' not in nav, 'the Chapter import route must use the Chapter concept saver')
req('CqScopeSpec.TYPE_CQ}_concept' not in cstore, 'the Chapter store must not make Type concept ids')

if fails:
    print('FAILED: check_import_scope_folders')
    for f in fails: print(' -', f)
    sys.exit(1)
print('OK: check_import_scope_folders')
