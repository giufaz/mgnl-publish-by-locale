@ui @columnui
Feature: The column "Language status" in the browser of the demo content app and of the Pages app

  # The module adds the column right after Magnolia's status column in the apps of its config. Each scenario makes its
  # content through the driver, opens the browser as an editor and reads the marks of the rows: locale, status and colour.

  Background:
    * def ui = call read('ui/admincentral.js')
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * ui.login()

  Scenario: content app: one mark per locale in Magnolia's colours, a tooltip with names and statuses, an empty cell where publication by locale does not apply
    # rows in a folder at the top of the tree, so that they are on screen: published by Magnolia; then French edited;
    # published by locale in three locales; never published; a sub-folder
    * def folder = '/languages-' + id
    * def n = function(name) { return name + '-' + id }
    * def at = function(name) { return "'pblitems', '" + folder + '/' + n(name) + "'" }
    * mgnl('author', "folder('pblitems', '" + folder + "')")
    * mgnl('author', "toTop('pblitems', '" + folder + "')")
    * mgnl('author', "create(" + at('about') + ", sampleItem())")
    * mgnl('author', "stockPublish(" + at('about') + ")")
    * mgnl('author', "create(" + at('tours') + ", sampleItem())")
    * mgnl('author', "stockPublish(" + at('tours') + ")")
    * mgnl('author', "edit(" + at('tours') + ", [title_fr: 'T fr 2'])")
    * mgnl('author', "create(" + at('contact') + ", sampleItem())")
    * mgnl('author', "publishByLocale(" + at('contact') + ", ['en', 'fr', 'de'])")
    * mgnl('author', "create(" + at('news') + ", sampleItem())")
    * mgnl('author', "folder(" + at('assets') + ")")
    * ui.openBrowser('items', folder + '/' + n('contact'))
    * ui.waitForRow(n('news'))
    # right after Magnolia's status column, which is as it was
    * match ui.columnHeaders() == ['Name', 'Status', 'Language status', 'Last change']
    * match ui.selectedRowStatus() == 'modified'
    * match ui.rowMarks(n('about')) == ['en:published:published', 'fr:published:published', 'de:published:published', 'de_CH:published:published', 'it:published:published']
    # French edited since: yellow, as Magnolia's "modified"
    * match ui.rowMarks(n('tours')) == ['en:published:published', 'fr:modified:modified', 'de:published:published', 'de_CH:published:published', 'it:published:published']
    # not published: red, as Magnolia's "draft"
    * match ui.rowMarks(n('contact')) == ['en:published:published', 'fr:published:published', 'de:published:published', 'de_CH:notPublished:draft', 'it:notPublished:draft']
    * match ui.rowMarks(n('news')) == ['en:notPublished:draft', 'fr:notPublished:draft', 'de:notPublished:draft', 'de_CH:notPublished:draft', 'it:notPublished:draft']
    * match ui.rowMarks(n('assets')) == []
    * match ui.rowMarks(folder.substring(1)) == []
    # the marks leave every row as high as Magnolia makes it
    * match ui.rowHeights() == '#[1]'
    * match ui.cellTooltip(n('tours'), 'Language status') == ['English (en) — published', 'French (fr) — modified', 'German (de) — published', 'German (Switzerland) (de_CH) — published', 'Italian (it) — published']
    * match ui.cellTooltip(n('assets'), 'Language status') == []
    * ui.screenshot()

  Scenario: Pages app: the marks of the row follow a publication and an unpublication by locale made in the dialogs, without opening the app again
    * def page = '/languages-p-' + id
    * def name = page.substring(1)
    * mgnl('author', "create('website', '" + page + "', samplePage())")
    * ui.openBrowser('pages-app', page)
    * def headers = ui.columnHeaders()
    * match headers[headers.indexOf('Status') + 1] == 'Language status'
    * match ui.rowMarks(name) == ['en:notPublished:draft', 'fr:notPublished:draft', 'de:notPublished:draft', 'de_CH:notPublished:draft', 'it:notPublished:draft']
    * ui.clickAction('Publish by locale')
    * ui.check('French (fr)')
    * ui.clickDialogButton('Publish')
    * ui.waitForDialogClosed()
    * ui.waitForNotification('Published by locale: English (en), French (fr).')
    # the grid reads the row again a moment after the dialog closes
    * def afterPublish = ['en:published:published', 'fr:published:published', 'de:notPublished:draft', 'de_CH:notPublished:draft', 'it:notPublished:draft']
    * assert poll(function() { return JSON.stringify(ui.rowMarks(name)) == JSON.stringify(afterPublish) }, 15)
    * ui.clickAction('Unpublish by locale')
    * ui.check('French (fr)')
    * ui.clickDialogButton('Unpublish')
    * ui.waitForDialogClosed()
    * def afterUnpublish = ['en:published:published', 'fr:notPublished:draft', 'de:notPublished:draft', 'de_CH:notPublished:draft', 'it:notPublished:draft']
    * assert poll(function() { return JSON.stringify(ui.rowMarks(name)) == JSON.stringify(afterUnpublish) }, 15)
    * ui.screenshot()
