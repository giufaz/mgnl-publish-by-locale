@ui @actions
Feature: "Publish by locale" and "Unpublish by locale" in the AdminCentral

  # The demo turns the module on for its content app "items" and the Pages app. Each scenario makes its content through
  # the driver, then works in the browser as an editor (headless Chromium): opens the app, selects the node, reads the
  # action bar and the dialog, ticks locales, confirms; then checks the public instance and the anonymous Delivery answer.

  Background:
    * def ui = call read('ui/admincentral.js')
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/ui-' + id
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item)) }
    * def items = publicInstance + '/.rest/delivery/items'
    * def fetch = function(url, lang) { return delivery(url, { lang: lang, nocache: id + '-' + java.lang.System.nanoTime() }) }
    * ui.login()

  Scenario: first publication: the default locale is required and locked, the others say that publishing makes them visible; no actions on a folder
    * call("create('pblitems', 'ITEM', sampleItem())")
    * ui.openBrowser('items', item)
    # right after Magnolia's own three
    * def actions = ui.actions()
    * def at = actions.indexOf('Publish')
    * match actions.slice(at, at + 5) == ['Publish', 'Publish incl. subnodes', 'Unpublish (disabled)', 'Publish by locale', 'Unpublish by locale (disabled)']
    * ui.clickAction('Publish by locale')
    * match ui.dialogCheckboxes() ==
      """
      [
        'English (en) — not published · default language · required: first publication [x] disabled',
        'French (fr) — not published · publishing it makes it visible [ ]',
        'German (de) — not published · publishing it makes it visible [ ]',
        'German (Switzerland) (de_CH) — not published · publishing it makes it visible [ ]',
        'Italian (it) — not published · publishing it makes it visible [ ]'
      ]
      """
    # this app publishes at once: no comment for an approver, nothing under the locales
    * match ui.dialogCommentShown() == false
    * match ui.dialogTextUnderLanguages() == ''
    * ui.check('French (fr)')
    * match ui.dialogCheckboxes()[1] == 'French (fr) — not published · publishing it makes it visible [x]'
    * ui.screenshot()
    * ui.clickDialogButton('Publish')
    * ui.waitForDialogClosed()
    * ui.waitForNotification('Published by locale: English (en), French (fr). Not published: German (de), German (Switzerland) (de_CH), Italian (it).')
    * match mgnl('public', "content('pblitems', '" + item + "')").notPublished contains only ['de', 'de_CH', 'it']
    * match fetch(items + item, 'fr').body.title == 'T fr'
    * match fetch(items + item, 'de').status == 404
    # a folder is not a configured node type: no button of the module
    * def folder = '/uif-' + id
    * mgnl('author', "folder('pblitems', '" + folder + "')")
    * ui.openBrowser('items', folder)
    * match ui.actions() contains ['Publish', 'Publish incl. subnodes', 'Unpublish']
    * match ui.byLocaleActions() == []

  Scenario: unpublish by locale: the locales not published yet are ticked and locked, a warning about the default locale
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr', 'de'])")
    * ui.openBrowser('items', item)
    * match ui.actions() contains ['Unpublish', 'Publish by locale', 'Unpublish by locale']
    * ui.clickAction('Unpublish by locale')
    * match ui.dialogCheckboxes() ==
      """
      [
        'English (en) — published · default language [ ]',
        'French (fr) — published [ ]',
        'German (de) — published [ ]',
        'German (Switzerland) (de_CH) — not published · (language not published yet) [x] disabled',
        'Italian (it) — not published · (language not published yet) [x] disabled'
      ]
      """
    * match ui.dialogInfo() == 'Unpublishing the default language withdraws the whole item, in every language.'
    * match ui.dialogInfoIsWarning() == true
    # only that fixed warning under the locales, whatever is ticked
    * match ui.dialogTextUnderLanguages() == ui.dialogInfo()
    * ui.check('French (fr)')
    * match ui.dialogCheckboxes()[1] == 'French (fr) — published [x]'
    * match ui.dialogTextUnderLanguages() == ui.dialogInfo()
    * ui.screenshot()
    * ui.clickDialogButton('Unpublish')
    * ui.waitForDialogClosed()
    * ui.waitForNotification('Unpublished by locale. Not published: German (Switzerland) (de_CH), Italian (it), French (fr).')
    * match fetch(items + item, 'fr').status == 404
    * match fetch(items + item, 'de').body.title == 'T de'
    * match fetch(items + item, 'en').body.title == 'T'

  Scenario: a refusal of the engine is shown as a readable message and the dialog stays open
    # published without a version, then changed: what is online is not known
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublishUnversioned('pblitems', 'ITEM')")
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * ui.openBrowser('items', item)
    * ui.clickAction('Publish by locale')
    * ui.check('French (fr)')
    # nothing in the dialog announces it: the engine says it at confirm
    * match ui.dialogTextUnderLanguages() == ''
    * ui.clickDialogButton('Publish')
    * ui.waitForNotification('Not published')
    * match ui.notifications()[0] contains 'This item was published without a version and has changed since, so what is online is not known.'
    * match ui.dialogOpen() == true
    * ui.screenshot()
    * match fetch(items + item, 'fr').body.title == 'T fr'

  Scenario: the actions are disabled on a node whose site has one locale, and back with the locales
    * configure afterScenario = function() { changeSiteLocales([], []) }
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublish('pblitems', 'ITEM')")
    * match changeSiteLocales(['fr', 'de', 'de_CH', 'it'], []) == ['en']
    * ui.openBrowser('items', item)
    * match ui.actions() contains ['Publish', 'Unpublish', 'Publish by locale (disabled)', 'Unpublish by locale (disabled)']
    * ui.screenshot()
    * match changeSiteLocales([], []) == ['en', 'fr', 'de', 'de_CH', 'it']
    * ui.openBrowser('items', '/')
    * ui.openBrowser('items', item)
    * match ui.byLocaleActions() == ['Publish by locale', 'Unpublish by locale']

  Scenario: Magnolia's status column: "modified" after a publication by locale that leaves a locale behind, "published" when nothing is behind
    * def page = '/uis-' + id
    * mgnl('author', "create('website', '" + page + "', samplePage())")
    * mgnl('author', "stockPublish('website', '" + page + "')")
    * ui.openBrowser('pages-app', page)
    * match ui.selectedRowStatus() == 'published'
    # one locale withdrawn by the engine: the node is not edited, but it is behind
    * mgnl('author', "unpublishByLocale('website', '" + page + "', ['de'])")
    * ui.openBrowser('pages-app', '/')
    * ui.openBrowser('pages-app', page)
    * match ui.selectedRowStatus() == 'modified'
    * mgnl('author', "publishByLocale('website', '" + page + "', ['de'])")
    * ui.openBrowser('pages-app', '/')
    * ui.openBrowser('pages-app', page)
    * match ui.selectedRowStatus() == 'published'

  Scenario: excludedNodeTypes: a node with an excluded type or mixin has the actions disabled and the engine refuses; a type the instance does not know is ignored
    * def lm = 'pblexcl' + id
    * def excludedAre = function(types) { return poll(function() { return JSON.stringify(mgnl('author', 'moduleConfig()').excludedNodeTypes) == JSON.stringify(types); }, 60) }
    * configure afterScenario = function() { lightDelete(lm); excludedAre([]) }
    * def other = item + '-b'
    * call("create('pblitems', 'ITEM', sampleItem())")
    * mgnl('author', "create('pblitems', '" + other + "', sampleItem())")
    * match call("addMixin('pblitems', 'ITEM', 'mix:language')").mixins contains 'mix:language'
    * match mgnl('author', 'moduleConfig()').excludedNodeTypes == []
    # nt:unknownType is not registered on the instance
    * lightFile(lm + '/decorations/publish-by-locale/config.yaml', 'excludedNodeTypes: [nt:unknownType, mix:language]\n')
    * assert excludedAre(['nt:unknownType', 'mix:language'])
    * ui.openBrowser('items', item)
    * match ui.actions() contains ['Publish', 'Publish by locale (disabled)', 'Unpublish by locale (disabled)']
    * def refusal = 'Publication by locale is switched off for this kind of item (mix:language).'
    * match call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])").refused == refusal
    * match call("unpublishByLocale('pblitems', 'ITEM', ['fr'])").refused == refusal
    # a node of the same type without the mixin is not concerned
    * ui.openBrowser('items', other)
    * match ui.byLocaleActions() contains 'Publish by locale'
    * match mgnl('author', "publishByLocale('pblitems', '" + other + "', ['en', 'fr'])").outcome == 'PUBLISHED'
    # the rule goes with the decoration, no restart
    * lightDelete(lm)
    * assert excludedAre([])
    * ui.openBrowser('items', '/')
    * ui.openBrowser('items', item)
    * match ui.byLocaleActions() contains 'Publish by locale'

  Scenario: a renamed page: unpublish by locale says why nothing can be unpublished and its button is disabled; publish by locale requires the default locale
    * def page = '/uim-' + id
    * def renamed = '/uin-' + id
    * mgnl('author', "create('website', '" + page + "', samplePage())")
    * mgnl('author', "stockPublish('website', '" + page + "')")
    * mgnl('author', "rename('website', '" + page + "', 'uin-" + id + "')")
    * ui.openBrowser('pages-app', renamed)
    # the action stays enabled: the dialog says why
    * match ui.actions() contains ['Unpublish', 'Publish by locale', 'Unpublish by locale']
    * ui.clickAction('Unpublish by locale')
    * match ui.dialogInfo() == 'This item was moved or renamed since it was last published. Publish it first, default language included.'
    * match ui.dialogTextUnderLanguages() == ui.dialogInfo()
    * match ui.dialogCheckboxCount() == 0
    * match ui.dialogButtons() == ['Cancel', 'Unpublish (disabled)']
    * ui.screenshot()
    # a click on the disabled button does nothing
    * ui.clickDialogButton('Unpublish')
    * match ui.dialogOpen() == true
    * match ui.notifications() == []
    * ui.clickDialogButton('Cancel')
    * ui.waitForDialogClosed()
    * ui.clickAction('Publish by locale')
    * match ui.dialogCheckboxes()[0] == 'English (en) — modified · default language · required: moved or renamed since it was published [x] disabled'
    * match ui.dialogCheckboxes()[1] == 'French (fr) — modified [ ]'
    * ui.check('French (fr)')
    * ui.clickDialogButton('Publish')
    * ui.waitForDialogClosed()
    * def pages = publicInstance + '/.rest/delivery/pages'
    * match fetch(pages + renamed, 'fr').body.title == 'T fr'
    * match fetch(pages + page, 'fr').status == 404
