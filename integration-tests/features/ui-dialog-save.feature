@ui @dialogsave
Feature: What Magnolia's own forms write for a translatable field: the merge tells a missing value from an empty one

  # Not about the module itself: a fact of Magnolia the locale rules rely on. A field left empty writes no property, and
  # a value cleared by the editor removes it. Two forms: the detail form of a content app (Magnolia's React front end,
  # in an iframe) and a dialog (Vaadin: the page properties of the demo, one translatable field "title").

  Background:
    * def ui = call read('ui/admincentral.js')
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/save-' + id
    * def page = '/save-' + id
    * def itemValues = function() { return mgnl('author', "content('pblitems', '" + item + "')").values }
    * def pageValues = function() { return mgnl('author', "content('website', '" + page + "')").values }
    * ui.login()

  Scenario: detail form: only French filled in, no default property is written
    * mgnl('author', "create('pblitems', '" + item + "', [type: 'pbld:item', props: [code: 'P-1']])")
    * match itemValues() == { code: 'P-1' }
    * ui.openDetail('items', item)
    * ui.formLanguage('fr')
    * match ui.formLanguageShown() == 'fr'
    * ui.formType('text', 'Texte fr')
    * ui.formSave()
    # no "text", no "title", no "title_fr": a field left empty writes nothing, in either locale
    * match itemValues() == { code: 'P-1', text_fr: 'Texte fr' }

  Scenario: detail form: the default value cleared, the property is removed
    * mgnl('author', "create('pblitems', '" + item + "', [type: 'pbld:item', props: [code: 'P-1', title: 'T', title_fr: 'T fr', text: 'Default text', text_fr: 'Texte fr']])")
    * ui.openDetail('items', item)
    * match ui.formValue('text') == 'Default text'
    * ui.formType('text', '')
    * match ui.formValue('text') == ''
    * ui.formSave()
    # Magnolia 6.4.12: a save that clears a field also writes "name", the node's name
    * match itemValues() == { code: 'P-1', title: 'T', title_fr: 'T fr', text_fr: 'Texte fr', name: '#(item.substring(1))' }

  Scenario: dialog (page properties): only French filled in, no default property is written; the default value cleared, the property is removed
    * mgnl('author', "create('website', '" + page + "', [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic']])")
    * match pageValues() == {}
    * ui.openBrowser('pages-app', page)
    * ui.clickAction('Edit page properties')
    * match ui.dialogText() contains 'Title (en)'
    * ui.dialogSelect(0, 'French')
    * match ui.dialogText() contains 'Title (fr)'
    * ui.dialogType(0, 'Titre')
    * ui.clickDialogButton('Save changes')
    * ui.waitForDialogClosed()
    * match pageValues() == { title_fr: 'Titre' }
    # a default value, then cleared in the dialog
    * mgnl('author', "edit('website', '" + page + "', [title: 'T'])")
    * ui.clickAction('Edit page properties')
    # the dialog opens again in the locale picked last
    * ui.dialogSelect(0, 'English')
    * match ui.dialogValues()[0] == 'T'
    * ui.dialogType(0, '')
    * ui.clickDialogButton('Save changes')
    * ui.waitForDialogClosed()
    * match pageValues() == { title_fr: 'Titre' }
