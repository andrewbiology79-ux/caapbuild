#!/usr/bin/env python3
"""v0.2.128 static gate: Part 3A SQL-variable chunking, Chapter delete texts, questionless-stimulus chapter delete."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
src = root / 'app/src/main/java/com/questionbank/app'
dao = (src / 'data/local/dao/ChapterCqDataDao.kt').read_text(encoding='utf-8')
fails = []
def req(cond, msg):
    if not cond: fails.append(msg)

# 1) every group-level query that repeats a list parameter must be reached only through a chunking wrapper
for name in ('imageIdsForQuestionGroupsInChapter', 'editorDraftJsonForGroups', 'deleteEditorDraftsForGroups'):
    req(f'abstract suspend fun {name}Chunk(' in dao, f'{name}Chunk abstract query missing')
    req(f'open suspend fun {name}(' in dao, f'{name} chunking wrapper missing')
    req(not re.search(rf'abstract suspend fun {name}\(', dao), f'{name} must not be a direct unchunked query')

def query_text(decl):
    """SQL of the @Query that sits directly above the given abstract declaration."""
    end = dao.find(decl)
    if end < 0: return None
    start = dao.rfind('@Query("""', 0, end)
    return dao[start:end] if start >= 0 else None

def occurrences(fn, param):
    q = query_text(f'abstract suspend fun {fn}Chunk(')
    return len(re.findall(rf':{param}\b', q)) if q else 10**6
worst_drafts = 11 * 1 + occurrences('editorDraftJsonForGroups', 'stimulusIds') * 100
req(worst_drafts <= 900, f'group draft query may bind {worst_drafts} variables per chunk')
worst_del = 11 + occurrences('deleteEditorDraftsForGroups', 'stimulusIds') * 100
req(worst_del <= 900, f'group draft delete may bind {worst_del} variables per chunk')
dds = query_text('abstract suspend fun deleteDraftsInSubjects(')
per = len(re.findall(r':ids\b', dds)) if dds else 10**6
req(per * 50 <= 900, f'deleteDraftsInSubjects binds {per*50} variables per 50-subject chunk')
req('CHAPTER_CQ_SUBJECT_CASCADE_CHUNK_SIZE = 50' in dao, 'subject cascade chunk size must be 50')
req('requestedIds.chunked(CHAPTER_CQ_SUBJECT_CASCADE_CHUNK_SIZE)' in dao, 'cascade loop must use the shared chunk constant')

# 2) questionless stimulus cleanup inside the empty-chapter delete transaction
body = re.search(r'open suspend fun deleteChapterIfEmpty\(.*?\n    }\n', dao, re.S)
req(body and 'deleteQuestionlessStimuliInChapter(chapterId)' in body.group(0), 'deleteChapterIfEmpty must remove questionless stimuli')
req(body and body.group(0).index('deleteQuestionlessStimuliInChapter') < body.group(0).index('deleteChapterRow'), 'stimulus cleanup must precede chapter row delete')

# 3) Chapter hierarchy list hides the topic level in delete texts
nav = (src / 'ui/navigation/AppNavHost.kt').read_text(encoding='utf-8')
req('hasTopics = false' in nav, 'Chapter CQ subject list must pass hasTopics = false')
logic = (src / 'ui/hierarchy/HierarchyListLogic.kt').read_text(encoding='utf-8')
req(logic.count('hasTopics') >= 6, 'delete text helpers must take hasTopics')

# 4) regression test sources exist
t = (root / 'app/src/androidTest/java/com/questionbank/app/ChapterCqQuestionStoreTest.kt').read_text(encoding='utf-8')
req('deletingTwelveHundredSelectedGroupsSucceedsInOneCall' in t, '1200-group delete test missing')
r = (root / 'app/src/androidTest/java/com/questionbank/app/ChapterCqRepositoryTest.kt').read_text(encoding='utf-8')
req('deletingEmptyChapterAlsoRemovesQuestionlessStimulus' in r, 'questionless stimulus test missing')

# 5) brace balance of touched Kotlin files
for p in ('data/local/dao/ChapterCqDataDao.kt', 'data/repository/ChapterCqRepositoryImpl.kt', 'ui/hierarchy/HierarchyListLogic.kt', 'ui/hierarchy/HierarchyListViewModel.kt'):
    text = (src / p).read_text(encoding='utf-8')
    req(text.count('{') == text.count('}'), f'brace imbalance in {p}')

if fails:
    print('FAIL'); [print(' -', f) for f in fails]; sys.exit(1)
print('PASS: Part 3A static gate')
