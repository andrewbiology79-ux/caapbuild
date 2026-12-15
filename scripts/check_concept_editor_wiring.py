#!/usr/bin/env python3
"""Static gate for the concept editor wiring (plan step C3-kha onwards). No Gradle, no Kotlin compiler: text checks only.

It guards the mistakes that a compile cannot see:
  * the Type CQ editor route must hand the editor ONLY Type CQ repositories, the Chapter CQ route ONLY Chapter CQ ones
    (a mix-up would save a Type concept into the Chapter tables, or the other way round);
  * both editor routes hide the bottom bar;
  * both concept windows open the editor and read again after a save;
  * the editor screen asks before leaving with unsaved changes, writes the draft when it stops, and never pops by itself
    (the only way out is through `finished`, so it cannot pop twice).
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main/java/com/questionbank/app"
failures = []


def fail(msg):
    failures.append(msg)


def read(rel):
    p = MAIN / rel
    if not p.is_file():
        fail(f"missing file: {p.relative_to(ROOT)}")
        return ""
    return p.read_text(encoding="utf-8")


def block(code, route_marker):
    """Text of one composable(...) block: from its route line to the next composable( call (or end of file)."""
    start = code.find(route_marker)
    if start < 0:
        fail(f"AppNavHost has no composable for {route_marker}")
        return ""
    nxt = code.find("composable(", start + len(route_marker))
    return code[start: nxt if nxt > 0 else len(code)]


nav = read("ui/navigation/AppNavHost.kt")
helpers = read("ui/navigation/ConceptNavHelpers.kt")
screen = read("ui/concept/ConceptEditorScreen.kt")
window_vm = read("ui/concept/ConceptWindowViewModel.kt")
window_screen = read("ui/concept/ConceptWindowScreen.kt")

# 1. Routes exist, with the expected shape, in both scopes.
for const, shape in (
    ("QUESTION_CONCEPT_EDIT", "type_cq/topics/{topicId}/questions/concept/{groupKey}/edit"),
    ("CHAPTER_CQ_CONCEPT_EDIT", "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concept/{groupKey}/edit"),
):
    if f'const val {const} = "{shape}"' not in nav:
        fail(f"Routes.{const} is missing or has a different shape (expected {shape})")
    if f"Routes.{const}" not in re.sub(r"const val .*", "", nav):
        fail(f"Routes.{const} is never used")

# 2. The bottom bar is hidden on both editor routes.
bar = re.search(r"val showBottomBar = .*", nav)
if not bar:
    fail("showBottomBar line not found")
else:
    for const in ("QUESTION_CONCEPT_EDIT", "CHAPTER_CQ_CONCEPT_EDIT", "QUESTION_CONCEPT", "CHAPTER_CQ_CONCEPT"):
        if not re.search(rf"Routes\.{const}\b(?!_)", bar.group(0)):
            fail(f"showBottomBar does not hide the bottom bar on Routes.{const}")

# 3. Scope isolation of the editor routes.
type_edit = block(nav, "route = Routes.QUESTION_CONCEPT_EDIT")
chapter_edit = block(nav, "route = Routes.CHAPTER_CQ_CONCEPT_EDIT")
for name, text, want, forbid in (
    ("Type CQ editor route", type_edit, ("typeCqConcepts", "typeCqConceptDrafts"), ("chapterCq",)),
    ("Chapter CQ editor route", chapter_edit, ("chapterCqConcepts", "chapterCqConceptDrafts"), ("typeCq",)),
):
    for w in want:
        if f"container.{w}" not in text:
            fail(f"{name} does not use container.{w}")
    for f in forbid:
        if f"container.{f}" in text:
            fail(f"{name} touches container.{f}*: scopes must not mix")
    if "container.appScope" not in text:
        fail(f"{name} does not give the editor container.appScope as its draft scope")
    if "finishConceptEditor(navController)" not in text:
        fail(f"{name} does not leave through finishConceptEditor")

# 4. Both concept windows open the editor and refresh after a save.
type_win = block(nav, "route = Routes.QUESTION_CONCEPT,")
chapter_win = block(nav, "route = Routes.CHAPTER_CQ_CONCEPT,")
for name, text, edit_fn in (
    ("Type CQ concept window", type_win, "Routes.questionConceptEdit("),
    ("Chapter CQ concept window", chapter_win, "Routes.chapterCqConceptEdit("),
):
    if "ConceptWindowRefreshOnSave(entry, vm)" not in text:
        fail(f"{name} does not read the concept again after a save")
    if edit_fn not in text:
        fail(f"{name} does not open the editor ({edit_fn}...)")
    if "onAdd =" not in text or "onEdit =" not in text:
        fail(f"{name} does not pass onAdd / onEdit")

# 5. The saved-state flag handshake.
if "CONCEPT_CHANGED_KEY" not in helpers or "viewModel.refresh()" not in helpers:
    fail("ConceptNavHelpers must set and consume CONCEPT_CHANGED_KEY and call refresh()")
if not re.search(r"fun refresh\(\)", window_vm):
    fail("ConceptWindowViewModel.refresh() is missing")
if "load = ConceptEditorLoad" in window_vm:
    fail("ConceptWindowViewModel must not use the editor's load state")

# 6. Editor screen safety.
if "BackHandler(enabled = needsAsk)" not in screen:
    fail("ConceptEditorScreen must ask before leaving with unsaved changes (BackHandler(enabled = needsAsk))")
if "Lifecycle.Event.ON_STOP" not in screen or "flushDraft()" not in screen:
    fail("ConceptEditorScreen must write the last typing to the draft when it stops (ON_STOP -> flushDraft)")
if "popBackStack" in screen or "NavController" in screen:
    fail("ConceptEditorScreen must not navigate by itself: leaving goes through onBack / onSaved only")
if len(re.findall(r"onSaved\(\)", screen)) != 1 or len(re.findall(r"onBack\(\)", screen)) < 1:
    fail("ConceptEditorScreen must call onSaved() in exactly one place")
if "viewModel.finished" not in screen:
    fail("ConceptEditorScreen must leave only when viewModel.finished is set")

# 7. A concept window still works without the editor (the callbacks have defaults).
if not re.search(r"onAdd: \(\) -> Unit = \{\}", window_screen) or not re.search(r"onEdit: \(\) -> Unit = \{\}", window_screen):
    fail("ConceptWindowScreen onAdd / onEdit must keep default values (older tests call it without them)")

# 8. androidTest imports that do not exist (a compile error CI found in C3-khô): onAllNodes / onNode / onAllNodes are
# methods of the compose rule (composeRule.onAllNodes(...)), never top-level imports.
ANDROID_TEST = ROOT / "app/src/androidTest"
bad_imports = ("androidx.compose.ui.test.onAllNodes", "androidx.compose.ui.test.onNode")
if ANDROID_TEST.is_dir():
    for f in ANDROID_TEST.rglob("*.kt"):
        for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if line.strip() in tuple("import " + b for b in bad_imports):
                fail(f"{f.relative_to(ROOT)}:{n} imports a name that does not exist top-level: {line.strip()}")

# 9. Picture safety of concept drafts (step C3-গ-ক): a picture that only an unsaved concept draft holds must count as used,
# both concept draft stores must hand released pictures back for cleanup, and a Type CQ card delete removes its concept draft.
resolver = read("media/recovery/ImageReferenceResolver.kt")
if "conceptDraftPrefix()" not in resolver or "ConceptEditorDraftCodec" not in resolver:
    fail("ImageReferenceResolver must count the pictures of concept drafts (conceptDraftPrefix + ConceptEditorDraftCodec)")
container = read("AppContainer.kt")
if container.count("releaseDraftImages = conceptDraftImageRelease(") != 2:
    fail("AppContainer must wire releaseDraftImages = conceptDraftImageRelease(...) for BOTH concept draft stores")
if "conceptDraftImageRelease(ImageScope.TYPE_CQ)" not in container or "conceptDraftImageRelease(ImageScope.CHAPTER_CQ)" not in container:
    fail("AppContainer: the Type CQ concept drafts must release into ImageScope.TYPE_CQ and the Chapter CQ ones into ImageScope.CHAPTER_CQ")
type_dao = read("data/local/dao/TypeCqQuestionDao.kt")
for fn in ("deleteQuestionGroups", "deleteGroup"):
    m = re.search(r"open suspend fun " + fn + r"\(.*?\n    }\n", type_dao, re.S)
    if not m or 'deleteConceptDraft("s-' not in m.group(0) or 'deleteConceptDraft("q-' not in m.group(0):
        fail(f"TypeCqQuestionDao.{fn} must remove the concept draft of a stimulus card (s-) and of a stand-alone question (q-) inside its transaction")

# 10. Pictures in the editor (step C3-গ-খ): each editor route gives the ViewModel an importer and a dropper of ITS OWN scope only
# (a Type concept picture stored in the Chapter catalogue, or the other way round, would break the picture references).
for name, text, own, other in (
    ("Type CQ concept editor route", block(nav, "route = Routes.QUESTION_CONCEPT_EDIT,"), "ImageScope.TYPE_CQ", "ImageScope.CHAPTER_CQ"),
    ("Chapter CQ concept editor route", block(nav, "route = Routes.CHAPTER_CQ_CONCEPT_EDIT,"), "ImageScope.CHAPTER_CQ", "ImageScope.TYPE_CQ"),
):
    if "importImage =" not in text or "dropImage =" not in text:
        fail(f"{name} must give the editor importImage and dropImage")
    if own not in text:
        fail(f"{name} must import and drop pictures in {own}")
    if other in text:
        fail(f"{name} must not use {other}")
vm_code = read("ui/concept/ConceptEditorViewModel.kt")
# 11. Every concept window and editor route shows pictures from its own scope only.
for route, own, other in (
    ("QUESTION_CONCEPT", "TYPE_CQ", "CHAPTER_CQ"),
    ("CHAPTER_CQ_CONCEPT", "CHAPTER_CQ", "TYPE_CQ"),
):
    for marker in (f"route = Routes.{route},", f"route = Routes.{route}_EDIT,"):
        text = block(nav, marker)
        if f"ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.{own})" not in text:
            fail(f"{marker} must give the screen ConceptImages of ImageScope.{own}")
        if f"ImageScope.{other}" in text:
            fail(f"{marker} must not use ImageScope.{other}")

# 12. Each category management page gets only its own scope's repository.
for const, own, other in (
    ("TYPE_CONCEPT_CATEGORIES", "container.typeCqConcepts", "container.chapterCqConcepts"),
    ("CHAPTER_CONCEPT_CATEGORIES", "container.chapterCqConcepts", "container.typeCqConcepts"),
):
    text = block(nav, f"composable(Routes.{const})")
    if own not in text or other in text:
        fail(f"Routes.{const} must use only {own}")

# 13. The all-concepts page queries (step C4-ka): each scope's DAO reads only its OWN tables, and a Type query never names a
# Chapter table (or the other way round). The text of each query is the @Query(...) block just above its function.
for dao_file, own, other in (
    ("data/local/dao/TypeCqConceptDao.kt", "type_cq_", "chapter_cq_"),
    ("data/local/dao/ChapterCqConceptDao.kt", "chapter_cq_", "type_cq_"),
):
    dao_text = read(dao_file)
    for fn in ("observeCardOrder", "observePageRows"):
        m = re.search(r"@Query\((.*?)\)\s*abstract fun " + fn + r"\(", dao_text, re.S)
        if not m:
            fail(f"{dao_file} has no @Query above {fn}")
            continue
        if own not in m.group(1):
            fail(f"{dao_file}: {fn} must read {own}* tables")
        if other in m.group(1):
            fail(f"{dao_file}: {fn} must not read {other}* tables")
repo_text = read("domain/repository/ConceptRepository.kt")
store_text = read("data/repository/ConceptStores.kt")
if "fun observePage(" not in repo_text or store_text.count("override fun observePageRows(") != 2 or store_text.count("override fun observeCardOrder(") != 2:
    fail("ConceptRepository.observePage and both stores' observePageRows / observeCardOrder must exist")

# 14. The all-concepts page (step C4-kha): each scope's page route reads only its OWN repository and pictures, opens the full
# card of its OWN scope, hides the bottom bar, and the list menu option is wired in both list routes.
for route, own_repo, other_repo, own_scope, other_scope, detail in (
    ("QUESTION_CONCEPTS", "container.typeCqConcepts", "container.chapterCqConcepts", "TYPE_CQ", "CHAPTER_CQ", "listFocus.request(topicId, groupKey)"),
    ("CHAPTER_CQ_CONCEPTS", "container.chapterCqConcepts", "container.typeCqConcepts", "CHAPTER_CQ", "TYPE_CQ", "listFocus.request(chapterId, groupKey)"),
):
    text = block(nav, f"route = Routes.{route},")
    if "ConceptPageViewModel(" not in text or own_repo not in text:
        fail(f"Routes.{route} must build ConceptPageViewModel with {own_repo}")
    if other_repo in text:
        fail(f"Routes.{route} must not use {other_repo}")
    if f"ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.{own_scope})" not in text:
        fail(f"Routes.{route} must give the page ConceptImages of ImageScope.{own_scope}")
    if f"ImageScope.{other_scope}" in text:
        fail(f"Routes.{route} must not use ImageScope.{other_scope}")
    if detail not in text:
        fail(f"Routes.{route} must send the person back to its own question list scrolled to the card with {detail}")
    if f"currentRoute != Routes.{route}" not in nav:
        fail(f"the bottom bar must be hidden on Routes.{route}")
for list_route, helper in (("QUESTIONS", "Routes.questionConcepts("), ("CHAPTER_CQ_QUESTIONS", "Routes.chapterCqConcepts(")):
    text = block(nav, f"route = Routes.{list_route},")
    if "onAllConcepts" not in text or helper not in text:
        fail(f"the question list route Routes.{list_route} must pass onAllConcepts = navigate({helper}...)")
for spec in ("CqScopeSpec.kt",):
    if read("domain/cq/" + spec).count('"concepts"') != 2:
        fail("CqScopeSpec: both scopes must list the \"concepts\" menu action")
menu = read("ui/question/TypeCqHeaderMenu.kt")
if "ALL_CONCEPTS_MENU_INDEX -> onAllConcepts" not in menu or '"সব কনসেপ্ট দেখুন"' not in menu:
    fail("TypeCqHeaderMenu must list \"সব কনসেপ্ট দেখুন\" and call onAllConcepts for it")
page_vm = read("ui/concept/ConceptPageViewModel.kt")
if "repository.observePage(containerId)" not in page_vm or "keepOnly(" not in page_vm:
    fail("ConceptPageViewModel must follow repository.observePage(containerId) and drop vanished rows from the open set (keepOnly)")
page_screen = read("ui/concept/ConceptPageScreen.kt")
if "ConceptPageList.flatten(" not in page_screen or "items(rows, key" not in page_screen:
    fail("ConceptPageScreen must draw the flat lazy list from ConceptPageList.flatten with stable keys")

# 15. The Profile concept window's filter (step C5-ka): pure domain code (no Android, database, UI or question-category type),
# the two sides never share a filter value, and one in-memory holder lives in AppContainer.
filter_code = read("domain/concept/ConceptFilter.kt")
memory_code = read("domain/concept/ConceptFilterMemory.kt")
for name, code in (("ConceptFilter.kt", filter_code), ("ConceptFilterMemory.kt", memory_code)):
    for banned in ("import android.", "import androidx.", "import com.questionbank.app.data.", "import com.questionbank.app.ui.", "QuestionCategor"):
        if banned in code:
            fail(f"domain/concept/{name} must stay pure domain code (found {banned!r})")
for needed in ("fun withScope(", "fun withSubject(", "fun withChapter(", "fun withTopic(", "fun withCategory(", "fun reconcile(", "fun applyCategory("):
    if needed not in filter_code:
        fail(f"ConceptFilterRules is missing {needed}")
if "if (filter.scope == scope) filter else ConceptFilter(scope = scope)" not in filter_code:
    fail("withScope must start again from the default of the new side (hierarchies and concept categories differ between the sides)")
if "ConceptFilterScope.TYPE_CQ -> topicId" not in filter_code or "ConceptFilterScope.CHAPTER_CQ -> chapterId" not in filter_code:
    fail("ConceptFilter.containerId must be the topic for Type CQ and the chapter for Chapter CQ")
if "compareAndSet" not in memory_code:
    fail("ConceptFilterMemory.update must store atomically (compareAndSet)")
container = read("AppContainer.kt")
if container.count("ConceptFilterMemory()") != 1:
    fail("AppContainer must create exactly one ConceptFilterMemory")

# 16. The Profile concept window (step C5-kha): each side reads only its own repository, hierarchy source and picture scope, the
# remembered choice is trimmed with reconcile, the route hides the bottom bar and is reached from the Profile.
filter_vm = read("ui/concept/ConceptFilterViewModel.kt")
for needed in (
    "if (current.scope == ConceptFilterScope.TYPE_CQ) typeConcepts else chapterConcepts",
    "if (current.scope == ConceptFilterScope.TYPE_CQ) typeSource else chapterSource",
    "concepts.observeLevel(current.subjectId, current.chapterId, current.topicId)",
    "ConceptFilterRules.reconcile(current, loaded)",
    "ConceptFilterRules.applyCategory(cards, current.category)",
    "open.keepOnly(",
    "collectLatest",
):
    if needed not in filter_vm:
        fail(f"ConceptFilterViewModel must contain: {needed}")
for banned in ("typeConcepts.observeLevel", "chapterConcepts.observeLevel", "typeSource.chapters(", "chapterSource.topics("):
    if banned in filter_vm:
        fail(f"ConceptFilterViewModel must pick the side through the scope, not by naming a side here: {banned}")
sources = read("data/repository/ConceptFilterSources.kt")
type_src = "class TypeCqConceptFilterSource" + sources.split("class TypeCqConceptFilterSource")[1].split("class ChapterCqConceptFilterSource")[0]
chapter_src = sources.split("class ChapterCqConceptFilterSource")[-1]
if "ChapterCq" in type_src.replace("class TypeCqConceptFilterSource", "").replace("TypeCqConceptFilterSource", "") or "chapter_cq" in type_src:
    fail("TypeCqConceptFilterSource must read only the Type CQ hierarchy")
if "TypeCqHierarchy" in chapter_src or "override suspend fun topics(chapterId: String): List<ConceptFilterOption> = emptyList()" not in chapter_src:
    fail("ChapterCqConceptFilterSource must read only the Chapter CQ repository and have no topics")
text = block(nav, "composable(Routes.PROFILE_CONCEPTS)")
for needed in (
    "memory = container.conceptFilterMemory",
    "typeConcepts = container.typeCqConcepts",
    "chapterConcepts = container.chapterCqConcepts",
    "TypeCqConceptFilterSource(container.typeCqHierarchy)",
    "ChapterCqConceptFilterSource(container.chapterCq)",
    "listFocus.request(containerId, card.groupKey)",
    "navController.navigate(Routes.questions(containerId))",
    "navController.navigate(Routes.chapterCqQuestions(subjectId, containerId))",
    "onManageTypeCategories = { navController.navigate(Routes.TYPE_CONCEPT_CATEGORIES) }",
    "onManageChapterCategories = { navController.navigate(Routes.CHAPTER_CONCEPT_CATEGORIES) }",
):
    if needed not in text:
        fail(f"Routes.PROFILE_CONCEPTS must contain: {needed}")
for scope, image_scope in (("TYPE_CQ", "TYPE_CQ"), ("CHAPTER_CQ", "CHAPTER_CQ")):
    if not re.search(r"ConceptFilterScope\." + scope + r" ->\s*com\.questionbank\.app\.ui\.concept\.ConceptImages\(container\.imagePipeline, com\.questionbank\.app\.media\.ImageScope\." + image_scope + r"\)", text):
        fail(f"Routes.PROFILE_CONCEPTS must give the {scope} side the pictures of ImageScope.{image_scope}")
if "currentRoute != Routes.PROFILE_CONCEPTS" not in nav:
    fail("the bottom bar must be hidden on Routes.PROFILE_CONCEPTS")
if "onOpenConcepts = { navController.navigate(Routes.PROFILE_CONCEPTS) }" not in nav:
    fail("the Profile must open Routes.PROFILE_CONCEPTS")
profile = read("ui/profile/ProfileScreen.kt")
if 'NavRow(SectionIcon.REFERENCE, "কনসেপ্ট"' not in profile or "onOpenConcepts" not in profile:
    fail("ProfileScreen must have the one row \"কনসেপ্ট\" (the category pages are in the filter window's menu)")
if "onOpenTypeConceptCategories" in profile or "onOpenChapterConceptCategories" in profile:
    fail("ProfileScreen must not have its own concept category rows (they live in the filter window's menu)")
for list_route, scope_id in (("QUESTIONS", "topicId"), ("CHAPTER_CQ_QUESTIONS", "chapterId")):
    list_text = block(nav, f"route = Routes.{list_route},")
    if f"focusKey = listFocus.keyFor({scope_id})" not in list_text or f"listFocus.clear({scope_id})" not in list_text:
        fail(f"the question list route Routes.{list_route} must pass focusKey = listFocus.keyFor({scope_id}) and clear it when handled")
filter_screen = read("ui/concept/ConceptFilterScreen.kt")
if "PageList(" not in filter_screen or "viewModel::toggle" not in filter_screen:
    fail("ConceptFilterScreen must draw the rows with the shared PageList")
if "horizontalScroll(" not in filter_screen:
    fail("the dropdowns of ConceptFilterScreen must sit in one horizontally scrolling line")
if "NeedContainer" in filter_vm or "containerId" in filter_vm:
    fail("ConceptFilterViewModel must not require a chosen container: every choice is optional and only narrows the list")
for dao, own, other in (("TypeCqConceptDao", "type_cq_", "chapter_cq_"), ("ChapterCqConceptDao", "chapter_cq_", "type_cq_")):
    text = read(f"data/local/dao/{dao}.kt")
    level = text[text.index("fun observeLevelOrder"):] if "fun observeLevelOrder" in text else ""
    if not level:
        fail(f"{dao} must have observeLevelOrder and observeLevelRows")
    elif other in level.replace(other + "concept", "###"):
        fail(f"{dao}: the level queries must read only {own} tables")

if "imageLock" not in vm_code or "dropSessionImages" not in vm_code:
    fail("ConceptEditorViewModel must clean up its session pictures under imageLock (dropSessionImages)")

# 17. JSON paste (plan step C6-kha): the window's paste logic works on the window's OWN repository only, the grey button is gone,
#     and the dialog never writes by itself (every write goes through the ViewModel -> ConceptJsonImporter -> repository.save).
paste_dialog = read("ui/concept/ConceptJsonPasteDialog.kt")
if "ConceptJsonImporter(repository)" not in window_vm:
    fail("ConceptWindowViewModel must build its ConceptJsonImporter from its own constructor repository (one scope per window)")
if "container." in window_vm or "typeCqConcepts" in window_vm or "chapterCqConcepts" in window_vm:
    fail("ConceptWindowViewModel must not reach for a repository of either scope by name: a Type CQ paste must never touch Chapter CQ rows")
if "onClick = viewModel::openPaste" not in window_screen or "tag = \"concept_json\"" not in window_screen:
    fail("ConceptWindowScreen must open the paste dialog from the concept_json ribbon button (viewModel::openPaste)")
json_button = window_screen[window_screen.find("EdIcon.JSON"):window_screen.find("EdIcon.JSON") + 400] if "EdIcon.JSON" in window_screen else ""
if "enabled = false" in json_button:
    fail("the JSON button of the concept window must not stay grey any more (step C6-kha)")
if "ConceptJsonReplaceDialog" not in window_screen or "viewModel::confirmReplace" not in window_screen:
    fail("ConceptWindowScreen must ask before a paste replaces an existing concept (ConceptJsonReplaceDialog -> confirmReplace)")
if "repository." in paste_dialog or "Repository" in paste_dialog or "importer" in paste_dialog.lower():
    fail("ConceptJsonPasteDialog must not touch a repository or importer: it only draws and calls the lambdas it is given")
if "cardHasConcept" not in window_vm or "askReplace" not in window_vm:
    fail("ConceptWindowViewModel.submitPaste must check cardHasConcept and wait for the replace confirmation")
for route in ("composable(\n                    route = Routes.QUESTION_CONCEPT,", "composable(\n                    route = Routes.CHAPTER_CQ_CONCEPT,"):
    text = block(nav, route)
    if text and "ConceptWindowScreen(" not in text:
        fail(f"the concept window route {route.split('Routes.')[1].rstrip(',')} must draw ConceptWindowScreen (the paste dialog lives there)")

if failures:
    for f in failures:
        print("FAIL:", f)
    print(f"RESULT: concept editor wiring gate FAILED ({len(failures)} problem(s))")
    sys.exit(1)
print("PASS: concept editor routes (both scopes), bottom bar, window refresh, editor screen safety, concept draft picture safety, editor picture wiring, all-concepts page queries, all-concepts page routes and menu, Profile concept filter rules, Profile concept window wiring, JSON paste wiring")
print("RESULT: concept editor wiring static gate passed (no compile/test claim)")
